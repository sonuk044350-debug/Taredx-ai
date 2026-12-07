package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.domain.model.AgentAnalysisResult
import com.example.domain.model.MasterDecision
import com.example.domain.model.TradingReportDoc
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReportExportManager(private val context: Context) {

    fun generateSnapshotPng(
        decision: MasterDecision,
        agentResults: List<AgentAnalysisResult>
    ): Result<File> = runCatching {
        val dir = File(context.filesDir, "screenshots").apply { mkdirs() }
        val safeSym = decision.symbol.replace(Regex("[^A-Za-z0-9]"), "_")
        val file = File(dir, "tradex_${safeSym}_${System.currentTimeMillis()}.png")

        val width = 1080
        val height = 1480
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.parseColor("#060912"), Color.parseColor("#0D1528"), Color.parseColor("#060912")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#2CE6FF")
        }
        canvas.drawRoundRect(RectF(28f, 28f, width - 28f, height - 28f), 32f, 32f, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E8C56E")
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("TRADEX AI • 9-AGENT BOARDROOM", 64f, 108f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A0AECB")
            textSize = 26f
        }
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        canvas.drawText("${decision.symbol}  |  TF: ${decision.timeframe}  |  $ts", 64f, 156f, subPaint)

        val decColor = when (decision.decision.name) {
            "BUY" -> Color.parseColor("#10E59B")
            "SELL" -> Color.parseColor("#FF4D6D")
            else -> Color.parseColor("#FFB020")
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = decColor
            alpha = 45
        }
        canvas.drawRoundRect(RectF(64f, 190f, width - 64f, 325f), 24f, 24f, badgePaint)

        val decPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = decColor
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("MASTER AI: ${decision.decision.name} (${decision.confidence}%)", 96f, 268f, decPaint)

        val statsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F3F6FC")
            textSize = 25f
        }
        canvas.drawText(
            "Consensus: ${decision.bullCount} BUY  •  ${decision.bearCount} SELL  •  ${decision.waitCount} WAIT  |  R:R ${decision.riskReward}",
            96f,
            306f,
            statsPaint
        )

        val levelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2CE6FF")
            textSize = 30f
            typeface = Typeface.MONOSPACE
        }
        canvas.drawText("ENTRY: ${formatNum(decision.entryPrice)}    SL: ${formatNum(decision.stopLoss)}", 64f, 395f, levelPaint)
        canvas.drawText("TP1: ${formatNum(decision.takeProfit1)}    TP2: ${formatNum(decision.takeProfit2)}    TP3: ${formatNum(decision.takeProfit3)}", 64f, 445f, levelPaint)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3EAF7")
            textSize = 26f
        }
        val summaryLayout = StaticLayout.Builder.obtain(
            decision.executiveSummary,
            0,
            decision.executiveSummary.length,
            textPaint,
            width - 128
        ).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()

        canvas.save()
        canvas.translate(64f, 495f)
        summaryLayout.draw(canvas)
        canvas.restore()

        var y = 495f + summaryLayout.height + 40f
        val agentHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E8C56E")
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("AGENT VOTES (1–9)", 64f, y, agentHeaderPaint)
        y += 38f

        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 23f
        }
        agentResults.sortedBy { it.agentNumber }.forEach { res ->
            if (y < height - 64f) {
                canvas.drawText(
                    "#${res.agentNumber} ${res.agentName}: ${res.decision.name} (${res.confidence}%) — ${res.headline.take(52)}",
                    64f,
                    y,
                    rowPaint
                )
                y += 42f
            }
        }

        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
        file
    }

    fun shareSnapshotFile(file: File, symbol: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Tradex AI Signal Report — $symbol")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Tradex AI Snapshot").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun shareSavedReportText(report: TradingReportDoc) {
        val dir = File(context.filesDir, "reports").apply { mkdirs() }
        val file = File(dir, "tradex_report_${report.symbol.replace(Regex("[^A-Za-z0-9]"), "_")}.txt")
        val content = buildString {
            appendLine("TRADEX AI — MASTER AI & 9-AGENT REPORT")
            appendLine("Instrument: ${report.symbol} (${report.marketCategory}) | Timeframe: ${report.timeframe}")
            appendLine("Decision: ${report.decision} | Confidence: ${report.confidence}% | R:R ${report.riskReward}")
            appendLine("Entry: ${formatNum(report.entryPrice)} | SL: ${formatNum(report.stopLoss)}")
            appendLine("TP1: ${formatNum(report.takeProfit1)} | TP2: ${formatNum(report.takeProfit2)}")
            appendLine()
            appendLine("Master AI Synthesis:")
            appendLine(report.masterSummary)
            appendLine()
            appendLine("9-Agent Breakdown:")
            appendLine(report.agentFindingsSummary)
        }
        file.writeText(content)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, content)
            putExtra(Intent.EXTRA_SUBJECT, "Tradex AI Report: ${report.symbol} (${report.decision})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Tradex AI Report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun formatNum(v: Double): String = String.format(Locale.US, "%.4f", v)
        .trimEnd('0').trimEnd('.')
}
