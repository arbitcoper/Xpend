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
            ExportFormat.EXCEL -> writeExcelWorkbook(File(dir, "xpend_$safeLabel.xls"), transactions, categories, accounts, periodLabel)
            ExportFormat.PDF -> writePdfStatement(File(dir, "xpend_$safeLabel.pdf"), transactions, categories, accounts, periodLabel)
        }

        val mime = when (format) {
            ExportFormat.CSV -> "text/csv"
            ExportFormat.EXCEL -> "application/vnd.ms-excel"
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

    // SpreadsheetML 2003 XML workbook (.xls) with Summary + Transactions sheets — opens natively in Excel & Google Sheets
    private fun writeExcelWorkbook(
        file: File,
        transactions: List<TransactionEntity>,
        categories: Map<Long, CategoryEntity>,
        accounts: Map<Long, AccountEntity>,
        periodLabel: String
    ): File {
        val totalSpent = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
        val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }

        file.bufferedWriter().use { out ->
            out.appendLine("""<?xml version="1.0"?>""")
            out.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
            out.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
            out.appendLine("""<Styles><Style ss:ID="Wrap"><Alignment ss:Vertical="Top" ss:WrapText="1"/></Style></Styles>""")
            out.appendLine("""<Worksheet ss:Name="Summary"><Table>""")
            out.appendLine(xmlRow("Xpend Statement", periodLabel))
            out.appendLine(xmlRow("Total Spent", FormatUtils.formatCurrency(totalSpent)))
            out.appendLine(xmlRow("Total Income", FormatUtils.formatCurrency(totalIncome)))
            out.appendLine(xmlRow("Transactions", transactions.size.toString()))
            out.appendLine("""</Table></Worksheet>""")

            out.appendLine("""<Worksheet ss:Name="Transactions"><Table>""")
            out.appendLine("""<Column ss:Width="75"/><Column ss:Width="65"/><Column ss:Width="70"/><Column ss:Width="130"/><Column ss:Width="115"/><Column ss:Width="105"/><Column ss:Width="80"/><Column ss:Width="130"/><Column ss:Width="220"/>""")
            out.appendLine(xmlRow("Date", "Time", "Type", "Merchant", "Category", "Account", "Amount", "Description", "Note"))
            for (tx in transactions) {
                val primaryCat = tx.categoryId?.let { categories[it]?.name } ?: if (tx.type == TransactionType.TRANSFER) "Self Transfer" else "Uncategorized"
                val secCat = tx.secondaryCategoryId?.let { categories[it]?.name }
                val cat = if (secCat != null) "$primaryCat + $secCat" else primaryCat
                val acc = accounts[tx.accountId]?.name ?: "Account"
                out.appendLine(
                    xmlRow(
                        FormatUtils.formatDate(tx.timestamp),
                        FormatUtils.formatTime(tx.timestamp),
                        tx.type.name,
                        tx.merchantName,
                        cat,
                        acc,
                        String.format("%.2f", tx.amountPaise / 100.0),
                        tx.description,
                        tx.note,
                        wrap = true
                    )
                )
            }
            out.appendLine("""</Table></Worksheet></Workbook>""")
        }
        return file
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
        val creditPaint = Paint().apply { color = Color.rgb(22, 163, 74); textSize = 8.5f; isFakeBoldText = true }
        val debitPaint = Paint().apply { color = Color.rgb(190, 42, 58); textSize = 8.5f; isFakeBoldText = true }
        val gridPaint = Paint().apply { color = Color.rgb(214, 218, 224); strokeWidth = 0.8f; style = Paint.Style.STROKE }

        // Column X positions: Date | Merchant | Category | Account | Amount | Balance
        val colX = floatArrayOf(
            margin,         // 0: Date (50)
            margin + 50f,   // 1: Merchant (132)
            margin + 182f,  // 2: Category (92)
            margin + 274f,  // 3: Account (90)
            margin + 364f,  // 4: Amount (86)
            margin + 450f,  // 5: Balance (89)
            margin + tableWidth
        )

        val totalSpent = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
        val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
        val totalTransfers = transactions.filter { it.type == TransactionType.TRANSFER }.sumOf { it.amountPaise }

        // Track running account balances walking backwards from current account balances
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

        fun ensureSpace() {
            if (y > pageHeight - 40f) {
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
            balance: String
        ) {
            ensureSpace()
            val rowH = 19f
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
            y = bottom
            rowIdx++
        }

        for (tx in sortedDesc) {
            val dateStr = FormatUtils.formatShortDate(tx.timestamp)
            val fromAcc = accounts[tx.accountId]?.name ?: "Account"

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

                // Debit row (Out)
                drawGridRow(
                    date = dateStr,
                    merchant = "${tx.merchantName.take(15)} (Out)",
                    category = "Self Transfer",
                    account = fromAcc,
                    amount = "-${FormatUtils.formatCurrency(tx.amountPaise)}",
                    amountPaint = debitPaint,
                    balance = outBal?.let { FormatUtils.formatCurrency(it) } ?: "—"
                )
                // Credit row (In)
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
                    balance = curBal?.let { FormatUtils.formatCurrency(it) } ?: "—"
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

    private fun xmlRow(vararg cells: String, wrap: Boolean = false): String {
        val styleAttr = if (wrap) """ ss:StyleID="Wrap"""" else ""
        val body = cells.joinToString("") { cell ->
            val safe = sanitizeSpreadsheetCell(cell)
            val esc = safe
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\r\n", "&#10;")
                .replace("\n", "&#10;")
            """<Cell$styleAttr><Data ss:Type="String">$esc</Data></Cell>"""
        }
        return "<Row>$body</Row>"
    }
}
