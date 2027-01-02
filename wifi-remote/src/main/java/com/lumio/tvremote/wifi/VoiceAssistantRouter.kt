package com.lumio.tvremote.wifi

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin natural-language intent router for the Lumio TV Remote AI Voice Assistant.
 * Understands conversational English phrases and routes them to:
 * - Single TV control actions (apps, navigation, volume, playback)
 * - YouTube TV search / video requests (including mixed commands)
 * - General live information queries (weather, news, Telugu movies, knowledge)
 *
 * Works identically whether the TV is online or offline; the ViewModel enforces
 * TV connection requirements honestly for TV-specific intents.
 */
object VoiceAssistantRouter {

    enum class TvAssistantAction(val label: String) {
        OPEN_NETFLIX("Netflix"),
        OPEN_YOUTUBE("YouTube"),
        OPEN_PRIME("Prime Video"),
        OPEN_TLDR("TLDR"),
        OPEN_LIVE_TV("Live TV"),
        GO_HOME("Home"),
        GO_BACK("Back"),
        VOLUME_UP("Volume Up"),
        VOLUME_DOWN("Volume Down"),
        MUTE("Mute"),
        PAUSE("Pause"),
        RESUME("Resume"),
    }

    sealed class AssistantIntent {
        data class TvControl(val action: TvAssistantAction) : AssistantIntent()
        data class YouTubeSearch(val query: String, val youtubeSearchUri: String) : AssistantIntent()
        data class WeatherQuery(val city: String?, val asksTomorrow: Boolean) : AssistantIntent()
        data class NewsQuery(val topic: String?) : AssistantIntent()
        data class MovieInfoQuery(val query: String) : AssistantIntent()
        data class GeneralKnowledge(val query: String) : AssistantIntent()
        data class Unsupported(val query: String, val reason: String) : AssistantIntent()
    }

    fun route(rawSpeech: String): AssistantIntent {
        val original = VoiceQueryParser.formatDisplayQuery(rawSpeech)
        if (original.isEmpty()) return AssistantIntent.GeneralKnowledge("")

        val lower = original.lowercase()
            .replace(Regex("[,.;!?]+$"), "")
            .replace("’", "'")
            .trim()

        // 1. Weather queries (work even when TV is offline)
        if (isWeatherQuery(lower)) {
            return AssistantIntent.WeatherQuery(
                city = extractCity(original),
                asksTomorrow = lower.contains("tomorrow") || lower.contains("next day"),
            )
        }

        // 2. News headlines queries (work even when TV is offline)
        if (isNewsQuery(lower)) {
            val topic = original
                .replace(Regex("(?i)^(what('s|\\s+are|\\s+is)\\s+)?(today's\\s+|todays\\s+)?(the\\s+)?(latest\\s+|top\\s+|breaking\\s+)?(news\\s+headlines?|headlines?|news)(\\s+(about|on|for|in))?\\s*"), "")
                .replace(Regex("[,.;!?]+$"), "")
                .trim()
                .takeIf { it.length >= 2 }
            return AssistantIntent.NewsQuery(topic = topic)
        }

        // 3. Mixed YouTube commands like "Open YouTube and play kite videos" or "Open YouTube and search for..."
        val mixedYouTube = Regex("(?i)^(?:please\\s+|can\\s+you\\s+|could\\s+you\\s+)?(?:open|launch|start|go\\s+to)\\s+you\\s?tube\\s+(?:and|to|then)\\s+(?:play|search\\s+for|search|find|show\\s+me|show|watch|put\\s+on)\\s+(.+)$")
            .find(original)
        if (mixedYouTube != null) {
            val query = cleanVideoQuery(mixedYouTube.groupValues[1])
            if (query.isNotEmpty()) {
                return AssistantIntent.YouTubeSearch(
                    query = query,
                    youtubeSearchUri = buildYouTubeSearchUri(query),
                )
            }
        }

        // 4. Movie info / latest releases / theaters / cast questions (general web info, NOT YouTube!)
        if (isMovieInfoQuery(lower)) {
            return AssistantIntent.MovieInfoQuery(
                query = original.replace(Regex("[,.;!?]+$"), "").trim(),
            )
        }

        // 5. Explicit single TV control commands
        matchTvControl(lower)?.let { return AssistantIntent.TvControl(it) }

        // 6. Clearly unsupported device/TV commands (report honestly instead of Wikipedia lookup)
        matchUnsupportedCommand(lower)?.let { reason ->
            return AssistantIntent.Unsupported(
                query = original.replace(Regex("[,.;!?]+$"), "").trim(),
                reason = reason,
            )
        }

        // 7. YouTube & natural video playback/search requests
        if (isYouTubeOrVideoQuery(lower)) {
            val query = cleanVideoQuery(original)
            if (query.isNotEmpty()) {
                return AssistantIntent.YouTubeSearch(
                    query = query,
                    youtubeSearchUri = buildYouTubeSearchUri(query),
                )
            }
            return AssistantIntent.TvControl(TvAssistantAction.OPEN_YOUTUBE)
        }

        // 8. Everything else → General knowledge / Google-style lookup
        return AssistantIntent.GeneralKnowledge(original.replace(Regex("[,.;!?]+$"), "").trim())
    }

