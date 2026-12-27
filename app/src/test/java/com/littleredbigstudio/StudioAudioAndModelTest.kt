package com.littleredbigstudio

import com.littleredbigstudio.audio.RvcArchitecture
import com.littleredbigstudio.audio.RvcModelInspector
import com.littleredbigstudio.audio.StudioAudioEngine
import com.littleredbigstudio.data.BuddyVoiceManager
import com.littleredbigstudio.data.StudioExportHelper
import com.littleredbigstudio.data.StudioRepository
import com.littleredbigstudio.model.CoverArtVersion
import com.littleredbigstudio.model.MixMasteringEffects
import com.littleredbigstudio.model.MixTimelineClip
import com.littleredbigstudio.model.MyVoiceSongSession
import com.littleredbigstudio.model.OwnerBuddyVoiceModel
import com.littleredbigstudio.model.RvcConversionSettings
import com.littleredbigstudio.model.SongCreationSpec
import com.littleredbigstudio.model.StudioPersistedState
import com.littleredbigstudio.model.StudioProject
import com.littleredbigstudio.model.UserVoiceProfile
import com.littleredbigstudio.model.VoiceSampleKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.sin

class StudioAudioAndModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun rvcModelInspectorDistinguishesValidRvcCheckpointsFromFakesAndHuBert() {
        // 1. Text file renamed to .pth must be rejected
        val fakePth = tempFolder.newFile("fake_model.pth")
        fakePth.writeText("not a pytorch checkpoint at all just a long plain text document pretending to be weights")
        val fakeRes = RvcModelInspector.inspectModelBundle(fakePth, "fake_model.pth")
        assertFalse(fakeRes.valid)
        assertEquals(RvcArchitecture.UNKNOWN, fakeRes.architecture)

        // 2. Real PyTorch ZIP structure containing RVC synthesizer keys + config + matching 768-dim FAISS .index
        val validPth = tempFolder.newFile("RedVoice_v2_48k.pth")
        writeSyntheticPyTorchZip(
            validPth,
            pickleIdentifiers = "model enc_p.emb_phone 768 dec.ups dec.resblocks flow.flows emb_pitch 48000",
        )
        val configJson = tempFolder.newFile("config.json")
        configJson.writeText("""{"sr":48000,"version":"v2","f0":1}""")

        val index768 = tempFolder.newFile("added_v2.index")
        writeSyntheticFaissIndex(index768, dimension = 768)

        val goodRes = RvcModelInspector.inspectModelBundle(
            primaryFile = validPth,
            primaryName = "RedVoice_v2_48k.pth",
            indexFile = index768,
            indexName = "added_v2.index",
            configFile = configJson,
        )
        assertTrue("Expected valid RVC v2 bundle: ${goodRes.issues}", goodRes.valid)
        assertEquals(RvcArchitecture.RVC_V2, goodRes.architecture)
        assertEquals(48000, goodRes.sampleRateHz)
        assertEquals(true, goodRes.f0PitchGuided)
        assertEquals(true, goodRes.indexCompatible)

        // 3. Mismatched 256-dim FAISS index on 768-dim RVC_V2 model must be flagged incompatible
        val index256 = tempFolder.newFile("wrong_v1.index")
        writeSyntheticFaissIndex(index256, dimension = 256)
        val mismatchRes = RvcModelInspector.inspectModelBundle(
            primaryFile = validPth,
            primaryName = "RedVoice_v2_48k.pth",
            indexFile = index256,
            indexName = "wrong_v1.index",
        )
        assertFalse(mismatchRes.valid)
        assertEquals(false, mismatchRes.indexCompatible)

        // 4. Support model like HuBERT base must be rejected as synthesizer checkpoint
        val hubertPth = tempFolder.newFile("hubert_base.pth")
        writeSyntheticPyTorchZip(hubertPth, pickleIdentifiers = "feature_extractor layer_norm pos_conv")
        val hubertRes = RvcModelInspector.inspectModelBundle(hubertPth, "hubert_base.pth")
        assertFalse(hubertRes.valid)
        assertEquals(RvcArchitecture.UNKNOWN, hubertRes.architecture)

