package com.simad.global_search

import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchRanker
import com.simad.global_search.core.search.SearchVocabulary
import org.junit.Assert.*
import org.junit.Test

class SearchNormalizerTest {
    private val telegram = SearchDocument.create(
        "telegram",
        listOf("Telegram"),
        listOf(
            "телега",
            "тг",
        ),
    )
    private val settings = SearchDocument.create(
        "settings",
        listOf("Настройки"),
        listOf("Settings"),
    )
    private val youtube = SearchDocument.create(
        "youtube",
        listOf("YouTube"),
        SearchVocabulary.aliases(listOf("YouTube")),
    )

    @Test
    fun requiredMultilingualQueriesMatch() {
        listOf(
            "telegram",
            "Telegram",
            "телеграм",
            "телега",
            "telegarm",
            "тг",
            "теле",
            "телеgram",
        ).forEach {
            assertTrue(
                it,
                SearchRanker.score(
                    telegram,
                    SearchNormalizer.normalize(it),
                ) > 0,
            )
        }
        listOf(
            "настройки",
            "settings",
            "nastroyki",
            "Настройик",
        ).forEach {
            assertTrue(
                it,
                SearchRanker.score(
                    settings,
                    SearchNormalizer.normalize(it),
                ) > 0,
            )
        }
        listOf(
            "youtube",
            "ютуб",
            "yotube",
        ).forEach {
            assertTrue(
                it,
                SearchRanker.score(
                    youtube,
                    SearchNormalizer.normalize(it),
                ) > 0,
            )
        }
    }

    @Test
    fun unicodeCaseAndPunctuationAreNormalized() {
        assertEquals(
            "telegram",
            SearchNormalizer.normalize("ＴＥＬＥＧＲＡＭ").normalized,
        )
        assertEquals(
            "cafe",
            SearchNormalizer.normalize("CAFÉ").normalized,
        )
        assertEquals(
            "елка",
            SearchNormalizer.normalize("ЁЛКА").normalized,
        )
        assertEquals(
            "wi fi",
            SearchNormalizer.normalize("Wi–Fi").normalized,
        )
        assertEquals(
            SearchNormalizer.normalize("é").normalized,
            SearchNormalizer.normalize("e\u0301").normalized,
        )
        assertEquals(
            listOf(
                "home",
                "assistant",
            ),
            SearchNormalizer.normalize("Home.Assistant").tokens,
        )
        assertEquals(
            "настройки",
            SearchNormalizer.normalize("Настройки").normalized,
        )
        assertTrue(
            SearchRanker.score(
                settings,
                SearchNormalizer.normalize("nastroyki"),
                MatchOptions(fuzzy = FuzzyMode.OFF),
            ) >
                0,
        )
    }

    @Test
    fun shortQueriesDoNotUseFuzzy() {
        val options = MatchOptions(transliteration = false)
        assertEquals(
            0,
            SearchRanker.score(
                telegram,
                SearchNormalizer.normalize("tx"),
                options,
            ),
        )
        assertEquals(
            0,
            SearchRanker.score(
                telegram,
                SearchNormalizer.normalize(""),
            ),
        )
        assertEquals(
            0,
            SearchRanker.score(
                telegram,
                SearchNormalizer.normalize("telegarm"),
                MatchOptions(fuzzy = FuzzyMode.OFF),
            ),
        )
    }

    @Test
    fun rankingPreservesMatchStrength() {
        val query = SearchNormalizer.normalize("tele")
        val scores = listOf(
            SearchDocument.create(
                "exact",
                listOf("Tele"),
            ),
            SearchDocument.create(
                "alias",
                listOf("Other"),
                listOf("tele"),
            ),
            telegram,
            SearchDocument.create(
                "word",
                listOf("My Telegram"),
            ),
            SearchDocument.create(
                "transliterated",
                listOf("Телеграм"),
            ),
            SearchDocument.create(
                "substring",
                listOf("Xtelegram"),
            ),
        ).map {
            SearchRanker.score(
                it,
                query,
            )
        }
        assertEquals(
            scores.sortedDescending(),
            scores,
        )
        assertEquals(
            1,
            SearchRanker.damerauDistance(
                "telegarm",
                "telegram",
            ),
        )
    }

