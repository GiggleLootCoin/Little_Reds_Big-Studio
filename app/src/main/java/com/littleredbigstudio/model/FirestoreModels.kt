package com.littleredbigstudio.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CreatorProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Independent Creator",
    val handle: String = "studio_creator",
    val stationName: String = "My Official Station",
    val bio: String = "",
    val websiteUrl: String = "",
    val publicVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreatorProfile(): CreatorProfile = CreatorProfile(
        id = id.ifBlank { "main" },
        displayName = displayName,
        handle = handle,
        stationName = stationName,
        bio = bio,
        websiteUrl = websiteUrl,
        isPublic = publicVisible,
    )

    companion object {
        fun toCreateMap(userId: String, profile: CreatorProfile): Map<String, Any> = mapOf(
            "userId" to userId,
            "displayName" to profile.displayName.take(120),
            "handle" to profile.handle.take(64),
            "stationName" to profile.stationName.take(140),
            "bio" to profile.bio.take(1000),
            "websiteUrl" to profile.websiteUrl.take(500),
            "publicVisible" to profile.isPublic,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )

        fun toUpdateMap(profile: CreatorProfile): Map<String, Any> = mapOf(
            "displayName" to profile.displayName.take(120),
            "handle" to profile.handle.take(64),
            "stationName" to profile.stationName.take(140),
            "bio" to profile.bio.take(1000),
            "websiteUrl" to profile.websiteUrl.take(500),
            "publicVisible" to profile.isPublic,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class StudioProjectDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "My First Session",
    val title: String = "",
    val brief: String = "",
    val direction: String = "",
    val lyrics: String = "",
    val storyboard: String = "",
    val aspectRatio: String = "16:9",
    val sceneCount: Long = 10L,
    val bpm: Long = 120L,
    val artifactCount: Long = 0L,
    val youtubeTitle: String = "",
    val youtubeDescription: String = "",
    val youtubeTags: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toStudioProject(): StudioProject = StudioProject(
        id = id.ifBlank { "default-project" },
        name = name.ifBlank { "My First Session" },
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
        title = title,
        brief = brief,
        direction = direction,
        lyrics = lyrics,
        storyboard = storyboard,
        aspectRatio = if (aspectRatio in ALLOWED_ASPECT_RATIOS) aspectRatio else "16:9",
        sceneCount = sceneCount.toInt().coerceIn(3, 24),
        bpm = bpm.toInt().coerceIn(40, 240),
        notes = notes,
        youtubePrep = YouTubePrepState(
            videoTitle = youtubeTitle,
            description = youtubeDescription,
            tags = youtubeTags,
        ),
    )

    companion object {
        val ALLOWED_ASPECT_RATIOS = setOf("16:9", "9:16", "1:1")

        fun sanitizeId(raw: String): String {
            val cleaned = raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(128)
            return cleaned.ifBlank { "project_default" }
        }

        private fun safeAspectRatio(raw: String): String =
            if (raw in ALLOWED_ASPECT_RATIOS) raw else "16:9"

        fun toCreateMap(userId: String, project: StudioProject): Map<String, Any> = mapOf(
            "userId" to userId,
            "name" to project.name.trim().ifBlank { "Untitled Project" }.take(160),
            "title" to project.title.take(200),
            "brief" to project.brief.take(4000),
            "direction" to project.direction.take(2000),
            "lyrics" to project.lyrics.take(20000),
            "storyboard" to project.storyboard.take(30000),
            "aspectRatio" to safeAspectRatio(project.aspectRatio),
            "sceneCount" to project.sceneCount.coerceIn(3, 24).toLong(),
            "bpm" to project.bpm.coerceIn(40, 240).toLong(),
            "artifactCount" to project.artifacts.size.coerceIn(0, 200).toLong(),
            "youtubeTitle" to project.youtubePrep.videoTitle.take(200),
            "youtubeDescription" to project.youtubePrep.description.take(5000),
            "youtubeTags" to project.youtubePrep.tags.take(1000),
            "notes" to project.notes.take(4000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )

        fun toUpdateMap(project: StudioProject): Map<String, Any> = mapOf(
            "name" to project.name.trim().ifBlank { "Untitled Project" }.take(160),
            "title" to project.title.take(200),
            "brief" to project.brief.take(4000),
            "direction" to project.direction.take(2000),
            "lyrics" to project.lyrics.take(20000),
            "storyboard" to project.storyboard.take(30000),
            "aspectRatio" to safeAspectRatio(project.aspectRatio),
            "sceneCount" to project.sceneCount.coerceIn(3, 24).toLong(),
            "bpm" to project.bpm.coerceIn(40, 240).toLong(),
            "artifactCount" to project.artifacts.size.coerceIn(0, 200).toLong(),
            "youtubeTitle" to project.youtubePrep.videoTitle.take(200),
            "youtubeDescription" to project.youtubePrep.description.take(5000),
            "youtubeTags" to project.youtubePrep.tags.take(1000),
            "notes" to project.notes.take(4000),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class StationItemDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val kind: String = "music",
    val title: String = "",
    val description: String = "",
    val assetUrl: String = "",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toStationItem(): StationItem = StationItem(
        id = id,
        kind = if (kind in ALLOWED_KINDS) kind else "other",
        title = title,
        description = description,
        assetUrl = assetUrl,
        visibility = if (visibility in ALLOWED_VISIBILITY) visibility else "public",
        createdAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
    )

    companion object {
        val ALLOWED_KINDS = setOf("music", "video", "artwork", "beat", "other")
        val ALLOWED_VISIBILITY = setOf("public", "private")

        fun sanitizeId(raw: String): String {
            val cleaned = raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(128)
            return cleaned.ifBlank { "item_default" }
        }

        fun isValidAssetUrl(url: String): Boolean {
            val clean = url.trim()
            return clean.isNotEmpty() && clean.length <= 1000 &&
                (clean.startsWith("https://") || clean.startsWith("http://") || clean.startsWith("content://"))
        }

        fun toCreateMap(userId: String, item: StationItem): Map<String, Any> = mapOf(
            "userId" to userId,
            "kind" to if (item.kind in ALLOWED_KINDS) item.kind else "other",
            "title" to item.title.trim().ifBlank { "Untitled Release" }.take(160),
            "description" to item.description.take(1000),
            "assetUrl" to item.assetUrl.trim().take(1000),
            "visibility" to if (item.visibility in ALLOWED_VISIBILITY) item.visibility else "public",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )

        fun toUpdateMap(item: StationItem): Map<String, Any> = mapOf(
            "kind" to if (item.kind in ALLOWED_KINDS) item.kind else "other",
            "title" to item.title.trim().ifBlank { "Untitled Release" }.take(160),
            "description" to item.description.take(1000),
            "assetUrl" to item.assetUrl.trim().take(1000),
            "visibility" to if (item.visibility in ALLOWED_VISIBILITY) item.visibility else "public",
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}
