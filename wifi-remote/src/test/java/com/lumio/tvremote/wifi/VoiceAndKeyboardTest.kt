package com.lumio.tvremote.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAndKeyboardTest {

    @Test
    fun voiceParser_detectsYouTubeSearchExamples() {
        val r1 = VoiceQueryParser.parse("I want to watch cat videos on YouTube.")
        assertTrue(r1 is VoiceQueryParser.ParsedQuery.YouTubeSearch)
        assertEquals("cat videos", (r1 as VoiceQueryParser.ParsedQuery.YouTubeSearch).query)
        assertEquals("https://www.youtube.com/results?search_query=cat+videos", r1.youtubeSearchUri)

        val r2 = VoiceQueryParser.parse("Play cat videos on YouTube")
        assertTrue(r2 is VoiceQueryParser.ParsedQuery.YouTubeSearch)
        assertEquals("cat videos", (r2 as VoiceQueryParser.ParsedQuery.YouTubeSearch).query)
    }

    @Test
    fun voiceParser_handlesGeneralSearchExamples() {
        val r1 = VoiceQueryParser.parse("Search for dog videos.")
        assertTrue(r1 is VoiceQueryParser.ParsedQuery.GeneralSearch)
        assertEquals("dog videos", (r1 as VoiceQueryParser.ParsedQuery.GeneralSearch).query)

        val r2 = VoiceQueryParser.parse("Show comedy movies")
        assertTrue(r2 is VoiceQueryParser.ParsedQuery.GeneralSearch)
        assertEquals("comedy movies", (r2 as VoiceQueryParser.ParsedQuery.GeneralSearch).query)

        val r3 = VoiceQueryParser.parse("Search for Telugu movies")
        assertTrue(r3 is VoiceQueryParser.ParsedQuery.GeneralSearch)
        assertEquals("Telugu movies", (r3 as VoiceQueryParser.ParsedQuery.GeneralSearch).query)
    }

    @Test
    fun keyCodeMapper_mapsAsciiOrderAndReportsUnsupportedUnicode() {
        val ascii = KeyCodeMapper.plan("cat 2")
        assertEquals(listOf(31, 29, 48, 62, 9), ascii.keyCodes)
        assertTrue(ascii.unsupportedChars.isEmpty())

        val unicode = KeyCodeMapper.plan("hi తెలుగు")
        assertEquals(listOf(36, 37, 62), unicode.keyCodes)
        assertTrue(unicode.unsupportedChars.isNotEmpty())
    }
}
