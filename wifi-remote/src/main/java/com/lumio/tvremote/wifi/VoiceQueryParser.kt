package com.lumio.tvremote.wifi

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Parses natural spoken phone queries into either a YouTube TV search link
 * or a general TV search query — never invents fake TV assistant actions.
 */
object VoiceQueryParser {

    sealed class ParsedQuery {
        data class YouTubeSearch(val query: String, val youtubeSearchUri: String) : ParsedQuery()
        data class GeneralSearch(val query: String) : ParsedQuery()
    }

    fun parse(rawSpeech: String): ParsedQuery {
        val original = rawSpeech.trim().replace(Regex("\\s+"), " ")
        val lower = original.lowercase()

        val isYouTube = lower.contains("youtube") || lower.contains("you tube")
        var cleaned = original
            .replace(Regex("(?i)\\b(on|in|from)\\s+you\\s?tube\\b"), "")
            .replace(Regex("(?i)\\byou\\s?tube\\b"), "")
            .replace(Regex("(?i)^(i\\s+want\\s+to\\s+watch|play|watch|search\\s+for|search|find|show\\s+me|show|open)\\s+"), "")
            .replace(Regex("[,.;!?]+$"), "")
            .trim()
            .replace(Regex("\\s+"), " ")

        if (cleaned.isEmpty()) cleaned = original

        return if (isYouTube) {
            ParsedQuery.YouTubeSearch(
                query = cleaned,
                youtubeSearchUri = buildYouTubeSearchUri(cleaned),
            )
        } else {
            ParsedQuery.GeneralSearch(query = cleaned)
        }
    }

    fun buildYouTubeSearchUri(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        return "https://www.youtube.com/results?search_query=$encoded"
    }
}
