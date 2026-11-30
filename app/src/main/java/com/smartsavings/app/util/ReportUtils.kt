package com.smartsavings.app.util

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.smartsavings.app.data.DashboardSummary
import com.smartsavings.app.data.ExpenseEntity
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReportUtils {
    fun writeMonthlyPdf(
        context: Context,
        output: OutputStream,
        summary: DashboardSummary,
        expenses: List<ExpenseEntity>,
        currency: String
    ) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        val title = Paint().apply { textSize = 18f; isFakeBoldText = true }
        val body = Paint().apply { textSize = 12f }
        var y = 40f
        canvas.drawText("Smart Savings - Rapport mensuel", 40f, y, title); y += 28f
        canvas.drawText("Revenus: ${MoneyFormatter.format(summary.monthIncome, currency)}", 40f, y, body); y += 18f
        canvas.drawText("Dépenses: ${MoneyFormatter.format(summary.monthExpenses, currency)}", 40f, y, body); y += 18f
        canvas.drawText("Solde: ${MoneyFormatter.format(summary.balance, currency)}", 40f, y, body); y += 18f
        canvas.drawText("Score santé: ${summary.healthScore}/100", 40f, y, body); y += 24f
        canvas.drawText("Dernières dépenses:", 40f, y, title.apply { textSize = 14f }); y += 20f
        title.textSize = 18f
        val fmt = DateTimeFormatter.ofPattern("dd/MM")
        expenses.take(25).forEach { e ->
            if (y > 800f) return@forEach
            val date = Instant.ofEpochMilli(e.date).atZone(ZoneId.systemDefault()).toLocalDate().format(fmt)
            val line = "$date  ${e.category}  ${e.note.take(24)}  -${MoneyFormatter.format(e.amount, currency)}"
            canvas.drawText(line, 40f, y, body)
            y += 16f
        }
        doc.finishPage(page)
        doc.writeTo(output)
        doc.close()
    }
}
