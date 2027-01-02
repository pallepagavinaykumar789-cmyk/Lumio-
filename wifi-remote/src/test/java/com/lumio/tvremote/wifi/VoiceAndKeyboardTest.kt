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
        assertEquals("https://www.youtube.com/results?search_query=cat%20videos", r1.youtubeSearchUri)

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

    @Test
    fun formatDisplayQuery_cleansPlusAndPercentEncodingAndPreservesLegitimateSymbols() {
        assertEquals("cat videos", VoiceQueryParser.formatDisplayQuery("cat+videos"))
        assertEquals("news channel", VoiceQueryParser.formatDisplayQuery("news+channel"))
        assertEquals("weather in Hyderabad", VoiceQueryParser.formatDisplayQuery("  weather+in+Hyderabad   "))
        assertEquals("cat videos", VoiceQueryParser.formatDisplayQuery("cat%20%20videos"))
        assertEquals("top 10 Telugu songs", VoiceQueryParser.formatDisplayQuery("top+10+Telugu+songs"))
        assertEquals("What's the weather in Hyderabad?", VoiceQueryParser.formatDisplayQuery("What's+the+weather+in+Hyderabad?"))
        assertEquals("Disney+", VoiceQueryParser.formatDisplayQuery("Disney+"))
        assertEquals("C++", VoiceQueryParser.formatDisplayQuery("C++"))
        assertEquals("2+2", VoiceQueryParser.formatDisplayQuery("2+2"))
    }

    @Test
    fun voiceParserAndRouter_neverExposePlusSignsInDisplayText() {
        val cat = VoiceQueryParser.parse("cat+videos+on+YouTube")
        assertTrue(cat is VoiceQueryParser.ParsedQuery.YouTubeSearch)
        assertEquals("cat videos", (cat as VoiceQueryParser.ParsedQuery.YouTubeSearch).query)
        assertEquals("https://www.youtube.com/results?search_query=cat%20videos", cat.youtubeSearchUri)
        assertEquals(
            "https://www.youtube.com/results?search_query=news%20channel",
            VoiceAssistantRouter.buildYouTubeSearchUri("news+channel"),
        )
        assertEquals(
            "https://www.google.com/search?q=weather%20in%20Hyderabad",
            VoiceAssistantRouter.buildGoogleSearchUri("weather+in+Hyderabad"),
        )

        val news = VoiceQueryParser.parse("  news+channel  ")
        assertTrue(news is VoiceQueryParser.ParsedQuery.GeneralSearch)
        assertEquals("news channel", (news as VoiceQueryParser.ParsedQuery.GeneralSearch).query)

        val weather = VoiceAssistantRouter.route("weather+in+Hyderabad")
        assertTrue(weather is VoiceAssistantRouter.AssistantIntent.WeatherQuery)
        assertEquals("Hyderabad", (weather as VoiceAssistantRouter.AssistantIntent.WeatherQuery).city)
    }
}
