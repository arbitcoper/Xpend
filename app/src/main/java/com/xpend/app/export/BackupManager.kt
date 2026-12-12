package com.xpend.app.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.xpend.app.data.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class RestoreMode {
    MERGE,
    OVERWRITE
}

@Serializable
data class XpendBackupPayload(
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
    val merchantRules: List<MerchantRuleEntity>,
    val people: List<PersonEntity>,
    val splitRecords: List<SplitRecordEntity> = emptyList(),
    val recurringRules: List<RecurringRuleEntity> = emptyList(),
    val subscriptions: List<SubscriptionEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList()
)

@Serializable
data class EncryptedEnvelope(
    val encrypted: Boolean,
    val salt: String = "",
    val iv: String = "",
    val data: String
)

object BackupManager {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    fun defaultBackupFilename(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        return "Xpend_${stamp}.xpend"
    }

    fun extractGoogleDriveFileId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        val dRegex = Regex("""/file/d/([a-zA-Z0-9_-]{10,})""")
        dRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        val idRegex = Regex("""[?&]id=([a-zA-Z0-9_-]{10,})""")
        idRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        if (Regex("""^[a-zA-Z0-9_-]{20,}$""").matches(trimmed)) return trimmed
        return null
    }

    suspend fun createBackupBytes(db: XpendDatabase, password: String): ByteArray {
        val payload = XpendBackupPayload(
            accounts = db.accountDao().getAll(),
            categories = db.categoryDao().getAll(),
            transactions = db.transactionDao().getInRange(0L, Long.MAX_VALUE),
            budgets = db.budgetDao().getAll(),
            merchantRules = db.merchantRuleDao().getAll(),
            people = db.personDao().getAll(),
            splitRecords = db.splitRecordDao().observeAll().first(),
            recurringRules = db.recurringRuleDao().observeAll().first(),
            subscriptions = db.subscriptionDao().getActive(),
            savingsGoals = db.savingsGoalDao().getAll(),
            tags = db.tagDao().observeAll().first()
        )
        val rawJson = json.encodeToString(payload)
        val envelope = if (password.isNotBlank()) {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            }
            val encrypted = cipher.doFinal(rawJson.toByteArray(Charsets.UTF_8))
            EncryptedEnvelope(
                encrypted = true,
                salt = Base64.encodeToString(salt, Base64.NO_WRAP),
                iv = Base64.encodeToString(iv, Base64.NO_WRAP),
                data = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            )
        } else {
            EncryptedEnvelope(encrypted = false, data = rawJson)
        }
        return json.encodeToString(envelope).toByteArray(Charsets.UTF_8)
    }

    suspend fun shareBackupToDrive(context: Context, db: XpendDatabase, password: String) {
        val bytes = createBackupBytes(db, password)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, defaultBackupFilename())
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        val driveIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Xpend Backup (${file.name})")
            setPackage("com.google.android.apps.docs")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val canOpenDriveDirectly = driveIntent.resolveActivity(context.packageManager) != null
        val launchIntent = if (canOpenDriveDirectly) {
            driveIntent
        } else {
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Save ${file.name} to Google Drive"
            )
        }
        context.startActivity(launchIntent)
    }

    suspend fun restoreFromUri(
        context: Context,
        db: XpendDatabase,
        uri: Uri,
        password: String,
        mode: RestoreMode
    ): Int {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Could not read backup file")
        return restoreFromBytes(db, bytes, password, mode)
    }

    suspend fun restoreFromDriveLink(
        db: XpendDatabase,
        driveLink: String,
        password: String,
        mode: RestoreMode
    ): Int {
        val fileId = extractGoogleDriveFileId(driveLink)
            ?: error("Invalid Google Drive link or file ID")
        val downloadUrl = "https://drive.google.com/uc?export=download&id=$fileId"
        val maxBytes = 25 * 1024 * 1024
        val bytes = withContext(Dispatchers.IO) {
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 20000
            }
            if (conn.responseCode !in 200..299) {
                error("Drive download failed (HTTP ${conn.responseCode})")
            }
            conn.inputStream.use { input ->
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) error("Backup file exceeds 25 MB limit")
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }
        val preview = bytes.take(20).toByteArray().toString(Charsets.UTF_8).trimStart()
        if (preview.startsWith("<")) {
            error("Drive link is not publicly accessible or requires sign-in. Set link access to 'Anyone with the link' or pick the file from Drive.")
        }
        return restoreFromBytes(db, bytes, password, mode)
    }

    private suspend fun restoreFromBytes(
        db: XpendDatabase,
        bytes: ByteArray,
        password: String,
        mode: RestoreMode
    ): Int {
        val envelope = json.decodeFromString<EncryptedEnvelope>(bytes.toString(Charsets.UTF_8))
        val rawJson = if (envelope.encrypted) {
            require(password.isNotBlank()) { "Password required for encrypted backup" }
            val salt = Base64.decode(envelope.salt, Base64.NO_WRAP)
            val iv = Base64.decode(envelope.iv, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(envelope.data, Base64.NO_WRAP)
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            }
            cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
        } else {
            envelope.data
        }

        val payload = json.decodeFromString<XpendBackupPayload>(rawJson)
        var restoredTxCount = 0

        db.withTransaction {
            if (mode == RestoreMode.OVERWRITE) {
                db.clearAllTables()
                payload.categories.forEach { db.categoryDao().insert(it) }
                payload.accounts.forEach { db.accountDao().insert(it) }
                payload.transactions.forEach { db.transactionDao().insert(it) }
                payload.budgets.forEach { db.budgetDao().insert(it) }
                payload.merchantRules.forEach { db.merchantRuleDao().insert(it) }
                payload.people.forEach { db.personDao().insert(it) }
                payload.splitRecords.forEach { db.splitRecordDao().insert(it) }
                payload.recurringRules.forEach { db.recurringRuleDao().insert(it) }
                payload.subscriptions.forEach { db.subscriptionDao().insert(it) }
                payload.savingsGoals.forEach { db.savingsGoalDao().insert(it) }
                payload.tags.forEach { db.tagDao().insert(it) }
                restoredTxCount = payload.transactions.size
            } else {
                // MERGE mode: map existing categories & accounts by name to avoid ID collisions
                val existingCats = db.categoryDao().getAll().associateBy { it.name.lowercase() }.toMutableMap()
                val catIdMap = mutableMapOf<Long, Long>()
                for (cat in payload.categories) {
                    val existing = existingCats[cat.name.lowercase()]
                    if (existing != null) {
                        catIdMap[cat.id] = existing.id
                    } else {
                        val newId = db.categoryDao().insert(cat.copy(id = 0))
                        catIdMap[cat.id] = newId
                        existingCats[cat.name.lowercase()] = cat.copy(id = newId)
                    }
                }

                val existingAccs = db.accountDao().getAll().associateBy { it.name.lowercase() }.toMutableMap()
                val accIdMap = mutableMapOf<Long, Long>()
                for (acc in payload.accounts) {
                    val existing = existingAccs[acc.name.lowercase()]
                    if (existing != null) {
                        accIdMap[acc.id] = existing.id
                    } else {
                        val newId = db.accountDao().insert(acc.copy(id = 0))
                        accIdMap[acc.id] = newId
                        existingAccs[acc.name.lowercase()] = acc.copy(id = newId)
                    }
                }

                val existingTxKeys = db.transactionDao().getInRange(0L, Long.MAX_VALUE)
                    .map { "${it.timestamp}_${it.amountPaise}_${it.merchantName.lowercase()}" }
                    .toMutableSet()

                for (tx in payload.transactions) {
                    val key = "${tx.timestamp}_${tx.amountPaise}_${tx.merchantName.lowercase()}"
                    if (existingTxKeys.add(key)) {
                        db.transactionDao().insert(
                            tx.copy(
                                id = 0,
                                categoryId = tx.categoryId?.let { catIdMap[it] ?: it },
                                accountId = accIdMap[tx.accountId] ?: tx.accountId,
                                toAccountId = tx.toAccountId?.let { accIdMap[it] ?: it }
                            )
                        )
                        restoredTxCount++
                    }
                }

                payload.savingsGoals.forEach { db.savingsGoalDao().insert(it.copy(id = 0)) }
                payload.subscriptions.forEach {
                    db.subscriptionDao().insert(it.copy(id = 0, accountId = accIdMap[it.accountId] ?: it.accountId))
                }
            }
        }
        return restoredTxCount
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, 65536, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