    @Test
    fun transliterationCanBeDisabled() {
        assertEquals(
            0,
            SearchRanker.score(
                telegram,
                SearchNormalizer.normalize("телеграм"),
                MatchOptions(
                    false,
                    FuzzyMode.OFF,
                ),
            ),
        )
        assertTrue(
            SearchRanker.score(
                SearchDocument.create(
                    "yandex",
                    listOf("Yandex"),
                ),
                SearchNormalizer.normalize("яндекс"),
            ) > 0,
        )
        assertTrue(
            SearchRanker.score(
                SearchDocument.create(
                    "vk",
                    listOf("VKontakte"),
                ),
                SearchNormalizer.normalize("вконтакте"),
            ) > 0,
        )
    }

    @Test
    fun cyrillicAppQueriesCanMatchEnglishEaPronouncedAsI() {
        val options = MatchOptions(fuzzy = FuzzyMode.OFF)
        val examples = listOf(
            "Steam" to "стим",
            "Steam Link" to "СТИМ линк",
            "Microsoft Teams" to "тимс",
            "PDF Reader" to "пдф ридер",
        )
        examples.forEach { (label, query) ->
            val document = SearchDocument.create(
                id = label,
                labels = listOf(label),
                includeEnglishPronunciation = true,
            )
            assertTrue(
                "$label should match $query",
                SearchRanker.score(
                    document = document,
                    query = SearchNormalizer.normalize(query),
                    options = options,
                ) >
                    0,
            )
        }
    }

    @Test
    fun cyrillicAppQueriesCanMatchEnglishSoundPatterns() {
        val options = MatchOptions(fuzzy = FuzzyMode.OFF)
        val examples = listOf(
            "MicroG RE" to "микро",
            "Morphe MicroG" to "микро",
            "Microsoft Outlook" to "майкро",
            "SUNLIGHT" to "Санлайт",
            "SUNLIGHT" to "санл",
            "Night Flight" to "найт флайт",
            "Smart Camera" to "камера",
            "Cup Team" to "кап тим",
            "Pickup" to "пикап",
            "Sunlight Camera" to "санлайт камера",
        )
        examples.forEach { (label, query) ->
            val document = SearchDocument.create(
                id = label,
                labels = listOf(label),
                includeEnglishPronunciation = true,
            )
            assertTrue(
                "$label should match $query",
                SearchRanker.score(document, SearchNormalizer.normalize(query), options) > 0,
            )
        }
    }

    @Test
    fun cyrillicAppQueriesCanMatchCommonSpellingsAndVersionNumbers() {
        val options = MatchOptions(fuzzy = FuzzyMode.OFF)
        val examples = listOf(
            "Zoom" to "зум",
            "Google" to "гугл",
            "Google Meet" to "гугл мит",
            "Outlook" to "аутлук",
            "Paint" to "пейнт",
            "Drive" to "драйв",
            "Translate" to "транслейт",
            "Adobe Photoshop" to "фотошоп",
            "WhatsApp" to "ватсап",
            "WhatsApp" to "вотсап",
            "Water" to "вотер",
            "Spotify" to "спотифай",
            "MicroG2" to "микро",
            "Drive2" to "драйв2",
        )
        val missing = examples.filter { (label, query) ->
            val document = SearchDocument.create(
                id = label,
                labels = listOf(label),
                includeEnglishPronunciation = true,
            )
            SearchRanker.score(document, SearchNormalizer.normalize(query), options) == 0
        }
        assertEquals(emptyList<Pair<String, String>>(), missing)
    }

    @Test
    fun pronunciationStillRequiresEveryQueryWord() {
        val document = SearchDocument.create(
            id = "camera",
            labels = listOf("Sunlight Camera", "Night Flight"),
            includeEnglishPronunciation = true,
        )
        val options = MatchOptions(fuzzy = FuzzyMode.OFF)
        listOf("санлайт флайт", "санлайт неизвестно", "сан").forEach { query ->
            assertEquals(query, 0, SearchRanker.score(document, SearchNormalizer.normalize(query), options))
        }
    }

