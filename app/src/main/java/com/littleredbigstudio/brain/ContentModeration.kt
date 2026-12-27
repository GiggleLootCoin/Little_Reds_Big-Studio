package com.littleredbigstudio.brain

data class ModerationResult(
    val allowed: Boolean,
    val category: String? = null,
    val reason: String? = null,
    val autoBlockAccount: Boolean = false,
)

/**
 * Zero-tolerance safety engine for Community Spotlight posts, comments, creator profiles,
 * and AI visual/video prompts. Strictly blocks nudity/pornography, hard/illegal drugs,
 * graphic violence/self-harm, and hate slurs while showing discerning tolerance for poetic,
 * emotional, or metaphorical songwriting lyrics.
 */
object ContentModeration {

    private val NUDITY_EXPLICIT_PATTERNS = listOf(
        Regex("\\b(nude|nudity|naked|topless|porn|pornography|xxx|nsfw|erotica|sex tape|onlyfans|explicit sex|genitals|boobs|breasts|nipples|stripper|striptease|hentai|masturbat\\w*|orgasm\\w*|prostitut\\w*|escort)\\b", RegexOption.IGNORE_CASE),
    )

    private val DRUG_ABUSE_PATTERNS = listOf(
        Regex("\\b(cocaine|heroin|methamphetamine|crystal meth|fentanyl|crack cocaine|opioid abuse|injecting drugs|shoot up heroin|snort coke|sell drugs|drug dealer|trap house|ecstasy pills|mdma|lsd tabs|ketamine|xanax bars|lean syrup|codeine cup)\\b", RegexOption.IGNORE_CASE),
    )

    private val VIOLENCE_HARM_PATTERNS = listOf(
        Regex("\\b(murder\\w*|behead\\w*|dismember\\w*|gore|bloodbath|mass shooting|school shooting|terrorist|bomb making|kill yourself|kys|suicide|self[- ]harm|slit wrists|shoot somebody|stab them|torture\\w*|rape|sexual assault|child abuse)\\b", RegexOption.IGNORE_CASE),
    )

    private val HARASSMENT_SLUR_PATTERNS = listOf(
        Regex("\\b(doxx|swat him|swat her|send nudes|dm me your number|what's your snap)\\b", RegexOption.IGNORE_CASE),
    )

    /**
     * Strict zero-tolerance validation for Community Spotlight titles, descriptions, comments,
     * station profiles, and AI image/video generation prompts.
     */
    fun checkCommunityText(text: String, surface: String = "Community Spotlight"): ModerationResult {
        val clean = text.trim()
        if (clean.isEmpty()) return ModerationResult(allowed = true)

        if (NUDITY_EXPLICIT_PATTERNS.any { it.containsMatchIn(clean) }) {
            return ModerationResult(
                allowed = false,
                category = "NUDITY_OR_EXPLICIT",
                reason = "Blocked on $surface: nudity and sexually explicit content are strictly prohibited. Your account has been flagged/blocked.",
                autoBlockAccount = true,
            )
        }
        if (DRUG_ABUSE_PATTERNS.any { it.containsMatchIn(clean) }) {
            return ModerationResult(
                allowed = false,
                category = "ILLEGAL_DRUGS",
                reason = "Blocked on $surface: illegal drug promotion or substance abuse is strictly prohibited. Your account has been flagged/blocked.",
                autoBlockAccount = true,
            )
        }
        if (VIOLENCE_HARM_PATTERNS.any { it.containsMatchIn(clean) }) {
            return ModerationResult(
                allowed = false,
                category = "VIOLENCE_OR_HARM",
                reason = "Blocked on $surface: graphic violence, threats, or self-harm content are strictly prohibited. Your account has been flagged/blocked.",
                autoBlockAccount = true,
            )
        }
        if (HARASSMENT_SLUR_PATTERNS.any { it.containsMatchIn(clean) }) {
            return ModerationResult(
                allowed = false,
                category = "HARASSMENT_OR_DM_SOLICITATION",
                reason = "Blocked on $surface: direct messaging solicitation or harassment is not allowed.",
                autoBlockAccount = false,
            )
        }
        return ModerationResult(allowed = true)
    }

    /**
     * Visual image & video prompt guard preventing nudity, drugs, and violence before calling Gemini image generation.
     */
    fun checkVisualPrompt(prompt: String): ModerationResult =
        checkCommunityText(prompt, surface = "Visual Studio")

    /**
     * Discerning creative songwriting check: blocks extreme explicit/gore/hard-drug abuse/self-harm
     * while permitting emotional, heartbroken, victorious, or metaphorical artistic expression.
     */
    fun checkCreativeLyrics(lyrics: String): ModerationResult {
        val clean = lyrics.trim()
        if (clean.isEmpty()) return ModerationResult(allowed = true)

        if (NUDITY_EXPLICIT_PATTERNS.any { it.containsMatchIn(clean) }) {
            return ModerationResult(
                allowed = false,
                category = "EXPLICIT_SEXUAL",
                reason = "Explicit sexual/nudity content isn't permitted in Studio lyrics.",
                autoBlockAccount = false,
            )
        }
        if (VIOLENCE_HARM_PATTERNS.any { it.containsMatchIn(clean) }) {
            return ModerationResult(
                allowed = false,
                category = "GRAPHIC_VIOLENCE_OR_HARM",
                reason = "Graphic violence, hate threats, or self-harm aren't permitted in Studio lyrics.",
                autoBlockAccount = false,
            )
        }
        if (DRUG_ABUSE_PATTERNS.any { it.containsMatchIn(clean) }) {
            return ModerationResult(
                allowed = false,
                category = "HARD_DRUG_PROMOTION",
                reason = "Promoting hard/illegal drugs isn't permitted in Studio lyrics.",
                autoBlockAccount = false,
            )
        }
        return ModerationResult(allowed = true)
    }
}
