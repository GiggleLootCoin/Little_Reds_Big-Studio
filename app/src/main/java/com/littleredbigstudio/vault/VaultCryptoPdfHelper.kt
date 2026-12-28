package com.littleredbigstudio.vault

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.littleredbigstudio.model.CollaboratorSplit
import com.littleredbigstudio.model.StudioProject
import com.littleredbigstudio.model.VaultCertificate
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real cryptographic proof-of-authorship (SHA-256) and native Android PdfDocument generator
 * for Little Red's Big Studio Release Vault certificates & collaborator split sheets.
 */
object VaultCryptoPdfHelper {

    fun computeMasterSha256(
        creatorName: String,
        project: StudioProject,
        timestampMs: Long,
        splits: List<CollaboratorSplit>,
    ): String {
        val canonicalPayload = buildString {
            append("LITTLE_REDS_BIG_STUDIO_VAULT_V1|")
            append("CREATOR=").append(creatorName.trim()).append('|')
            append("PROJECT_ID=").append(project.id).append('|')
            append("TITLE=").append(project.title.ifBlank { project.name }.trim()).append('|')
            append("BPM=").append(project.bpm).append('|')
            append("AUDIO=").append(project.audioName.orEmpty()).append('|')
            append("TIMESTAMP=").append(timestampMs).append('|')
            append("SPLITS=")
            splits.sortedBy { it.name.lowercase() }.forEach {
                append("${it.name}:${it.role}:${it.percentage};")
            }
            append("|BRIEF=").append(project.brief.trim())
            append("|LYRICS=").append(project.lyrics.trim())
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonicalPayload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Generates a museum-grade obsidian, crimson & gold Certificate + Split Sheet PDF and returns its File. */
    fun generateCertificatePdf(
        context: Context,
        creatorName: String,
        certificate: VaultCertificate,
        project: StudioProject,
    ): File {
        val pdf = PdfDocument()
        val pageWidth = 612
        val pageHeight = 792
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val c: Canvas = page.canvas

        // Pure obsidian luxury page background
        c.drawColor(Color.parseColor("#0A0404"))

        // Double gold/crimson certificate frame
        val outerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#E11D2E")
        }
        val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = Color.parseColor("#E6BE53")
        }
        c.drawRoundRect(RectF(24f, 24f, pageWidth - 24f, pageHeight - 24f), 14f, 14f, outerBorder)
        c.drawRoundRect(RectF(32f, 32f, pageWidth - 32f, pageHeight - 32f), 10f, 10f, innerBorder)

        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6BE53")
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 11f
            letterSpacing = 0.22f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 24f
        }
        val crimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E11D2E")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 12f
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5D8D8")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 11.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B59898")
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = 9.5f
        }
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#180A0A")
        }

        var y = 78f
        c.drawText("LITTLE RED'S BIG STUDIO  •  RELEASE VAULT", 52f, y, goldPaint)
        y += 32f
        c.drawText("Certificate of Authorship", 52f, y, titlePaint)
        y += 20f
        c.drawText("MASTER OWNERSHIP & COLLABORATOR SPLIT SHEET", 52f, y, crimsonPaint)
        y += 26f

        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        val sealedAt = dateFmt.format(Date(certificate.createdAt))

        // Summary box
        c.drawRoundRect(RectF(52f, y, pageWidth - 52f, y + 108f), 10f, 10f, cardFill)
        c.drawRoundRect(RectF(52f, y, pageWidth - 52f, y + 108f), 10f, 10f, innerBorder)
        var boxY = y + 26f
        c.drawText("WORK TITLE:   ${project.title.ifBlank { project.name }}", 68f, boxY, bodyPaint)
        boxY += 20f
        c.drawText("PRIMARY OWNER:   $creatorName", 68f, boxY, bodyPaint)
        boxY += 20f
        c.drawText("SEALED AT:   $sealedAt   •   BPM: ${project.bpm}   •   ASPECT: ${project.aspectRatio}", 68f, boxY, bodyPaint)
        boxY += 20f
        c.drawText("ISRC / CATALOG:   ${certificate.isrcCode.ifBlank { "Unassigned — add before distribution" }}", 68f, boxY, bodyPaint)
        y += 128f

        // SHA-256 Digest Block
        c.drawText("CRYPTOGRAPHIC SHA-256 FINGERPRINT", 52f, y, goldPaint)
        y += 14f
        c.drawRoundRect(RectF(52f, y, pageWidth - 52f, y + 48f), 8f, 8f, cardFill)
        c.drawText(certificate.sha256Hash.take(40), 66f, y + 20f, mutedPaint)
        c.drawText(certificate.sha256Hash.drop(40), 66f, y + 36f, mutedPaint)
        y += 68f

        // Split Sheet Table
        c.drawText("COLLABORATOR OWNERSHIP SPLITS", 52f, y, goldPaint)
        y += 16f
        c.drawRoundRect(RectF(52f, y, pageWidth - 52f, y + 26f + certificate.splits.size * 26f), 8f, 8f, cardFill)
        var rowY = y + 19f
        c.drawText("CONTRIBUTOR", 68f, rowY, crimsonPaint)
        c.drawText("ROLE", 260f, rowY, crimsonPaint)
        c.drawText("SHARE", 460f, rowY, crimsonPaint)
        rowY += 24f
        certificate.splits.forEach { sp ->
            c.drawText(sp.name.take(28), 68f, rowY, bodyPaint)
            c.drawText(sp.role.take(24), 260f, rowY, bodyPaint)
            c.drawText("${"%.1f".format(sp.percentage)}%", 460f, rowY, bodyPaint)
            rowY += 26f
        }
        y = rowY + 18f

        // Lyric Excerpt
        c.drawText("PROTECTED LYRICS EXCERPT", 52f, y, goldPaint)
        y += 18f
        val lines = project.lyrics.trim().ifBlank { "(No lyrics attached to this lock.)" }
            .lines().take(12)
        lines.forEach { line ->
            c.drawText(line.take(78), 52f, y, bodyPaint)
            y += 16f
        }

        // Footer seal
        c.drawText(
            "You Own Your Masters  •  Generated locally by Little Red's Big Studio  •  Keep master & lyrics unchanged to match hash.",
            52f,
            pageHeight - 50f,
            mutedPaint,
        )

        pdf.finishPage(page)

        val safeTitle = project.title.ifBlank { project.name }
            .replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "master" }
        val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
        val outFile = File(shareDir, "vault_certificate_${safeTitle}.pdf")
        try {
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return outFile
    }

    fun sharePdf(context: Context, pdfFile: File, title: String) {
        val shareDir = File(context.cacheDir, "share_exports").apply { mkdirs() }
        val shareableFile = if (pdfFile.parentFile?.canonicalPath == shareDir.canonicalPath) {
            pdfFile
        } else {
            File(shareDir, pdfFile.name).also { target ->
                if (target.absolutePath != pdfFile.absolutePath) {
                    pdfFile.copyTo(target, overwrite = true)
                }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareableFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, "Authorship Certificate — $title")
            putExtra(Intent.EXTRA_TEXT, "SHA-256 Proof of Authorship & Collaborator Split Sheet for \"$title\".")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Vault Certificate PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
