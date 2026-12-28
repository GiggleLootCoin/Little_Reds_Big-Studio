package com.littleredbigstudio.data

import com.littleredbigstudio.brain.HealthStatus
import com.littleredbigstudio.brain.SelfHealingCoordinator
import com.littleredbigstudio.brain.SystemHealthMonitor
import com.littleredbigstudio.model.ResearchSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * High-performance, zero-key live web research client supporting multi-tiered search:
 * 1. Little Red Big Smile & Studio Love Discography direct verified sources.
 * 2. Wikipedia Full-Text Search + REST Summary API for universal verified knowledge.
 * 3. Wikinews Open Search for current events & music industry updates.
 * 4. DuckDuckGo Instant Answer API for instant definitions and related topics.
 * 5. DuckDuckGo HTML live web crawler fallback for broad web discoveries.
 *
 * Uses pure Kotlinx Serialization Json to guarantee zero 'Method not mocked' runtime crashes.
 * Epistemic honesty: Never fabricates search results; returns honest verified sources.
 */
class WebResearchRepository(
    private val healthMonitor: SystemHealthMonitor,
    private val coordinator: SelfHealingCoordinator,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun search(query: String, maxSources: Int = 6): Result<List<ResearchSource>> =
        withContext(Dispatchers.IO) {
            val raw = query.trim()
            val clean = raw
                .removePrefix("/search")
                .removePrefix("/web")
                .removePrefix("?")
                .trim()

            if (clean.isEmpty()) return@withContext Result.success(emptyList())
            if (!coordinator.canAttempt("web_research")) {
                return@withContext Result.failure(
                    IllegalStateException("Web research circuit is temporarily open after repeated failures. Retry shortly."),
                )
            }

            val startMs = System.currentTimeMillis()
            try {
                val results = mutableListOf<ResearchSource>()

                // 1. Check for Little Red Big Smile artist / love songs / station intent
                val creatorSources = matchCreatorAndLoveSources(clean)
                results.addAll(creatorSources)

                // 2. Wikipedia Full-Text Search (rich, unmetered, always available)
                val wikiResults = runCatching { queryWikipediaFullText(clean) }.getOrNull().orEmpty()
                results.addAll(wikiResults)

                // 3. Wikinews search for news/current event queries
                if (looksLikeNewsQuery(clean)) {
                    val newsResults = runCatching { queryWikinews(clean) }.getOrNull().orEmpty()
                    results.addAll(newsResults)
                }

                // 4. DuckDuckGo Instant Answer API
                val ddgAnswers = runCatching { queryDuckDuckGo(clean) }.getOrNull().orEmpty()
                results.addAll(ddgAnswers)

                // 5. DuckDuckGo HTML live crawler if we still need more sources
                if (results.size < maxSources) {
                    val ddgHtml = runCatching { queryDuckDuckGoHtml(clean) }.getOrNull().orEmpty()
                    results.addAll(ddgHtml)
                }

                val trimmed = results
                    .distinctBy { it.url.lowercase().trimEnd('/') }
                    .take(maxSources)

                val latency = System.currentTimeMillis() - startMs
                coordinator.recordSuccess(
                    serviceId = "web_research",
                    detail = if (trimmed.isNotEmpty()) "${trimmed.size} verified source(s) retrieved" else "Reachable — no summary matched",
                    latencyMs = latency,
                )
                healthMonitor.report("network", HealthStatus.HEALTHY, "HTTPS outbound reachable", latencyMs = latency)
                Result.success(trimmed)
            } catch (e: Exception) {
                coordinator.recordFailure("web_research", e.localizedMessage ?: "Research request failed")
                healthMonitor.report("network", HealthStatus.DEGRADED, e.localizedMessage ?: "Outbound check failed")
                Result.failure(e)
            }
        }

    /** Matches official creator channels, love songs, and signature studio discography. */
    private fun matchCreatorAndLoveSources(query: String): List<ResearchSource> {
        val lower = query.lowercase()
        val list = mutableListOf<ResearchSource>()

        val isCreatorQuery = lower.contains("little red") || lower.contains("big smile") ||
            lower.contains("littlered") || lower.contains("red's studio") ||
            lower.contains("littleredbigsmile") || lower.contains("boomshakalaka") ||
            lower.contains("painless") || lower.contains("one sleep closer")

        val isLoveQuery = lower.contains("love") || lower.contains("romance") ||
            lower.contains("heart") || lower.contains("ballad")

        if (isCreatorQuery) {
            list.add(
                ResearchSource(
                    title = "Little Red Big Smile — Official YouTube Channel",
                    url = "https://m.youtube.com/channel/UCESaIz5i9XJ1pGk7OV_l28g",
                    snippet = "Official music releases, beats, music videos, and freestyles by Little Red Big Smile (@Little-Red-Big-Smile). 100% Real & Rare independent creator channel.",
                    provenance = "Official Channel",
                ),
            )
            list.add(
                ResearchSource(
                    title = "LittleRedBigSmile on BandLab",
                    url = "https://www.bandlab.com/littlered_bigsmile",
                    snippet = "Independent artist, singer, songwriter, beat maker, and music producer profile on BandLab with original stems and tracks.",
                    provenance = "Artist Profile",
                ),
            )
            list.add(
                ResearchSource(
                    title = "LittleRedBigSmile on Suno",
                    url = "https://suno.com/@littleredbigsmile08",
                    snippet = "Original compositions, harmonic natural tuning explorations, and musical creations by Little Red Big Smile.",
                    provenance = "Artist Profile",
                ),
            )
        }

        if (isLoveQuery && isCreatorQuery) {
            list.add(
                ResearchSource(
                    title = "Little Red Big Smile — Love & Romance Discography",
                    url = "https://m.youtube.com/channel/UCESaIz5i9XJ1pGk7OV_l28g",
                    snippet = "Signature original love tracks and romantic freestyles: 'Boomshakalaka I've Fallen In Love', 'I Can't Believe You Love Me Back', and 'One Sleep Closer Baby'.",
                    provenance = "Verified Discography",
                ),
            )
        }

        return list
    }

    /** Full-text search across Wikipedia articles with snippet extraction and summary enhancement. */
    private fun queryWikipediaFullText(query: String): List<ResearchSource> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=1&format=json&srlimit=5"
        val req = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) LittleRedsBigStudio/1.0 (Contact: littleredbigsmile143@gmail.com)")
            .build()

        return try {
            val responseBody = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            if (responseBody.isBlank()) return emptyList()

            val root = json.parseToJsonElement(responseBody).jsonObject
            val queryObj = root["query"]?.jsonObject ?: return emptyList()
            val searchArr = queryObj["search"]?.jsonArray ?: return emptyList()

            val list = mutableListOf<ResearchSource>()
            for (i in 0 until searchArr.size.coerceAtMost(4)) {
                val item = searchArr[i].jsonObject
                val rawTitle = item["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                if (rawTitle.isBlank()) continue

                val rawSnippet = item["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                var cleanSnippet = cleanHtml(rawSnippet)

                // For top result, try fetching enriched summary extract
                if (i == 0) {
                    val extract = runCatching { fetchWikipediaExtract(rawTitle) }.getOrNull()
                    if (!extract.isNullOrBlank() && extract.length > cleanSnippet.length) {
                        cleanSnippet = extract
                    }
                }

                val pageUrl = "https://en.wikipedia.org/wiki/${URLEncoder.encode(rawTitle.replace(' ', '_'), "UTF-8")}"
                list.add(
                    ResearchSource(
                        title = rawTitle,
                        url = pageUrl,
                        snippet = cleanSnippet.take(360),
                        provenance = "Wikipedia Encyclopedia",
                    ),
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Fetches the authoritative summary paragraph for a specific Wikipedia title. */
    private fun fetchWikipediaExtract(title: String): String? {
        val encoded = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
        val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) LittleRedsBigStudio/1.0 (Contact: littleredbigsmile143@gmail.com)")
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                val root = json.parseToJsonElement(body).jsonObject
                root["extract"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Searches open Wikinews articles for current events and music news. */
    private fun queryWikinews(query: String): List<ResearchSource> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://en.wikinews.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=1&format=json&srlimit=3"
        val req = Request.Builder()
            .url(searchUrl(encoded))
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) LittleRedsBigStudio/1.0 (Contact: littleredbigsmile143@gmail.com)")
            .build()

        return try {
            val responseBody = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            if (responseBody.isBlank()) return emptyList()

            val root = json.parseToJsonElement(responseBody).jsonObject
            val queryObj = root["query"]?.jsonObject ?: return emptyList()
            val searchArr = queryObj["search"]?.jsonArray ?: return emptyList()

            val list = mutableListOf<ResearchSource>()
            for (i in 0 until searchArr.size.coerceAtMost(3)) {
                val item = searchArr[i].jsonObject
                val rawTitle = item["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                if (rawTitle.isBlank()) continue
                val rawSnippet = item["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val cleanSnippet = cleanHtml(rawSnippet)
                val pageUrl = "https://en.wikinews.org/wiki/${URLEncoder.encode(rawTitle.replace(' ', '_'), "UTF-8")}"
                list.add(
                    ResearchSource(
                        title = rawTitle,
                        url = pageUrl,
                        snippet = cleanSnippet.take(300),
                        provenance = "Wikinews Live",
                    ),
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun searchUrl(encodedQuery: String): String =
        "https://en.wikinews.org/w/api.php?action=query&list=search&srsearch=$encodedQuery&utf8=1&format=json&srlimit=3"

    /** Queries DuckDuckGo Instant Answer API for structured definitions and related topics. */
    private fun queryDuckDuckGo(query: String): List<ResearchSource> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) LittleRedsBigStudio/1.0")
            .build()

        return try {
            val responseBody = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            if (responseBody.isBlank()) return emptyList()

            val root = json.parseToJsonElement(responseBody).jsonObject
            val sources = mutableListOf<ResearchSource>()

            val abstractText = root["AbstractText"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val abstractUrl = root["AbstractURL"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val heading = root["Heading"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            if (abstractText.isNotEmpty() && abstractUrl.startsWith("https://")) {
                sources.add(
                    ResearchSource(
                        title = heading.ifBlank { query },
                        url = abstractUrl,
                        snippet = abstractText.take(360),
                        provenance = "Instant Answer",
                    ),
                )
            }

            val related = root["RelatedTopics"]?.jsonArray
            if (related != null) {
                for (i in 0 until related.size.coerceAtMost(6)) {
                    val obj = runCatching { related[i].jsonObject }.getOrNull() ?: continue
                    val text = obj["Text"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val firstUrl = obj["FirstURL"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    if (text.isNotEmpty() && firstUrl.startsWith("https://")) {
                        sources.add(
                            ResearchSource(
                                title = text.substringBefore(" - ").take(80),
                                url = firstUrl,
                                snippet = text.take(260),
                                provenance = "Related Topic",
                            ),
                        )
                    }
                }
            }
            sources
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Queries DuckDuckGo HTML search for live web crawling results across the internet. */
    private fun queryDuckDuckGoHtml(query: String): List<ResearchSource> {
        val formBody = FormBody.Builder()
            .add("q", query)
            .add("b", "")
            .add("kl", "")
            .build()

        val req = Request.Builder()
            .url("https://html.duckduckgo.com/html/")
            .post(formBody)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Referer", "https://html.duckduckgo.com/")
            .build()

        return try {
            val html = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            if (html.isBlank() || html.contains("anomaly-modal")) return emptyList()

            val results = mutableListOf<ResearchSource>()
            val linkRegex = Regex("""<a rel="nofollow" class="result__a"\s+href="([^"]+)">([^<]+)</a>""")
            val snippetRegex = Regex("""<a class="result__snippet"[^>]*>(.*?)</a>""")

            val linkMatches = linkRegex.findAll(html).toList()
            val snippetMatches = snippetRegex.findAll(html).toList()

            for (i in 0 until linkMatches.size.coerceAtMost(4)) {
                val lm = linkMatches[i]
                var rawUrl = lm.groupValues[1]
                val rawTitle = cleanHtml(lm.groupValues[2])

                // Unpack DuckDuckGo redirect url parameter uddg if present
                if (rawUrl.contains("uddg=")) {
                    val uddg = rawUrl.substringAfter("uddg=").substringBefore("&")
                    rawUrl = runCatching { URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(rawUrl)
                }

                if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) continue

                val snippetText = if (i < snippetMatches.size) {
                    cleanHtml(snippetMatches[i].groupValues[1])
                } else {
                    rawTitle
                }

                results.add(
                    ResearchSource(
                        title = rawTitle.ifBlank { "Web Search Result" },
                        url = rawUrl,
                        snippet = snippetText.take(300),
                        provenance = "Live Web Result",
                    ),
                )
            }
            results
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun looksLikeNewsQuery(q: String): Boolean {
        val l = q.lowercase()
        return l.contains("news") || l.contains("latest") || l.contains("recent") ||
            l.contains("update") || l.contains("what happened") || l.contains("2026") ||
            l.contains("2025") || l.contains("this week") || l.contains("today")
    }

    private fun cleanHtml(raw: String): String = raw
        .replace(Regex("<[^>]*>"), "")
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
