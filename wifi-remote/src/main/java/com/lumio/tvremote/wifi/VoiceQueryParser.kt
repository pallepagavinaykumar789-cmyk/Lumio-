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

    /**
     * Converts unwanted URL-style word separators ("cat+videos", "news+channel", "cat%20videos")
     * back into clean human-readable spaces, removes repeated/leading/trailing whitespace,
     * and preserves legitimate punctuation and trailing/repeated plus symbols ("C++", "Disney+", "2+2").
     */
    fun formatDisplayQuery(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw
            .replace(Regex("(?i)%20"), " ")
            .replace(WORD_PLUS_SEPARATOR, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private val WORD_PLUS_SEPARATOR = Regex("(?<=[A-Za-z])\\+(?=[A-Za-z0-9])|(?<=[0-9])\\+(?=[A-Za-z])")

    fun parse(rawSpeech: String): ParsedQuery {
        val original = formatDisplayQuery(rawSpeech)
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
        val clean = formatDisplayQuery(query)
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return "https://www.youtube.com/results?search_query=$encoded"
    }
}
