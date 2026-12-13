package com.xpend.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.xpend.app.data.db.AccountEntity
import com.xpend.app.data.db.CategoryEntity
import com.xpend.app.data.db.TransactionEntity
import com.xpend.app.data.db.TransactionType
import com.xpend.app.util.FormatUtils
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat { CSV, EXCEL, PDF }

object ExportManager {

    fun exportAndShare(
        context: Context,
        format: ExportFormat,
        transactions: List<TransactionEntity>,
        categories: Map<Long, CategoryEntity>,
        accounts: Map<Long, AccountEntity>,
        periodLabel: String
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeLabel = periodLabel.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val file = when (format) {
            ExportFormat.CSV -> writeCsv(File(dir, "xpend_$safeLabel.csv"), transactions, categories, accounts)
            ExportFormat.EXCEL -> writeRealXlsxWorkbook(File(dir, "xpend_$safeLabel.xlsx"), transactions, categories, accounts, periodLabel)
            ExportFormat.PDF -> writePdfStatement(File(dir, "xpend_$safeLabel.pdf"), transactions, categories, accounts, periodLabel)
        }

        val mime = when (format) {
            ExportFormat.CSV -> "text/csv"
            ExportFormat.EXCEL -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            ExportFormat.PDF -> "application/pdf"
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Xpend ${format.name} Export"))
    }

    private fun writeCsv(
        file: File,
        transactions: List<TransactionEntity>,
        categories: Map<Long, CategoryEntity>,
        accounts: Map<Long, AccountEntity>
    ): File {
        file.bufferedWriter().use { out ->
            out.appendLine("Date,Time,Type,Merchant,Category,Account,Amount(INR),Description,Note,Source")
            for (tx in transactions) {
                val cat = tx.categoryId?.let { categories[it]?.name } ?: "Uncategorized"
                val acc = accounts[tx.accountId]?.name ?: "Account"
                val amt = String.format("%.2f", tx.amountPaise / 100.0)
                out.appendLine(
                    listOf(
                        FormatUtils.formatDate(tx.timestamp),
                        FormatUtils.formatTime(tx.timestamp),
                        tx.type.name,
                        csvEsc(tx.merchantName),
                        csvEsc(cat),
                        csvEsc(acc),
                        amt,
                        csvEsc(tx.description),
                        csvEsc(tx.note),
                        tx.source.name
                    ).joinToString(",")
                )
            }
        }
        return file
    }

    // Generates a genuine OOXML .xlsx ZIP archive (opens cleanly in Excel, Google Sheets, WPS, LibreOffice)
    fun writeRealXlsxWorkbook(
        file: File,
        transactions: List<TransactionEntity>,
        categories: Map<Long, CategoryEntity>,
        accounts: Map<Long, AccountEntity>,
        periodLabel: String
    ): File {
        val totalSpent = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
        val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }

        val summaryRows = listOf(
            listOf("Xpend Statement", periodLabel),
            listOf("Total Spent", FormatUtils.formatCurrency(totalSpent)),
            listOf("Total Income", FormatUtils.formatCurrency(totalIncome)),
            listOf("Transactions", transactions.size.toString())
        )

        val txRows = mutableListOf(
            listOf("Date", "Time", "Type", "Merchant / Payee", "Category", "Account", "Amount (INR)", "Note", "Source")
        )
        for (tx in transactions) {
            val primaryCat = tx.categoryId?.let { categories[it]?.name }
                ?: if (tx.type == TransactionType.TRANSFER) "Self Transfer" else "Uncategorized"
            val secCat = tx.secondaryCategoryId?.let { categories[it]?.name }
            val cat = if (secCat != null) "$primaryCat + $secCat" else primaryCat
            val acc = accounts[tx.accountId]?.name ?: "Account"
            val mergedNote = listOf(tx.description, tx.note).filter { it.isNotBlank() }.joinToString("\n")
            txRows.add(
                listOf(
                    FormatUtils.formatDate(tx.timestamp),
                    FormatUtils.formatTime(tx.timestamp),
                    tx.type.name,
                    tx.merchantName,
                    cat,
                    acc,
                    String.format("%.2f", tx.amountPaise / 100.0),
                    mergedNote,
                    tx.source.name
                )
            )
        }

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun putEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            putEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )

            putEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            putEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Summary" sheetId="1" r:id="rId1"/>
    <sheet name="Transactions" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""
            )

            putEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )

            putEntry(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1"><border/></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""
            )

            putEntry("xl/worksheets/sheet1.xml", buildSheetXml(summaryRows, colWidths = listOf(22, 24)))
            putEntry("xl/worksheets/sheet2.xml", buildSheetXml(txRows, colWidths = listOf(14, 11, 12, 24, 20, 18, 14, 36, 14)))
        }
        return file
    }

    private fun buildSheetXml(rows: List<List<String>>, colWidths: List<Int>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols>""")
        colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols><sheetData>")
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            val style = if (rIdx == 0) "1" else "0"
            sb.append("""<row r="$rowNum">""")
            row.forEachIndexed { cIdx, cell ->
                val colRef = ('A' + cIdx).toString() + rowNum
                val safe = sanitizeSpreadsheetCell(cell)
                val esc = safe
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                sb.append("""<c r="$colRef" t="inlineStr" s="$style"><is><t xml:space="preserve">$esc</t></is></c>""")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun writePdfStatement(
        file: File,
        transactions: List<TransactionEntity>,
        categories: Map<Long, CategoryEntity>,
        accounts: Map<Long, AccountEntity>,
        periodLabel: String
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val tableWidth = pageWidth - margin * 2

        val titlePaint = Paint().apply { color = Color.rgb(17, 24, 39); textSize = 17f; isFakeBoldText = true }
        val subPaint = Paint().apply { color = Color.rgb(75, 85, 99); textSize = 10f }
        val headerBgPaint = Paint().apply { color = Color.rgb(243, 244, 246); style = Paint.Style.FILL }
        val altRowBgPaint = Paint().apply { color = Color.rgb(250, 250, 252); style = Paint.Style.FILL }
        val colHeaderPaint = Paint().apply { color = Color.rgb(17, 24, 39); textSize = 8.5f; isFakeBoldText = true }
        val rowPaint = Paint().apply { color = Color.rgb(31, 41, 55); textSize = 8.5f }
        val notePaint = Paint().apply { color = Color.rgb(107, 114, 128); textSize = 7.5f }
        val creditPaint = Paint().apply { color = Color.rgb(22, 163, 74); textSize = 8.5f; isFakeBoldText = true }
        val debitPaint = Paint().apply { color = Color.rgb(190, 42, 58); textSize = 8.5f; isFakeBoldText = true }
        val gridPaint = Paint().apply { color = Color.rgb(214, 218, 224); strokeWidth = 0.8f; style = Paint.Style.STROKE }

        val colX = floatArrayOf(
            margin,
            margin + 50f,
            margin + 182f,
            margin + 274f,
            margin + 364f,
            margin + 450f,
            margin + tableWidth
        )

        val totalSpent = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
        val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
        val totalTransfers = transactions.filter { it.type == TransactionType.TRANSFER }.sumOf { it.amountPaise }

        val sortedDesc = transactions.sortedByDescending { it.timestamp }
        val runningBalances = accounts.mapValues { it.value.balancePaise }.toMutableMap()

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = 40f

        fun drawHeader() {
            canvas.drawText("XPEND STATEMENT · $periodLabel", margin, y, titlePaint)
            y += 16f
            canvas.drawText(
                "Spent: ${FormatUtils.formatCurrency(totalSpent)}   |   Income: ${FormatUtils.formatCurrency(totalIncome)}   |   Transfers: ${FormatUtils.formatCurrency(totalTransfers)}   |   Count: ${transactions.size}",
                margin, y, subPaint
            )
            y += 12f

            val headerTop = y
            val headerBottom = y + 20f
            canvas.drawRect(margin, headerTop, margin + tableWidth, headerBottom, headerBgPaint)
            canvas.drawRect(margin, headerTop, margin + tableWidth, headerBottom, gridPaint)
            for (i in 1 until colX.size - 1) {
                canvas.drawLine(colX[i], headerTop, colX[i], headerBottom, gridPaint)
            }
            val textY = headerTop + 13.5f
            canvas.drawText("DATE", colX[0] + 4f, textY, colHeaderPaint)
            canvas.drawText("MERCHANT", colX[1] + 4f, textY, colHeaderPaint)
            canvas.drawText("CATEGORY", colX[2] + 4f, textY, colHeaderPaint)
            canvas.drawText("ACCOUNT", colX[3] + 4f, textY, colHeaderPaint)
            canvas.drawText("AMOUNT", colX[4] + 4f, textY, colHeaderPaint)
            canvas.drawText("BALANCE", colX[5] + 4f, textY, colHeaderPaint)
            y = headerBottom
        }

        drawHeader()

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > pageHeight - 32f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 40f
                drawHeader()
            }
        }

        var rowIdx = 0
        fun drawGridRow(
            date: String,
            merchant: String,
            category: String,
            account: String,
            amount: String,
            amountPaint: Paint,
            balance: String,
            noteText: String = ""
        ) {
            val cleanNote = noteText.replace("\n", " · ").trim()
            val hasNote = cleanNote.isNotBlank()
            val rowH = if (hasNote) 30f else 19f
            ensureSpace(rowH)
            val top = y
            val bottom = y + rowH
            if (rowIdx % 2 == 1) {
                canvas.drawRect(margin, top, margin + tableWidth, bottom, altRowBgPaint)
            }
            canvas.drawRect(margin, top, margin + tableWidth, bottom, gridPaint)
            for (i in 1 until colX.size - 1) {
                canvas.drawLine(colX[i], top, colX[i], bottom, gridPaint)
            }
            val ty = top + 13f
            canvas.drawText(date, colX[0] + 4f, ty, rowPaint)
            canvas.drawText(merchant.take(21), colX[1] + 4f, ty, rowPaint)
            canvas.drawText(category.take(15), colX[2] + 4f, ty, rowPaint)
            canvas.drawText(account.take(14), colX[3] + 4f, ty, rowPaint)
            canvas.drawText(amount, colX[4] + 4f, ty, amountPaint)
            canvas.drawText(balance, colX[5] + 4f, ty, rowPaint)
            if (hasNote) {
                canvas.drawText("Note: ${cleanNote.take(84)}", colX[1] + 4f, top + 24.5f, notePaint)
            }
            y = bottom
            rowIdx++
        }

        for (tx in sortedDesc) {
            val dateStr = FormatUtils.formatShortDate(tx.timestamp)
            val fromAcc = accounts[tx.accountId]?.name ?: "Account"
            val mergedNote = listOf(tx.description, tx.note).filter { it.isNotBlank() }.joinToString(" · ")

            if (tx.type == TransactionType.TRANSFER) {
                val toId = tx.toAccountId
                val toAcc = toId?.let { accounts[it]?.name } ?: "Self Account"

                val inBal = toId?.let { runningBalances[it] }
                if (toId != null && inBal != null) {
                    runningBalances[toId] = inBal - tx.amountPaise
                }
                val outBal = runningBalances[tx.accountId]
                if (outBal != null) {
                    runningBalances[tx.accountId] = outBal + tx.amountPaise
                }

                drawGridRow(
                    date = dateStr,
                    merchant = "${tx.merchantName.take(15)} (Out)",
                    category = "Self Transfer",
                    account = fromAcc,
                    amount = "-${FormatUtils.formatCurrency(tx.amountPaise)}",
                    amountPaint = debitPaint,
                    balance = outBal?.let { FormatUtils.formatCurrency(it) } ?: "—",
                    noteText = mergedNote
                )
                drawGridRow(
                    date = dateStr,
                    merchant = "${tx.merchantName.take(15)} (In)",
                    category = "Self Transfer",
                    account = toAcc,
                    amount = "+${FormatUtils.formatCurrency(tx.amountPaise)}",
                    amountPaint = creditPaint,
                    balance = inBal?.let { FormatUtils.formatCurrency(it) } ?: "—"
                )
            } else {
                val cat = tx.categoryId?.let { categories[it]?.name } ?: "Other"
                val isIncome = tx.type == TransactionType.INCOME
                val curBal = runningBalances[tx.accountId]
                if (curBal != null) {
                    runningBalances[tx.accountId] = if (isIncome) curBal - tx.amountPaise else curBal + tx.amountPaise
                }
                drawGridRow(
                    date = dateStr,
                    merchant = tx.merchantName,
                    category = cat,
                    account = fromAcc,
                    amount = "${if (isIncome) "+" else "-"}${FormatUtils.formatCurrency(tx.amountPaise)}",
                    amountPaint = if (isIncome) creditPaint else debitPaint,
                    balance = curBal?.let { FormatUtils.formatCurrency(it) } ?: "—",
                    noteText = mergedNote
                )
            }
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun sanitizeSpreadsheetCell(value: String): String {
        val trimmed = value.trimStart()
        return if (trimmed.isNotEmpty() && trimmed[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$value"
        } else {
            value
        }
    }

    private fun csvEsc(s: String): String = "\"${sanitizeSpreadsheetCell(s).replace("\"", "\"\"")}\""
}