    private fun isWeatherQuery(lower: String): Boolean {
        return lower.contains("weather") ||
            lower.contains("temperature") ||
            lower.contains("forecast") ||
            lower.contains("humidity") ||
            lower.contains("will it rain") ||
            lower.contains("is it going to rain") ||
            lower.contains("rain today") ||
            lower.contains("rain tomorrow") ||
            lower.contains("how hot") ||
            lower.contains("how cold")
    }

    private fun extractCity(original: String): String? {
        val match = Regex("(?i)\\b(?:in|at|for)\\s+([A-Za-z][A-Za-z\\s]{1,30}?)(?:\\s+(?:today|tomorrow|now|tonight|this\\s+week))?[,.;!?]*$")
            .find(original.trim())
        val candidate = match?.groupValues?.getOrNull(1)?.trim()
        if (candidate.isNullOrBlank()) return null
        val stopWords = setOf("today", "tomorrow", "now", "tonight", "theaters", "theatres", "youtube")
        return candidate.takeUnless { it.lowercase() in stopWords }
    }

    private fun isNewsQuery(lower: String): Boolean {
        return lower.contains("news headline") ||
            lower.contains("headlines") ||
            lower.contains("latest news") ||
            lower.contains("today's news") ||
            lower.contains("todays news") ||
            lower.contains("breaking news") ||
            lower.contains("top news") ||
            lower.endsWith(" news")
    }

    private fun isMovieInfoQuery(lower: String): Boolean {
        if (lower.contains("youtube") || lower.contains("you tube") || lower.contains("trailer")) {
            return false
        }
        return lower.contains("in theaters") ||
            lower.contains("in theatres") ||
            lower.contains("movie release") ||
            lower.contains("new telugu movie") ||
            lower.contains("latest telugu movie") ||
            lower.contains("latest movie") ||
            lower.contains("who is the hero") ||
            lower.contains("who is the heroine") ||
            lower.contains("who directed") ||
            lower.contains("cast of ") ||
            lower.contains("release date") ||
            lower.contains("best family movie") ||
            lower.contains("best movies") ||
            lower.contains("movies to watch")
    }

    private fun matchTvControl(lower: String): TvAssistantAction? {
        val normalized = lower
            .replace(Regex("^(please|can you|could you|hey lumio|lumio)\\s+"), "")
            .trim()

        return when {
            normalized == "open netflix" || normalized == "launch netflix" || normalized == "start netflix" || normalized == "netflix" ->
                TvAssistantAction.OPEN_NETFLIX
            normalized == "open youtube" || normalized == "launch youtube" || normalized == "start youtube" || normalized == "open you tube" || normalized == "youtube" ->
                TvAssistantAction.OPEN_YOUTUBE
            normalized == "open prime" || normalized == "open prime video" || normalized == "open amazon prime" || normalized == "launch prime video" || normalized == "launch prime" || normalized == "prime video" ->
                TvAssistantAction.OPEN_PRIME
            normalized == "open tldr" || normalized == "launch tldr" || normalized == "start tldr" || normalized == "tldr" ->
                TvAssistantAction.OPEN_TLDR
            normalized == "open live tv" || normalized == "live tv" || normalized == "watch live tv" || normalized == "switch to live tv" ->
                TvAssistantAction.OPEN_LIVE_TV
            normalized == "go to home" || normalized == "go home" || normalized == "home" || normalized == "home screen" || normalized == "take me home" ->
                TvAssistantAction.GO_HOME
            normalized == "go back" || normalized == "back" || normalized == "previous screen" ->
                TvAssistantAction.GO_BACK
            normalized.contains("increase volume") || normalized.contains("volume up") || normalized.contains("turn up the volume") || normalized.contains("turn up volume") || normalized.contains("raise volume") || normalized == "louder" ->
                TvAssistantAction.VOLUME_UP
            normalized.contains("decrease volume") || normalized.contains("volume down") || normalized.contains("turn down the volume") || normalized.contains("turn down volume") || normalized.contains("lower volume") || normalized == "quieter" ->
                TvAssistantAction.VOLUME_DOWN
            normalized == "mute" || normalized == "mute the tv" || normalized == "mute tv" || normalized == "unmute" || normalized == "unmute tv" || normalized == "silence tv" || normalized == "silence the tv" ->
                TvAssistantAction.MUTE
            normalized == "pause" || normalized == "pause the video" || normalized == "pause video" || normalized == "pause playback" || normalized == "pause tv" ->
                TvAssistantAction.PAUSE
            normalized == "resume" || normalized == "resume playing" || normalized == "resume the video" || normalized == "resume video" || normalized == "continue playing" || normalized == "unpause" ->
                TvAssistantAction.RESUME
            else -> null
        }
    }

