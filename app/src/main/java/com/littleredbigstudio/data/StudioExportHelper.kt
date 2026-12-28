package com.littleredbigstudio.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.littleredbigstudio.model.CoverArtVersion
import com.littleredbigstudio.model.StudioProject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Handles private internal storage isolation vs user-facing export/download destinations
 * (SAF CreateDocument, ShareSheet via FileProvider exports/, ZIP project bundles, and
 * non-destructive Cover Art typography rendering).
 */
object StudioExportHelper {
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    fun privateBuddyVoiceDir(context: Context): File =
        File(context.filesDir, "private_buddy_voice").apply { mkdirs() }

    fun privateUserVoicesDir(context: Context, uidOrLocal: String): File {
        val safeUid = uidOrLocal.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "local_device" }
        return File(context.filesDir, "private_voice_models/$safeUid").apply { mkdirs() }
    }

    fun privateCoverDir(context: Context): File =
        File(context.filesDir, "private_covers").apply { mkdirs() }

    fun privateProfileDir(context: Context): File =
        File(context.filesDir, "private_profiles").apply { mkdirs() }

    fun privateVideoScenesDir(context: Context, projectId: String): File {
        val safeId = projectId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "default" }
        return File(context.filesDir, "private_video_scenes/$safeId").apply { mkdirs() }
    }

    fun privateMyVoiceDir(context: Context, projectId: String): File {
        val safeId = projectId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "default" }
        return File(context.filesDir, "private_my_voice/$safeId").apply { mkdirs() }
    }

    fun exportDir(context: Context): File =
        File(context.filesDir, "exports").apply { mkdirs() }

    fun copyUriToPrivateFile(context: Context, uri: Uri, destFile: File): Boolean = runCatching {
        destFile.parentFile?.mkdirs()
        if (uri.scheme == "file") {
            val src = File(uri.path.orEmpty())
            if (src.absolutePath != destFile.absolutePath) {
                src.copyTo(destFile, overwrite = true)
            }
            return true
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: return false
        true
    }.getOrDefault(false)

    fun writeFileToSafDestination(context: Context, sourceFile: File, destUri: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out) }
        } ?: return false
        true
    }.getOrDefault(false)

    fun writeBytesToSafDestination(context: Context, bytes: ByteArray, destUri: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(destUri)?.use { out -> out.write(bytes) } ?: return false
        true
    }.getOrDefault(false)

    fun shareExportFile(context: Context, file: File, mimeType: String, title: String) {
        val publicCopy = File(exportDir(context), file.name)
        if (publicCopy.absolutePath != file.absolutePath) {
            file.copyTo(publicCopy, overwrite = true)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", publicCopy)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Export $title").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    /**
     * Composites crisp non-destructive typography onto the square cover artwork bitmap
     * so renaming a song updates cover title cleanly without regenerating the AI image.
     */
    fun renderCoverWithTypography(
        baseBitmap: Bitmap,
        titleText: String,
        subtitleText: String,
        fontStyle: String,
        textColorHex: String,
        textPosition: String,
    ): Bitmap {
        val size = 1024
        val scaled = Bitmap.createScaledBitmap(baseBitmap, size, size, true)
        val out = scaled.copy(Bitmap.Config.ARGB_8888, true)
        if (scaled !== baseBitmap && scaled !== out) {
            scaled.recycle()
        }
        val canvas = Canvas(out)

        val cleanTitle = titleText.trim()
        val cleanSub = subtitleText.trim()
        if (cleanTitle.isEmpty() && cleanSub.isEmpty()) return out

        val colorInt = runCatching { Color.parseColor(textColorHex) }.getOrDefault(Color.parseColor("#FFD166"))
        val typeface = if (fontStyle == "cinzel") {
            Typeface.create(Typeface.SERIF, Typeface.BOLD)
        } else {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        // Subtle dark legibility band behind text
        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val yCenter = when (textPosition) {
            "TOP" -> size * 0.16f
            "CENTER" -> size * 0.50f
            else -> size * 0.83f
        }
        bandPaint.color = Color.argb(145, 8, 2, 3)
        canvas.drawRect(0f, yCenter - 110f, size.toFloat(), yCenter + 110f, bandPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
            textSize = if (cleanTitle.length > 20) 56f else 72f
            setShadowLayer(14f, 0f, 4f, Color.BLACK)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            this.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            textSize = 30f
            letterSpacing = 0.14f
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
        }

        if (cleanTitle.isNotEmpty()) {
            val bounds = Rect()
            titlePaint.getTextBounds(cleanTitle, 0, cleanTitle.length, bounds)
            canvas.drawText(cleanTitle.take(36), size * 0.5f, yCenter, titlePaint)
        }
        if (cleanSub.isNotEmpty()) {
            canvas.drawText(cleanSub.uppercase().take(40), size * 0.5f, yCenter + 54f, subPaint)
        }
        return out
    }

    fun exportCoverImage(
        context: Context,
        version: CoverArtVersion,
        asJpeg: Boolean,
        outFile: File,
    ): File? {
        val base = BitmapFactory.decodeFile(version.imagePath) ?: return null
        val rendered = try {
            renderCoverWithTypography(
                baseBitmap = base,
                titleText = version.titleOverlay,
                subtitleText = version.subtitleOverlay,
                fontStyle = version.fontStyle,
                textColorHex = version.textColorHex,
                textPosition = version.textPosition,
            )
        } finally {
            base.recycle()
        }
        return try {
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos ->
                rendered.compress(
                    if (asJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG,
                    95,
                    fos,
                )
            }
            outFile
        } finally {
            rendered.recycle()
        }
    }

    /**
     * Packages complete project bundle ZIP containing metadata JSON, lyrics TXT,
     * rendered mix WAV/M4A, instrumental, isolated & converted vocals, and cover art.
     */
    fun createProjectZipBundle(
        context: Context,
        project: StudioProject,
        outZipFile: File,
    ): File {
        val renderedCovers = mutableListOf<File>()
        project.coverVersions.forEachIndexed { idx, cv ->
            val renderedTmp = File(context.cacheDir, "zip_cover_$idx.png")
            exportCoverImage(context, cv, asJpeg = false, outFile = renderedTmp)?.let { renderedCovers.add(it) }
        }
        return try {
            createProjectZipBundle(project, outZipFile, renderedCovers)
        } finally {
            renderedCovers.forEach { runCatching { it.delete() } }
        }
    }

    fun createProjectZipBundle(
        project: StudioProject,
        outZipFile: File,
        renderedCoverFiles: List<File> = emptyList(),
    ): File {
        outZipFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outZipFile))).use { zip ->
            fun addTextEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            fun addFileIfExists(entryName: String, path: String?) {
                if (path.isNullOrBlank()) return
                val f = File(path)
                if (!f.exists() || !f.isFile) return
                zip.putNextEntry(ZipEntry(entryName))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }

            addTextEntry("project_metadata.json", json.encodeToString(project))
            addTextEntry(
                "lyrics.txt",
                buildString {
                    appendLine(project.title.ifBlank { project.name })
                    appendLine("Genre: ${project.songSpec.genre} | Mood: ${project.songSpec.mood} | ${project.bpm} BPM")
                    appendLine()
                    appendLine(project.lyrics.ifBlank { "(No lyrics entered)" })
                },
            )
            addFileIfExists("audio/master_mix.wav", project.mixEffects.lastRenderedWavPath ?: project.myVoiceSession.cachedFinalMixPath)
            addFileIfExists("audio/master_mix.m4a", project.mixEffects.lastRenderedM4aPath)
            addFileIfExists("stems/instrumental.wav", project.myVoiceSession.cachedInstrumentalPath)
            addFileIfExists("stems/original_vocals.wav", project.myVoiceSession.cachedOriginalVocalsPath)
            addFileIfExists("stems/converted_vocals.wav", project.myVoiceSession.cachedConvertedVocalsPath)
            addFileIfExists("stems/overdub_vocals.wav", project.myVoiceSession.cachedOverdubVocalPath)

            renderedCoverFiles.forEachIndexed { idx, coverFile ->
                addFileIfExists("artwork/cover_v${idx + 1}.png", coverFile.absolutePath)
            }
        }
        return outZipFile
    }
}
