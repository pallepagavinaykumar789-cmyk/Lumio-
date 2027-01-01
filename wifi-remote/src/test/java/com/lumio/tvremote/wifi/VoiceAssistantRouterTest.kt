package com.lumio.tvremote.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAssistantRouterTest {

    @Test
    fun weatherQueries_extractCityAndTomorrowFlag() {
        val todayLocal = VoiceAssistantRouter.route("What's the weather today?")
        assertTrue(todayLocal is VoiceAssistantRouter.AssistantIntent.WeatherQuery)
        assertNull((todayLocal as VoiceAssistantRouter.AssistantIntent.WeatherQuery).city)
        assertEquals(false, todayLocal.asksTomorrow)

        val rainTomorrow = VoiceAssistantRouter.route("Will it rain tomorrow?")
        assertTrue(rainTomorrow is VoiceAssistantRouter.AssistantIntent.WeatherQuery)
        assertNull((rainTomorrow as VoiceAssistantRouter.AssistantIntent.WeatherQuery).city)
        assertEquals(true, rainTomorrow.asksTomorrow)

        val hyderabad = VoiceAssistantRouter.route("What is the temperature in Hyderabad?")
        assertTrue(hyderabad is VoiceAssistantRouter.AssistantIntent.WeatherQuery)
        assertEquals("Hyderabad", (hyderabad as VoiceAssistantRouter.AssistantIntent.WeatherQuery).city)
        assertEquals(false, hyderabad.asksTomorrow)
    }

    @Test
    fun newsQueries_routeToNewsIntent() {
        val news = VoiceAssistantRouter.route("What are today's latest news headlines?")
        assertTrue(news is VoiceAssistantRouter.AssistantIntent.NewsQuery)
    }

    @Test
    fun movieInfoQueries_routeToMovieInfoNotYouTube() {
        val queries = listOf(
            "Show me the latest Telugu movies in theaters.",
            "What are the latest Telugu movie releases?",
            "Who is the hero of this movie?",
            "Search for the best family movies.",
        )
        queries.forEach { q ->
            val result = VoiceAssistantRouter.route(q)
            assertTrue("Expected MovieInfoQuery for '$q' but got $result", result is VoiceAssistantRouter.AssistantIntent.MovieInfoQuery)
        }
    }

    @Test
    fun youTubeAndConversationalVideoQueries_routeToYouTubeSearch() {
        val mixed = VoiceAssistantRouter.route("Open YouTube and play kite videos.")
        assertTrue(mixed is VoiceAssistantRouter.AssistantIntent.YouTubeSearch)
        assertEquals("kite videos", (mixed as VoiceAssistantRouter.AssistantIntent.YouTubeSearch).query)

        val mixedTrailer = VoiceAssistantRouter.route("Open YouTube and search for the latest Telugu movie trailers.")
        assertTrue(mixedTrailer is VoiceAssistantRouter.AssistantIntent.YouTubeSearch)
        assertEquals("the latest Telugu movie trailers", (mixedTrailer as VoiceAssistantRouter.AssistantIntent.YouTubeSearch).query)

        val equivalents = listOf(
            "Show me kite videos." to "kite videos",
            "Can you play some kite videos?" to "kite videos",
            "Find videos about flying kites." to "flying kites",
            "Search for dog videos on YouTube." to "dog videos",
            "Play Telugu comedy videos." to "Telugu comedy videos",
            "Show cricket highlights." to "cricket highlights",
            "Search for children's cartoons." to "children's cartoons",
        )
        equivalents.forEach { (spoken, expectedQuery) ->
            val res = VoiceAssistantRouter.route(spoken)
            assertTrue("Expected YouTubeSearch for '$spoken' but got $res", res is VoiceAssistantRouter.AssistantIntent.YouTubeSearch)
            assertEquals("Wrong query for '$spoken'", expectedQuery, (res as VoiceAssistantRouter.AssistantIntent.YouTubeSearch).query)
        }
    }

    @Test
    fun singleTvControlCommands_routeAccurately() {
        val cases = mapOf(
            "Open YouTube." to VoiceAssistantRouter.TvAssistantAction.OPEN_YOUTUBE,
            "Open Netflix." to VoiceAssistantRouter.TvAssistantAction.OPEN_NETFLIX,
            "Open Prime Video." to VoiceAssistantRouter.TvAssistantAction.OPEN_PRIME,
            "Open TLDR." to VoiceAssistantRouter.TvAssistantAction.OPEN_TLDR,
            "Open Live TV." to VoiceAssistantRouter.TvAssistantAction.OPEN_LIVE_TV,
            "Go to Home." to VoiceAssistantRouter.TvAssistantAction.GO_HOME,
            "Go back." to VoiceAssistantRouter.TvAssistantAction.GO_BACK,
            "Increase volume." to VoiceAssistantRouter.TvAssistantAction.VOLUME_UP,
            "Mute the TV." to VoiceAssistantRouter.TvAssistantAction.MUTE,
            "Pause the video." to VoiceAssistantRouter.TvAssistantAction.PAUSE,
            "Resume playing." to VoiceAssistantRouter.TvAssistantAction.RESUME,
        )
        cases.forEach { (spoken, expectedAction) ->
            val res = VoiceAssistantRouter.route(spoken)
            assertTrue("Expected TvControl for '$spoken' but got $res", res is VoiceAssistantRouter.AssistantIntent.TvControl)
            assertEquals(expectedAction, (res as VoiceAssistantRouter.AssistantIntent.TvControl).action)
        }
    }

    @Test
    fun unsupportedCommands_reportUnsupportedInsteadOfWikipediaLookup() {
        val unsupported = listOf(
            "Set an alarm for 7 am.",
            "Turn off the lights.",
            "Set volume to 40.",
            "Switch to HDMI 2.",
            "Open Spotify.",
            "Call Mom.",
        )
        unsupported.forEach { q ->
            val res = VoiceAssistantRouter.route(q)
            assertTrue("Expected Unsupported for '$q' but got $res", res is VoiceAssistantRouter.AssistantIntent.Unsupported)
        }
    }

    @Test
    fun requestedExamplePhrases_routeCorrectly() {
        assertTrue(
            VoiceAssistantRouter.route("Find the latest Telugu movies in theatres.")
                is VoiceAssistantRouter.AssistantIntent.MovieInfoQuery,
        )
        val kite = VoiceAssistantRouter.route("Play kite videos.")
        assertTrue(kite is VoiceAssistantRouter.AssistantIntent.YouTubeSearch)
        assertEquals("kite videos", (kite as VoiceAssistantRouter.AssistantIntent.YouTubeSearch).query)
        val weather = VoiceAssistantRouter.route("What's the weather in Hyderabad?")
        assertTrue(weather is VoiceAssistantRouter.AssistantIntent.WeatherQuery)
        assertEquals("Hyderabad", (weather as VoiceAssistantRouter.AssistantIntent.WeatherQuery).city)
    }
}
