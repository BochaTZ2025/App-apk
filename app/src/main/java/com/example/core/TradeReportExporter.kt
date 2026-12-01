package com.example.core

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.model.EntryAlert
import com.example.data.model.JournalEntry
import com.example.data.model.SignalOutcome
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TradeReportExporter {

    fun buildCsvReport(
        alerts: List<EntryAlert>,
        journalEntries: List<JournalEntry>,
        accountBalance: Double,
        riskPercent: Double
    ): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("RecordType,Pair,Timeframe,TradeType,Bias,Entry,StopLoss,TP1,TP2,Outcome,OpenedTime,HitOrClosedTime,HitPrice,Pips,RMultiple,UsdPnL,Notes")

        alerts.forEach { a ->
            val opened = if (a.createdAtMillis > 0L) dateFmt.format(Date(a.createdAtMillis)) else ""
            val hitTime = if (a.hitTimestampMillis > 0L) dateFmt.format(Date(a.hitTimestampMillis)) else ""
            val riskUsd = accountBalance * (riskPercent / 100.0)
            val usdPnl = if (a.outcomeEnum == SignalOutcome.ACTIVE) 0.0 else riskUsd * a.resultR
            sb.appendLine(
                listOf(
                    "SIGNAL",
                    a.pair,
                    a.timeframe,
                    a.tradeTypeEnum.label,
                    a.bias,
                    a.entryZone,
                    a.stopLoss,
                    a.tp1,
                    a.tp2,
                    a.outcomeEnum.name,
                    opened,
                    hitTime,
                    a.hitPrice,
                    "%.1f".format(Locale.US, a.resultPips),
                    "%.2f".format(Locale.US, a.resultR),
                    "%.2f".format(Locale.US, usdPnl),
                    a.summary
                ).joinToString(",") { escapeCsv(it) }
            )
        }

        journalEntries.forEach { j ->
            val opened = if (j.createdAtMillis > 0L) dateFmt.format(Date(j.createdAtMillis)) else ""
            val updated = if (j.updatedAtMillis > 0L) dateFmt.format(Date(j.updatedAtMillis)) else ""
            val riskUsd = accountBalance * (riskPercent / 100.0)
            val usdPnl = riskUsd * j.rMultipleResult
            sb.appendLine(
                listOf(
                    "JOURNAL",
                    j.pair,
                    j.timeframe,
                    j.tradeTypeEnum.label,
                    j.bias,
                    j.entryZone,
                    j.stopLoss,
                    j.tp1,
                    j.tp2,
                    j.status,
                    opened,
                    updated,
                    "",
                    "%.1f".format(Locale.US, j.slPips),
                    "%.2f".format(Locale.US, j.rMultipleResult),
                    "%.2f".format(Locale.US, usdPnl),
                    j.notes
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    fun shareCsvStatement(
        context: Context,
        alerts: List<EntryAlert>,
        journalEntries: List<JournalEntry>,
        accountBalance: Double,
        riskPercent: Double
    ): Result<Unit> = runCatching {
        val csv = buildCsvReport(alerts, journalEntries, accountBalance, riskPercent)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(exportsDir, "fx_vision_statement_$stamp.csv")
        outFile.writeText(csv, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "FX Vision AI Trade Statement ($stamp)")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Export CSV Trade Statement").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun escapeCsv(raw: String): String {
        val clean = raw.replace("\n", " ").replace("\r", " ")
        return if (clean.contains(",") || clean.contains("\"")) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