    @Test
    fun cyrillicTyposCanMatchEnglishPronunciations() {
        val examples = listOf(
            "WhatsApp" to "вотсп",
            "WhatsApp" to "вотцап",
            "WhatsApp" to "васап",
            "SUNLIGHT" to "саанлайт",
            "SUNLIGHT" to "санлйат",
            "MicroG RE" to "микор",
            "MicroG2" to "микра",
            "Zoom" to "зумм",
            "Google Meet" to "гулг мит",
            "Night Flight" to "наит флаит",
        )
        val missing = examples.filter { (label, query) ->
            val document = SearchDocument.create(
                id = label,
                labels = listOf(label),
                includeEnglishPronunciation = true,
            )
            SearchRanker.score(document, SearchNormalizer.normalize(query)) == 0
        }
        assertEquals(emptyList<Pair<String, String>>(), missing)
    }

    @Test
    fun pronunciationTyposRespectSearchOptionsAndExactMatchRanking() {
        val whatsapp = SearchDocument.create(
            id = "whatsapp",
            labels = listOf("WhatsApp"),
            includeEnglishPronunciation = true,
        )
        val direct = SearchDocument.create(id = "direct", labels = listOf("Вотсп"))
        val query = SearchNormalizer.normalize("вотсп")
        val score = SearchRanker.score(whatsapp, query)
        assertTrue(score > 0)
        assertTrue(SearchRanker.score(whatsapp, SearchNormalizer.normalize("ватсап")) > score)
        assertTrue(SearchRanker.score(direct, query) > score)
        assertEquals(0, SearchRanker.score(whatsapp, query, MatchOptions(fuzzy = FuzzyMode.OFF)))
        assertEquals(0, SearchRanker.score(whatsapp, query, MatchOptions(transliteration = false)))
        assertTrue(SearchRanker.score(whatsapp, query, MatchOptions(fuzzy = FuzzyMode.CONSERVATIVE)) > 0)
    }

    @Test
    fun pronunciationTyposAreLimitedAcrossWordsAndShortPrefixes() {
        val document = SearchDocument.create(
            id = "sunlight",
            labels = listOf("Sunlight Camera", "Night Flight"),
            includeEnglishPronunciation = true,
        )
        listOf("санлойт камиро", "санлойт флаит", "слн", "салн").forEach { query ->
            assertEquals(query, 0, SearchRanker.score(document, SearchNormalizer.normalize(query)))
        }
        assertEquals(
            0,
            SearchRanker.score(
                document,
                SearchNormalizer.normalize("наит флаит"),
                MatchOptions(fuzzy = FuzzyMode.CONSERVATIVE),
            ),
        )
    }

    @Test
    fun pronunciationRespectsTransliterationAndRanksBelowDirectMatches() {
        val options = MatchOptions(fuzzy = FuzzyMode.OFF)
        val steam = SearchDocument.create(
            id = "steam",
            labels = listOf("Steam"),
            includeEnglishPronunciation = true,
        )
        val direct = SearchDocument.create(
            id = "stim",
            labels = listOf("Stim"),
            includeEnglishPronunciation = true,
        )
        val query = SearchNormalizer.normalize("стим")

        assertTrue(
            SearchRanker.score(document = steam, query = query, options = options) <
                SearchRanker.score(document = direct, query = query, options = options),
        )
        assertEquals(
            0,
            SearchRanker.score(
                document = steam,
                query = query,
                options = options.copy(transliteration = false),
            ),
        )
        assertEquals(
            0,
            SearchRanker.score(
                document = steam,
                query = SearchNormalizer.normalize("stim"),
                options = options,
            ),
        )
        assertEquals(
            0,
            SearchRanker.score(
                document = steam,
                query = SearchNormalizer.normalize("сти"),
                options = options,
            ),
        )
        assertEquals(
            0,
            SearchRanker.score(
                document = SearchDocument.create(id = "file", labels = listOf("Steam")),
                query = query,
                options = options,
            ),
        )
    }

    @Test
    fun fuzzyWholeAppNameOutranksLongerNamesAndPackageTokens() {
        val query = SearchNormalizer.normalize("yotube")
        val music = SearchDocument.create(
            "music",
            listOf(
                "YT Music",
                "YouTube Music",
            ),
            packageName = "com.google.android.apps.youtube.music",
        )
        assertTrue(
            SearchRanker.score(
                youtube,
                query,
            ) > SearchRanker.score(
                music,
                query,
            ) + 99,
        )
    }
}