    private fun matchUnsupportedCommand(lower: String): String? {
        val normalized = lower
            .replace(Regex("^(please|can you|could you|hey lumio|lumio)\\s+"), "")
            .trim()
        return when {
            Regex("\\bset\\s+(?:an\\s+|a\\s+)?(?:alarm|timer|reminder)\\b").containsMatchIn(normalized) ->
                "Setting alarms, timers, or reminders is not supported by the Lumio TV Remote protocol."
            Regex("\\b(?:turn|switch)\\s+(?:on|off)\\s+(?:the\\s+)?(?:lights?|ac|air conditioner|fan|heater|plug|tv lights?)\\b").containsMatchIn(normalized) ->
                "Smart-home controls (lights, AC, fan) are not supported over Android TV Remote V2."
            Regex("\\b(?:call|dial|text|send\\s+(?:a\\s+)?(?:message|sms|whatsapp|email))\\b").containsMatchIn(normalized) ->
                "Phone calls and messaging are not supported by this TV remote assistant."
            Regex("\\b(?:set|change)\\s+(?:the\\s+)?volume\\s+(?:to|at)\\s+\\d+").containsMatchIn(normalized) ->
                "Exact volume numbers aren't supported over Remote V2. Say \"Increase volume\" or \"Decrease volume\", or use the volume rocker."
            Regex("\\b(?:switch|change)\\s+(?:input\\s+)?to\\s+hdmi\\s*\\d+").containsMatchIn(normalized) ->
                "Direct HDMI port switching isn't supported over Remote V2. Press the Input button to pick a source on the TV."
            Regex("\\b(?:set|change|increase|decrease)\\s+(?:the\\s+)?(?:tv\\s+)?brightness\\b").containsMatchIn(normalized) ->
                "TV picture brightness cannot be changed directly over Android TV Remote V2. Open Settings on the remote instead."
            Regex("^(?:open|launch|start)\\s+(?:spotify|disney\\+?|disney plus|hotstar|jiocinema|hbo\\s?max|apple tv|sonyliv|zee5|whatsapp|chrome|instagram|facebook)$").containsMatchIn(normalized) ->
                "That app shortcut isn't configured in this remote yet. Supported voice app launches: YouTube, Netflix, Prime Video, TLDR, and Live TV."
            else -> null
        }
    }

    private fun isYouTubeOrVideoQuery(lower: String): Boolean {
        if (lower.contains("youtube") || lower.contains("you tube")) return true
        return Regex("\\b(videos?|trailers?|highlights?|cartoons?|songs?|music videos?|shorts?|clips?)\\b")
            .containsMatchIn(lower)
    }

    fun cleanVideoQuery(raw: String): String {
        return VoiceQueryParser.formatDisplayQuery(raw)
            .replace(Regex("(?i)\\b(on|in|from)\\s+you\\s?tube\\b"), "")
            .replace(Regex("(?i)\\byou\\s?tube\\b"), "")
            .replace(Regex("(?i)^(please\\s+)?(can\\s+you\\s+|could\\s+you\\s+)?(i\\s+want\\s+to\\s+watch|open\\s+and\\s+play|play\\s+some|play|watch|search\\s+for|search|find\\s+some|find|show\\s+me\\s+some|show\\s+me|show|put\\s+on|look\\s+up)\\s+"), "")
            .replace(Regex("(?i)^videos?\\s+(about|of|for)\\s+"), "")
            .replace(Regex("[,.;!?]+$"), "")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    fun buildYouTubeSearchUri(query: String): String {
        val clean = VoiceQueryParser.formatDisplayQuery(query)
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return "https://www.youtube.com/results?search_query=$encoded"
    }

    fun buildGoogleSearchUri(query: String): String {
        val clean = VoiceQueryParser.formatDisplayQuery(query)
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return "https://www.google.com/search?q=$encoded"
    }
}