        // 5. Safetensors checkpoint validation
        val validSt = tempFolder.newFile("buddy_v2.safetensors")
        writeSyntheticSafetensors(validSt, """{"enc_p.weight":{"shape":[768,192],"dtype":"F32"},"dec.weight":{"shape":[192],"dtype":"F32"}}""")
        val stRes = RvcModelInspector.inspectModelBundle(validSt, "buddy_v2.safetensors")
        assertTrue(stRes.valid)
        assertEquals(RvcArchitecture.SAFETENSORS_RVC, stRes.architecture)
    }

    @Test
    fun buddyVoicePronunciationAndChunkingPreserveMeaningAndFullLength() {
        val normalized = BuddyVoiceManager.normalizePronunciation(
            "Check the RVC model at 120 BPM targeting -14 LUFS with clean DSP in WAV format.",
        )
        assertTrue(normalized.contains("R V C"))
        assertTrue(normalized.contains("beats per minute"))
        assertTrue(normalized.contains("lufs"))
        assertTrue(normalized.contains("D S P"))
        assertTrue(normalized.contains("wave"))

        val longParagraph = (1..18).joinToString(" ") {
            "Part $it confirms Buddy delivers every single sentence completely without early cutoffs or silent truncation."
        }
        val chunks = BuddyVoiceManager.splitIntoSpeakableChunks(longParagraph, maxChars = 300)
        assertTrue(chunks.size >= 6)
        assertEquals(longParagraph, chunks.joinToString(" "))
    }

    @Test
    fun wavRoundTripAndDspVocalDetectionWorkAccurately() {
        val sr = 44100
        val seconds = 6
        val monoFrames = sr * seconds

        // 1. Clean 220 Hz sine voice sample -> SUITABLE_REFERENCE / peak / F0 verification
        val voiceSine = FloatArray(monoFrames) { i ->
            0.45f * sin(2.0 * PI * 220.0 * i / sr).toFloat()
        }
        val diagClean = StudioAudioEngine.analyzeVoiceSample(voiceSine, sr, VoiceSampleKind.SINGING)
        assertTrue(diagClean.snrDb > 20f)
        assertTrue(diagClean.clippingPercent < 0.5f)
        assertTrue(diagClean.f0MedianHz in 205f..235f)
        assertEquals("SUITABLE_REFERENCE", diagClean.verdict)

        // 2. Clipped sample must trigger NOISY_OR_CLIPPED warning
        val clipped = FloatArray(sr * 5) { i ->
            if (i % 10 < 5) 1.0f else -1.0f
        }
        val diagClip = StudioAudioEngine.analyzeVoiceSample(clipped, sr, VoiceSampleKind.SPEAKING)
        assertEquals("NOISY_OR_CLIPPED", diagClip.verdict)
        assertTrue(diagClip.warnings.any { it.contains("Clipping", ignoreCase = true) })

        // 3. Mono WAV write -> header parse -> PCM decode round-trip
        val monoWav = tempFolder.newFile("mono_voice.wav")
        StudioAudioEngine.writeMonoWav(voiceSine, sr, monoWav)
        val hdr = StudioAudioEngine.readWavHeader(monoWav)
        assertNotNull(hdr)
        assertEquals(sr, hdr!!.first)
        assertEquals(1, hdr.second)
        val decoded = StudioAudioEngine.readWavAsPcm(monoWav)
        assertNotNull(decoded)
        assertEquals(monoFrames, decoded!!.samples.size)

        // 4. Center vocal detection vs stereo-wide instrumental detection
        val centeredSong = FloatArray(sr * 2 * 2) // 2s stereo
        for (i in 0 until sr * 2) {
            val v = 0.5f * sin(2.0 * PI * 650.0 * i / sr).toFloat()
            centeredSong[i * 2] = v
            centeredSong[i * 2 + 1] = v
        }
        val centerCheck = StudioAudioEngine.detectSongVocals(centeredSong, sr, 2)
        assertTrue("Expected centered 650Hz melody to detect vocals", centerCheck.hasVocals)

        val wideSubInstrumental = FloatArray(sr * 2 * 2)
        for (i in 0 until sr * 2) {
            val sidePad = 0.5f * sin(2.0 * PI * 180.0 * i / sr).toFloat()
            wideSubInstrumental[i * 2] = sidePad
            wideSubInstrumental[i * 2 + 1] = -sidePad
        }
        val instCheck = StudioAudioEngine.detectSongVocals(wideSubInstrumental, sr, 2)
        assertFalse("Expected phase-wide low pad to read instrumental-only", instCheck.hasVocals)

        // 5. Mid/Side separation & 24-bit Stereo WAV export round-trip
        val stems = StudioAudioEngine.separateMidSideDsp(centeredSong, sr, 2)
        assertEquals(centeredSong.size, stems.instrumentalStereo.size)
        assertEquals(centeredSong.size, stems.vocalsStereo.size)

        val polished = StudioAudioEngine.processVocalDsp(
            samples = voiceSine.copyOfRange(0, sr),
            sampleRateHz = sr,
            channels = 1,
            noiseReduction = 0.5f,
            vocalClarity = 0.6f,
            pitchSemitones = 2,
        )
        assertEquals(sr * 2, polished.size)

        val wav24 = tempFolder.newFile("master_24bit.wav")
        StudioAudioEngine.writeStereoWav(polished, sr, wav24, bitDepth24 = true)
        val decoded24 = StudioAudioEngine.readWavAsPcm(wav24)
        assertNotNull(decoded24)
        assertEquals(2, decoded24!!.channels)
        assertEquals(polished.size, decoded24.samples.size)

        val bins = StudioAudioEngine.computeWaveformBins(polished, channels = 2, binCount = 32)
        assertEquals(32, bins.size)
    }

    @Test
    fun persistedStatePreservesUserIsolationRightsAndProjectBundleZip() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val mixWav = tempFolder.newFile("mix.wav").apply { writeBytes(ByteArray(128)) }
        val instWav = tempFolder.newFile("inst.wav").apply { writeBytes(ByteArray(128)) }
        val coverImg = tempFolder.newFile("cover.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        val proj = StudioProject(
            id = "proj-master-test",
            name = "Ruby Horizon",
            title = "Ruby Horizon",
            bpm = 112,
            lyrics = "Standing under neon glass, my voice breaks through.",
            songSpec = SongCreationSpec(
                genre = "Dream Pop",
                mood = "Radiant",
                bpm = 112,
                instrumentation = "Analog synth, live bass",
                vocalStyle = "Singing",
            ),
            coverVersions = listOf(
                CoverArtVersion(
                    id = "cov1",
                    titleOverlay = "Ruby Horizon",
                    imagePath = coverImg.absolutePath,
                    promptUsed = "Obsidian crimson glass neon sky",
                ),
            ),
            activeCoverVersionId = "cov1",
            myVoiceSession = MyVoiceSongSession(
                songUri = "file:///ruby_demo.mp3",
                rightsConfirmed = true,
                rightsConfirmedAtUtc = "2026-12-27T15:00:00Z",
                rightsProjectId = "proj-master-test",
                cachedInstrumentalPath = instWav.absolutePath,
                cachedFinalMixPath = mixWav.absolutePath,
                conversionSettings = RvcConversionSettings(masteringPreset = "Natural Blend", pitchSemitones = 0),
            ),
            mixClips = listOf(
                MixTimelineClip(
                    id = "c1",
                    lane = "INSTRUMENTAL",
                    name = "Master Stem",
                    sourcePathOrUri = mixWav.absolutePath,
                ),
            ),
            mixEffects = MixMasteringEffects(lastRenderedWavPath = mixWav.absolutePath, lastMeasuredLufs = -13.8f),
        )

        val state = StudioPersistedState(
            activeProjectId = "proj-master-test",
            projects = listOf(proj),
            ownerBuddyModel = OwnerBuddyVoiceModel(
                id = "owner-1",
                displayName = "Red Master v2",
                architecture = "RVC v2 (ContentVec 768-dim)",
                format = "pth",
                sampleRateHz = 48000,
                f0PitchGuided = true,
                embedderHint = "ContentVec (768-dim)",
                primaryPath = mixWav.absolutePath,
                fileSizeBytes = 128L,
                sha256 = "abc123",
                validated = true,
                validationSummary = "RVC v2 verified",
                testApproved = true,
                activeDefault = true,
            ),
            userVoiceProfiles = listOf(
                UserVoiceProfile(id = "uv1", ownerUid = "uid-red", name = "Red Acoustic", sampleKind = VoiceSampleKind.SINGING),
                UserVoiceProfile(id = "uv2", ownerUid = "uid-guest", name = "Guest Voice", sampleKind = VoiceSampleKind.SPEAKING),
            ),
        )

        val normalized = StudioRepository.ensureProjectNormalized(state)
        val roundTrip = json.decodeFromString<StudioPersistedState>(json.encodeToString(normalized))
        assertTrue(roundTrip.ownerBuddyModel?.activeDefault == true)
        assertTrue(roundTrip.ownerBuddyModel?.testApproved == true)
        assertEquals(1, roundTrip.userVoiceProfiles.count { it.ownerUid == "uid-red" })
        assertEquals("proj-master-test", roundTrip.projects.first().myVoiceSession.rightsProjectId)

        // Create ZIP project bundle & inspect entries
        val outZip = File(tempFolder.root, "bundle_export.zip")
        StudioExportHelper.createProjectZipBundle(
            project = proj,
            outZipFile = outZip,
            renderedCoverFiles = listOf(coverImg),
        )
        assertTrue(outZip.exists() && outZip.length() > 100)
        ZipFile(outZip).use { zf ->
            val names = zf.entries().asSequence().map { it.name }.toSet()
            assertTrue("project_metadata.json" in names)
            assertTrue("lyrics.txt" in names)
            assertTrue("audio/master_mix.wav" in names)
            assertTrue("stems/instrumental.wav" in names)
            assertTrue("artwork/cover_v1.png" in names)
        }
    }

    private fun writeSyntheticPyTorchZip(file: File, pickleIdentifiers: String) {
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putNextEntry(ZipEntry("archive/data.pkl"))
            zip.write(pickleIdentifiers.toByteArray(Charsets.US_ASCII))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("archive/version"))
            zip.write("3\n".toByteArray(Charsets.US_ASCII))
            zip.closeEntry()
        }
    }

    private fun writeSyntheticFaissIndex(file: File, dimension: Int) {
        val bb = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("IxF2".toByteArray(Charsets.US_ASCII))
        bb.putInt(dimension)
        file.writeBytes(bb.array())
    }

    private fun writeSyntheticSafetensors(file: File, headerJson: String) {
        val hdr = headerJson.toByteArray(Charsets.UTF_8)
        val len = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(hdr.size.toLong()).array()
        file.writeBytes(len + hdr + ByteArray(64))
    }

    @Test
    fun proDspFeaturesFourStemSplitApplioControllaHarmoniesAndExtendWork() {
        val sr = 44100
        val frames = sr * 3
        val mix = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val bassSub = 0.35f * sin(2.0 * PI * 75.0 * i / sr).toFloat()
            val voxMid = 0.35f * sin(2.0 * PI * 520.0 * i / sr).toFloat()
            val padSide = 0.20f * sin(2.0 * PI * 1400.0 * i / sr).toFloat()
            mix[i * 2] = (bassSub + voxMid + padSide).coerceIn(-0.98f, 0.98f)
            mix[i * 2 + 1] = (bassSub + voxMid - padSide).coerceIn(-0.98f, 0.98f)
        }

        // 1. BandLab-grade 4-stem separator
        val four = StudioAudioEngine.separateFourStemsDsp(mix, sr, 2)
        assertEquals(frames * 2, four.vocalsStereo.size)
        assertEquals(frames * 2, four.drumsStereo.size)
        assertEquals(frames * 2, four.bassStereo.size)
        assertEquals(frames * 2, four.otherStereo.size)
        val bassEnergy = four.bassStereo.map { kotlin.math.abs(it) }.average()
        val sideOtherEnergy = four.otherStereo.map { kotlin.math.abs(it) }.average()
        assertTrue("Expected non-zero bass stem separation", bassEnergy > 0.05)
        assertTrue("Expected non-zero other/stereo stem separation", sideOtherEnergy > 0.02)

        // 2. Applio De-Ess + De-Reverb + Auto-Pitch scale polish
        val dryMono = FloatArray(sr * 2) { i -> 0.4f * sin(2.0 * PI * 440.0 * i / sr).toFloat() }
        val polished = StudioAudioEngine.processVocalDsp(
            samples = dryMono,
            sampleRateHz = sr,
            channels = 1,
            noiseReduction = 0.35f,
            vocalClarity = 0.65f,
            pitchSemitones = 0,
            deEss = true,
            deReverb = 0.45f,
            autoPitchScaleKey = "C Minor",
        )
        assertEquals(dryMono.size * 2, polished.size)

        // 3. Controlla Voice Harmony Stack + Dual-Voice Blend
        val secondRef = FloatArray(sr) { i -> 0.3f * sin(2.0 * PI * 330.0 * i / sr).toFloat() }
        val harmonized = StudioAudioEngine.renderHarmonyAndBlendDsp(
            leadSamples = polished,
            sampleRateHz = sr,
            channels = 2,
            harmonyMode = "Trio Stack",
            harmonyMix = 0.45f,
            secondarySamples = secondRef,
            secondaryBlendRatio = 0.35f,
        )
        assertEquals(polished.size, harmonized.size)
        assertTrue("Expected harmonized waveform variation", harmonized.any { kotlin.math.abs(it) > 0.1f })

        // 4. Suno/Flow Extend Audio Track DSP
        val extended = StudioAudioEngine.extendAudioTrackDsp(mix, sr, 2, extraSeconds = 2)
        assertTrue("Expected extended buffer to grow", extended.size > mix.size)

        // 5. Pro model JSON serialization round-trip
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val spec = SongCreationSpec(
            styleInfluence = 0.85f,
            creativeWeirdness = 0.60f,
            excludeStyles = "autotune trap hi-hats",
            musicalKey = "F# Minor",
            timeSignature = "6/8",
        )
        val rvc = RvcConversionSettings(
            deEss = true,
            deReverb = 0.55f,
            autoPitchKey = "F# Minor",
            harmonyMode = "Power +5th",
            harmonyMix = 0.40f,
            secondaryBlendProfileId = "uv2",
            secondaryBlendRatio = 0.25f,
        )
        val proj = StudioProject(
            id = "p-pro",
            name = "My First Session",
            songSpec = spec,
            myVoiceSession = MyVoiceSongSession(conversionSettings = rvc),
            lastExportedVideoPath = "/tmp/video.mp4",
        )
        val decoded = json.decodeFromString<StudioProject>(json.encodeToString(proj))
        assertEquals("F# Minor", decoded.songSpec.musicalKey)
        assertEquals("6/8", decoded.songSpec.timeSignature)
        assertEquals("Power +5th", decoded.myVoiceSession.conversionSettings.harmonyMode)
        assertEquals("/tmp/video.mp4", decoded.lastExportedVideoPath)
    }
}
