package com.snv.ottplayer.data.filter

import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.MediaKind
import com.snv.ottplayer.player.network.NetworkClients
import com.snv.ottplayer.player.network.StreamHeaderParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Strict Indian-only geo-filter, smart Language + Genre categorizer, and fast concurrent
 * dead-link filter for M3U, Xtream, and Stalker playlists.
 */
object IndianChannelProcessor {

    val CANONICAL_LANGUAGES = listOf(
        "Odia",
        "Hindi",
        "English",
        "Telugu",
        "Tamil",
        "Kannada",
        "Malayalam",
        "Bengali",
        "Marathi",
        "Gujarati",
        "Punjabi",
        "Bhojpuri",
        "Assamese",
        "Urdu",
    )

    val CANONICAL_GENRES = listOf(
        "Entertainment",
        "Sports",
        "News",
        "Kids",
        "Movies",
        "Infotainment",
        "Devotional",
        "Music",
    )

    private val FOREIGN_COUNTRY_CODES = setOf(
        "uk", "gb", "us", "usa", "pk", "pak", "bd", "bgd", "np", "npl", "lk", "lka",
        "ae", "uae", "sa", "ksa", "qa", "kw", "om", "bh", "eg", "iq", "ir", "af",
        "ca", "can", "au", "aus", "nz", "fr", "de", "es", "it", "pt", "ru", "tr",
        "nl", "be", "se", "no", "dk", "fi", "pl", "ua", "gr", "ro", "ch", "at",
        "cn", "jp", "kr", "tw", "hk", "th", "vn", "id", "my", "ph", "sg",
        "br", "mx", "ar", "cl", "co", "pe", "ve", "za", "ng", "ke", "gh", "il",
    )

    private val FOREIGN_GROUP_OR_NAME_TOKENS = listOf(
        "pakistan", "pakistani", "uk ", " uk", "[uk]", "(uk)", "uk:", "u.k.", "united kingdom",
        "british", "usa", "us ", " us", "[us]", "(us)", "us:", "u.s.", "united states",
        "american", "bangladesh", "bangladeshi", "arabic", "arab ", "al jazeera", "middle east",
        "canada", "australia", "france", "germany", "spain", "espana", "latino", "portugal",
        "turkey", "turkish", "russia", "russian", "china", "chinese", "japan", "japanese",
        "korea", "korean", "nepal", "nepali", "sri lanka", "sinhala", "africa", "europe",
        "dubai", "abu dhabi", "qatar", "saudi", "afghan", "iran", "egypt",
        // Foreign broadcasters
        "ary news", "ary digital", "ary qtv", "ary musik", "ary zindagi",
        "geo news", "geo tv", "geo super", "geo kahani", "geo entertainment",
        "hum tv", "hum news", "hum masala", "hum sitaray",
        "ptv home", "ptv news", "ptv sports", "ptv world", "ptv national",
        "samaa tv", "samaa news", "dunya news", "bol news", "bol entertainment",
        "express news", "express entertainment", "dawn news", "92 news", "neo news",
        "abb takk", "aaj news", "khyber", "waseb", "such tv", "roze news", "gnn",
        "bbc one", "bbc two", "bbc four", "bbc news", "bbc earth", "bbc world",
        "itv1", "itv2", "itv3", "itv4", "itv ", "channel 4", "channel 5",
        "sky sports", "sky news", "sky cinema", "sky atlantic", "bt sport", "tnt sports",
        "fox news", "fox business", "msnbc", "nbc ", "cbs ", "abc news", "c-span",
        "newsmax", "cnn international", "cnn us", "espn ", "espn+",
        "somoy tv", "jamuna tv", "ekattor", "atn bangla", "atn news", "channel i",
        "ntv bangla", "independent tv", "dbc news", "maasranga", "banglavision",
        "boishakhi", "mohona", "desh tv", "mytv bangla", "btv world", "gazi tv", "gtv",
        "trt world", "trt ", "france 24", "dw news", "dw english", "cgtn", "nhk world",
        "arirang", "kbs world", "rt news", "rt documentary",
    )

    private val FOREIGN_ID_SUFFIX_REGEX = Regex(
        """(?i)(?:^|[.@_|-])(uk|gb|us|usa|pk|bd|np|lk|ae|sa|qa|ca|au|nz|fr|de|es|it|pt|ru|tr|cn|jp|kr|th|id|my|vn|ph|sg|br|mx|ar|za|ng|ir|iq|af)(?:$|[@_|-])""",
    )

    private val FOREIGN_BRACKET_PREFIX_REGEX = Regex(
        """(?i)^(?:\[|\()?(UK|US|USA|PK|PAK|BD|BGD|AR|AE|UAE|CA|AU|FR|DE|ES|IT|PT|RU|TR|CN|JP|KR|NP|LK)(?:\]|\)|:|\s*\|\s*|\s+-\s+)""",
    )

    private val INDIA_ID_REGEX = Regex("""(?i)(?:^|[.@_|-])(in|ind)(?:$|[@_|-])""")

    private val DEAD_NAME_MARKERS = listOf(
        "[offline]", "(offline)", "[dead]", "(dead)", "[not 24/7]", "[broken]", "[geo-blocked]",
    )

    private val INDIAN_LANGUAGE_RULES: List<Pair<String, List<String>>> = listOf(
        "Odia" to listOf(
            "odia", "oriya", "odisha", "orissa", "otv", "odisha tv", "kanak news", "prameya",
            "prameya news7", "kalinga tv", "tarang", "alankar", "manjari", "argus news", "nandighosha",
            "prarthana", "zee sarthak", "sarthak", "colors odia", "star kiran", "dd odia",
            "mbc tv", "naxatra", "news18 odia", "zee odisha", "sidharth", "jay jagannath",
            "bada khabar", "focus odisha", "kamayab", "kamyab",
        ),
        "Telugu" to listOf(
            "telugu", "andhra", "telangana", "hyderabad", "etv telugu", "etv andhra", "etv telangana",
            "etv cinema", "etv plus", "etv abhiruchi", "etv life", "gemini tv", "gemini movies",
            "gemini comedy", "gemini music", "star maa", "maa tv", "maa movies", "maa gold",
            "maa music", "zee telugu", "zee cinemalu", "ntv telugu", "tv9 telugu", "tv5 news",
            "abn andhra", "sakshi tv", "v6 news", "t news", "10tv", "hmtv", "mahaa news",
            "i news", "svbc", "bhakti tv", "vanitha tv", "kushi tv", "prime9", "studio n",
        ),
        "Tamil" to listOf(
            "tamil", "chennai", "sun tv", "sun music", "sun news", "sun life", "ktv", "adithya",
            "chutti tv", "star vijay", "vijay tv", "vijay super", "vijay takkar", "zee tamil",
            "zee thirai", "colors tamil", "kalaignar", "seithigal", "isaiaruvi", "sirippoli",
            "murasu", "jaya tv", "jaya max", "jaya plus", "j movies", "polimer", "puthiya thalaimurai",
            "thanthi tv", "news7 tamil", "news18 tamil", "sathiyam", "captain tv", "makkal tv",
            "raj tv", "raj music", "raj digital", "vasanth tv", "mega tv", "dd podhigai",
            "podhigai", "vendhar", "malaimurasu", "velicham", "angel tv", "peppers tv",
        ),
        "Kannada" to listOf(
            "kannada", "karnataka", "bengaluru", "bangalore", "udaya tv", "udaya movies",
            "udaya music", "udaya comedy", "chintu tv", "star suvarna", "suvarna", "zee kannada",
            "zee picchar", "colors kannada", "colors super", "public tv", "tv9 kannada",
            "news18 kannada", "power tv", "kasthuri", "dd chandana", "chandana", "sri sankara",
            "raj music kannada", "btv kannada", "digvijaya", "vistara",
        ),
        "Malayalam" to listOf(
            "malayalam", "kerala", "kochi", "trivandrum", "asianet", "surya tv", "surya movies",
            "surya music", "surya comedy", "kochu tv", "mazhavil manorama", "manorama news",
            "flowers tv", "kairali", "amrita tv", "mathrubhumi", "24 news", "mediaone",
            "janam tv", "zee keralam", "reporter tv", "kaumudy", "jeevan tv", "jaihind",
            "dd malayalam", "we tv", "safari tv", "kappa tv", "shalom", "goodness", "harvest",
        ),
        "Bengali" to listOf(
            "bengali", "bangla", "kolkata", "calcutta", "star jalsha", "jalsha movies",
            "zee bangla", "zee bangla cinema", "colors bangla", "sun bangla", "sony aath",
            "abp ananda", "zee 24 ghanta", "24 ghanta", "news18 bangla", "tv9 bangla",
            "republic bangla", "calcutta news", "kolkata tv", "dd bangla", "aakash aath",
            "sangeet bangla", "rupashi bangla", "bangla time", "dhoom music", "fatafati",
            "enterr10 bangla", "khushboo bangla", "r plus", "ctvn", "high news",
        ),
        "Marathi" to listOf(
            "marathi", "maharashtra", "mumbai", "pune", "star pravah", "pravah picture",
            "zee marathi", "zee talkies", "zee yuva", "zee 24 taas", "24 taas", "colors marathi",
            "sony marathi", "abp majha", "news18 lokmat", "lokmat", "tv9 marathi", "saam tv",
            "jai maharashtra", "lokshahi", "fakt marathi", "sangeet marathi", "9x jhakaas",
            "jhakaas", "maiboli", "dd sahyadri", "sahyadri", "shemaroo marathibana", "marathibana",
        ),
        "Gujarati" to listOf(
            "gujarati", "gujarat", "ahmedabad", "surat", "colors gujarati", "zee 24 kalak",
            "24 kalak", "abp asmita", "tv9 gujarati", "news18 gujarati", "sandesh news",
            "gstv", "vtv gujarati", "dd girnar", "girnar", "mantavya", "cnbc bajar",
            "shemaroo gujarati", "vrutti",
        ),
        "Punjabi" to listOf(
            "punjabi", "punjab", "chandigarh", "amritsar", "ptc punjabi", "ptc news",
            "ptc chak de", "ptc music", "ptc simran", "mh1", "mh one", "pitaara",
            "zee punjabi", "zee punjab", "news18 punjab", "living india", "fateh tv",
            "chardikla", "dd punjabi", "brit asia", "9x tashan", "tashan", "balle balle",
            "hamdard", "chardikla time", "prime asia", "sanha", "global punjab",
        ),
        "Bhojpuri" to listOf(
            "bhojpuri", "b4u bhojpuri", "zee biskope", "biskope", "filamchi", "dabangg",
            "big ganga", "zee ganga", "oscar movies bhojpuri", "sangeet bhojpuri", "dd bihar",
            "news18 bihar", "zee bihar", "kashish news", "sadhna prime",
        ),
        "Assamese" to listOf(
            "assamese", "assam", "guwahati", "dy365", "prag news", "pratidin time",
            "news live", "assam talks", "rang tv", "ramdhenu", "rengoni", "jonack",
            "spandan", "nk tv", "dd north east", "news18 assam", "northeast live",
        ),
        "Urdu" to listOf(
            "dd urdu", "etv urdu", "news18 urdu", "zee salaam", "munsif tv", "tehzeeb tv",
            "gulistan news", "dd kashir", "kashir",
        ),
        "English" to listOf(
            "english", "times now", "mirror now", "et now", "republic world", "republic tv",
            "ndtv 24x7", "ndtv profit", "cnn news18", "cnn-news18", "wion", "india today",
            "dd india", "news9", "newsx", "cnbc tv18", "bloomberg quint", "bqlive",
            "movies now", "mnx", "mn+", "romedy now", "star movies", "sony pix", "&flix",
            "&prive", "hbo india", "hbo", "wb india", "comedy central", "colors infinity",
            "zee cafe", "star world", "vh1", "9xo", "star sports select",
        ),
        "Hindi" to listOf(
            "hindi", "bollywood", "india", "bharat", "hindustan", "desi", "doordarshan", "dd ",
            "aaj tak", "abp news", "abp ganga", "zee news", "zee tv", "zee cinema", "zee classic",
            "zee anmol", "zee action", "zee bollywood", "zee bharat", "zee hindustan",
            "star plus", "star bharat", "star gold", "star utsav", "sony sab", "sony set",
            "sony max", "sony wah", "sony pal", "sony yay", "colors tv", "colors rishtey",
            "colors cineplex", "rishtey", "dangal", "shemaroo", "b4u", "9xm", "9x jalwa",
            "mastiii", "zoom", "zing", "bindass", "republic bharat", "india tv", "news24",
            "news nation", "news18 india", "tv9 bharatvarsh", "good news today", "gnt",
            "sansad tv", "lok sabha", "rajya sabha", "dd national", "dd news", "dd bharati",
            "dd kisan", "dd sports", "epic tv", "aastha", "sanskar", "satsang", "shubh tv",
            "divya", "ishwar", "sadhna", "mahavira", "jinwani", "paras", "mh1 shraddha",
            "goldmines", "manoranjan", "enterr10", "maha movie", "cinema tv", "wow cinema",
            "movie plus", "filmy", "utv", "pogo", "hungama", "super hungama", "disney",
            "sonic", "nick", "nickelodeon", "cartoon network", "discovery kids", "gubbare",
            "chumbak", "showbox", "mtv", "music india", "e24", "bharat24", "sudarshan",
            "khabar", "samachar", "jantantra", "bharat samachar", "live hindustan", "ndtv india",
            "cnbc awaaz", "zee business", "swadesh", "et now swadesh",
            "star sports", "sony ten", "sony sports", "sports18", "eurosport", "fancode",
            "discovery", "nat geo", "national geographic", "history tv18", "animal planet",
            "sony bbc earth", "tlc", "fox life",
        ),
    )

    private val LANGUAGE_EXPLICIT_ALIASES: Map<String, String> = mapOf(
        "od" to "Odia", "ori" to "Odia", "or" to "Odia", "odia" to "Odia", "oriya" to "Odia",
        "hi" to "Hindi", "hin" to "Hindi", "hindi" to "Hindi",
        "en" to "English", "eng" to "English", "english" to "English",
        "te" to "Telugu", "tel" to "Telugu", "telugu" to "Telugu",
        "ta" to "Tamil", "tam" to "Tamil", "tamil" to "Tamil",
        "kn" to "Kannada", "kan" to "Kannada", "kannada" to "Kannada",
        "ml" to "Malayalam", "mal" to "Malayalam", "malayalam" to "Malayalam",
        "bn" to "Bengali", "ben" to "Bengali", "bengali" to "Bengali", "bangla" to "Bengali",
        "mr" to "Marathi", "mar" to "Marathi", "marathi" to "Marathi",
        "gu" to "Gujarati", "guj" to "Gujarati", "gujarati" to "Gujarati",
        "pa" to "Punjabi", "pan" to "Punjabi", "punjabi" to "Punjabi",
        "bho" to "Bhojpuri", "bhojpuri" to "Bhojpuri",
        "as" to "Assamese", "asm" to "Assamese", "assamese" to "Assamese",
        "ur" to "Urdu", "urd" to "Urdu", "urdu" to "Urdu",
    )

    private val LANGUAGE_KEYWORD_REGEXES: List<Pair<String, Regex>> by lazy {
        INDIAN_LANGUAGE_RULES.map { (lang, keywords) ->
            val pattern = keywords.joinToString("|") { kw ->
                "(?<![a-z0-9])${Regex.escape(kw.trim())}(?![a-z0-9])"
            }
            lang to Regex(pattern, RegexOption.IGNORE_CASE)
        }
    }

    private val GROUP_NOISE_REGEX = Regex(
        """(?i)\b(?:jiotv|jio\s*tv|tataplay|tata\s*sky|airtel|dish\s*tv|sun\s*direct|yupptv|mx\s*player|sonyliv|zee5|hotstar|india|indian|live\s*tv|channels?|hd|fhd|uhd|4k)\b""",
    )

    private val KNOWN_INDIAN_TERMS: Set<String> by lazy {
        INDIAN_LANGUAGE_RULES.flatMap { it.second }.toSet()
    }

    fun isIndianChannel(channel: Channel): Boolean {
        val nameLower = channel.name.lowercase()
        val catLower = channel.categoryName.lowercase()
        val tvgIdLower = channel.tvgId?.lowercase().orEmpty()
        val countryLower = channel.tvgCountry?.trim()?.lowercase().orEmpty()
        val langLower = channel.tvgLanguage?.trim()?.lowercase().orEmpty()

        // 1. Explicit country check
        if (countryLower.isNotEmpty()) {
            val tokens = countryLower.split(',', ';', '/', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.any { it in listOf("in", "ind", "india") }) return true
            if (tokens.any { it in FOREIGN_COUNTRY_CODES }) return false
        }

        // 2. Hard-block foreign country tags / prefixes / IDs / foreign broadcasters
        if (FOREIGN_BRACKET_PREFIX_REGEX.containsMatchIn(channel.name.trim()) ||
            FOREIGN_BRACKET_PREFIX_REGEX.containsMatchIn(channel.categoryName.trim())
        ) {
            return false
        }
        if (tvgIdLower.isNotEmpty() && FOREIGN_ID_SUFFIX_REGEX.containsMatchIn(tvgIdLower)) {
            return false
        }
        val combined = "$nameLower $catLower $langLower"
        if (FOREIGN_GROUP_OR_NAME_TOKENS.any { token -> token in combined }) {
            return false
        }

        // 3. Explicit Indian ID / language / broadcaster match
        if (tvgIdLower.isNotEmpty() && INDIA_ID_REGEX.containsMatchIn(tvgIdLower)) {
            return true
        }
        if (KNOWN_INDIAN_TERMS.any { term -> term in combined }) {
            return true
        }
        return false
    }

    fun classifyLanguage(channel: Channel): String {
        // 1. Trust explicit tvg-language metadata first (handles multi-lang like "Hindi, English" -> Hindi priority)
        val rawLang = channel.tvgLanguage?.trim().orEmpty()
        if (rawLang.isNotEmpty()) {
            val tokens = rawLang.lowercase()
                .split(',', ';', '/', '|', '&')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val matched = tokens.mapNotNull { tok ->
                LANGUAGE_EXPLICIT_ALIASES[tok] ?: LANGUAGE_EXPLICIT_ALIASES[tok.substringBefore('-')]
            }.distinct()
            if (matched.isNotEmpty()) {
                return if ("Hindi" in matched && matched.size > 1) "Hindi" else matched.first()
            }
        }

        // 2. Match strictly on channel name + cleaned group title (NEVER raw substring on @jiotv IDs!)
        val cleanedGroup = GROUP_NOISE_REGEX.replace(channel.categoryName, " ")
        val nameAndGroup = "${channel.name} $cleanedGroup"

        for ((language, regex) in LANGUAGE_KEYWORD_REGEXES) {
            if (regex.containsMatchIn(nameAndGroup)) {
                return language
            }
        }
        return "Hindi"
    }

    private val GENRE_RULES: List<Pair<String, Regex>> by lazy {
        listOf(
            "Kids" to wordBoundaryRegex(
                "disney", "disney channel", "disney junior", "disney xd", "hungama", "super hungama",
                "nick", "nickelodeon", "nick jr", "nick hd", "sonic", "cartoon network", "cn",
                "pogo", "sony yay", "yay", "discovery kids", "gubbare", "etv bal", "bal bharat",
                "chutti", "chintu", "kochu", "kushi", "chumbak", "kids", "cartoon", "doraemon", "shinchan",
            ),
            "Sports" to wordBoundaryRegex(
                "star sports", "sony ten", "sony sports", "sony six", "sports18", "dd sports",
                "eurosport", "fancode", "ten 1", "ten 2", "ten 3", "ten 5", "sport", "sports",
                "cricket", "football", "ipl", "willow",
            ),
            "Infotainment" to wordBoundaryRegex(
                "infotainment", "documentary", "science", "history", "history tv18", "discovery",
                "nat geo", "national geographic", "animal planet", "sony bbc earth", "bbc earth",
                "tlc", "epic", "epic tv", "fox life", "travel", "food", "gyan", "kisan",
                "dd bharati", "safari tv", "lifestyle", "wildlife",
            ),
            "Music" to wordBoundaryRegex(
                "music", "9xm", "9x jalwa", "9x tashan", "9x jhakaas", "9xo", "mastiii",
                "zing", "mtv", "mtv beats", "vh1", "showbox", "b4u music", "sangeet", "isaiaruvi",
                "sun music", "gemini music", "maa music", "udaya music", "surya music",
                "raj music", "dhoom music", "maiboli", "ptc music", "ptc chak de", "mh1",
                "tarang music", "e24", "music india", "zoom",
            ),
            "Devotional" to wordBoundaryRegex(
                "devotional", "bhakti", "religious", "spiritual", "aastha", "sanskar",
                "satsang", "shubh", "shubh tv", "divya", "ishwar", "sadhna", "shraddha", "jinwani",
                "paras", "prarthana", "svbc", "sri sankara", "sankara", "shalom", "angel tv",
                "goodness", "harvest", "ptc simran", "bhakti tv", "jay jagannath", "vedic", "god tv",
            ),
            "Movies" to wordBoundaryRegex(
                "movie", "movies", "cinema", "talkies", "filmy", "biskope", "thirai", "picchar",
                "cinemalu", "utv", "sony max", "max hd", "max 2", "sony wah", "star gold",
                "colors cineplex", "cineplex", "b4u movies", "b4u kadak", "zee action", "zee classic",
                "zee bollywood", "zee anmol cinema", "star movies", "movies now", "mnx", "mn+",
                "&pictures", "&xplor", "&flix", "&prive", "romedy", "romedy now", "goldmines",
                "manoranjan", "maha movie", "filamchi", "jalsha movies", "udaya movies",
                "gemini movies", "maa movies", "surya movies", "j movies", "pravah picture",
                "shemaroo bollywood", "alankar", "tarang cine", "hbo", "wb", "sony pix",
            ),
            "News" to wordBoundaryRegex(
                "news", "samachar", "khabar", "tv9", "ndtv", "aaj tak", "abp", "republic",
                "times now", "mirror now", "et now", "wion", "cnbc", "zee business", "zee news",
                "zee bharat", "zee hindustan", "zee 24 ghanta", "zee 24 taas", "zee 24 kalak",
                "zee odisha", "swadesh", "news18", "news24", "news7", "kanak", "otv", "odisha tv",
                "argus", "kalinga", "nandighosha", "prameya", "puthiya", "thanthi", "polimer",
                "manorama", "mathrubhumi", "24 news", "mediaone", "janam", "24 ghanta", "24 taas",
                "24 kalak", "asmita", "sandesh", "gstv", "lokmat", "saam", "sakshi", "v6",
                "hmtv", "ntv", "abn", "tv5", "sansad", "lok sabha", "rajya sabha", "dd news",
                "dd india", "prag", "dy365", "pratidin", "public tv", "power tv", "suvarna news",
                "india today", "india tv", "bharat24",
            ),
        )
    }

    private fun wordBoundaryRegex(vararg keywords: String): Regex {
        val pattern = keywords.joinToString("|") { kw ->
            "(?<![a-z0-9])${Regex.escape(kw.trim())}(?![a-z0-9])"
        }
        return Regex(pattern, RegexOption.IGNORE_CASE)
    }

    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val PRIORITY_SCORE_CACHE = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private val PRIORITY_CHANNEL_BRANDS: List<String> = listOf(
        // Specific compound brands first so short base names ("colors", "tarang", "etv", "disney") never shadow them
        "colors cineplex", "colors rishtey", "colors infinity", "colors odia", "colors tamil",
        "colors kannada", "colors marathi", "colors gujarati", "colors bangla",
        "discovery kids", "discovery science", "discovery turbo", "discovery channel", "discovery",
        "disney channel", "disney junior", "disney xd", "disney",
        "super hungama", "hungama", "nick hd", "nick jr", "nickelodeon", "nick",
        "cartoon network", "pogo", "sony yay", "sonic", "gubbare", "etv bal bharat", "etv bal",
        // Top Hindi / National Entertainment & General
        "star plus", "colors hd", "colors tv", "colors", "sony sab", "sony entertainment", "sony tv", "set",
        "zee tv", "&tv", "star bharat", "dangal", "star utsav", "zee anmol", "sony pal", "dd national",
        // Top Sports
        "star sports 1 hindi", "star sports 1", "star sports 2", "star sports select 1", "star sports select 2",
        "sony sports ten 1", "sony ten 1", "ten 1", "sony sports ten 2", "sony ten 2", "sony sports ten 3", "sony sports ten 5",
        "sports18 1", "sports18", "dd sports", "eurosport",
        // Top Movies
        "star gold 2", "star gold", "sony max 2", "sony max", "zee cinema", "&pictures",
        "zee bollywood", "b4u movies", "goldmines", "sony wah", "star movies", "sony pix", "movies now", "mnx",
        // Top News
        "aaj tak", "abp news", "india tv", "zee news", "news18 india", "republic bharat", "tv9 bharatvarsh",
        "ndtv india", "dd news", "times now", "ndtv 24x7", "wion", "india today", "cnn news18",
        // Top Infotainment
        "national geographic", "nat geo", "history tv18", "animal planet", "sony bbc earth", "epic tv", "tlc",
        // Top Music & Devotional
        "9xm", "mtv", "mastiii", "zoom", "b4u music", "9x jalwa", "zing", "showbox",
        "aastha", "sanskar", "satsang", "shubh tv", "sadhna",
        // Top Odia
        "tarang tv", "tarang music", "tarang cine", "tarang", "zee sarthak", "star kiran", "otv", "kanak news",
        "prameya news7", "kalinga tv", "alankar", "manjari", "prarthana", "dd odia",
        // Top Telugu
        "star maa movies", "star maa", "etv telugu", "etv cinema", "etv", "gemini movies", "gemini tv", "zee telugu", "tv9 telugu",
        // Top Tamil
        "sun tv", "sun music", "star vijay", "zee tamil", "ktv", "chutti tv",
    )

    private val PRIORITY_BRAND_SCORES: List<Pair<String, Int>> by lazy {
        PRIORITY_CHANNEL_BRANDS.mapIndexed { idx, brand -> brand to idx }
    }

    fun channelPriorityScore(channel: Channel): Int {
        PRIORITY_SCORE_CACHE[channel.name]?.let { return it }
        val norm = MULTI_SPACE_REGEX.replace(
            channel.name.lowercase()
                .replace("hd", "")
                .replace("fhd", "")
                .replace("uhd", "")
                .replace("4k", ""),
            " ",
        ).trim()
        var score = 10_000
        for ((brand, candidateScore) in PRIORITY_BRAND_SCORES) {
            if (norm == brand || norm.startsWith("$brand ") || norm.contains(brand)) {
                score = candidateScore
                break
            }
        }
        if (PRIORITY_SCORE_CACHE.size > 4_096) {
            PRIORITY_SCORE_CACHE.clear()
        }
        PRIORITY_SCORE_CACHE.putIfAbsent(channel.name, score)
        return score
    }

    fun sortChannelsByPriority(
        channels: List<Channel>,
        preferHindiOverEnglish: Boolean = false,
        preferNationalLanguageOrder: Boolean = false,
    ): List<Channel> {
        if (channels.size <= 1) return channels
        val count = channels.size
        val scores = IntArray(count) { i -> channelPriorityScore(channels[i]) }
        val langRanks = IntArray(count) { i ->
            val lang = channels[i].language
            when {
                preferHindiOverEnglish -> when (lang) {
                    "Hindi" -> 0
                    "English" -> 1
                    else -> 2
                }
                preferNationalLanguageOrder -> when (lang) {
                    "Hindi" -> 0
                    "Odia" -> 1
                    "English" -> 2
                    else -> 3
                }
                else -> 0
            }
        }
        val indices = Array(count) { it }
        indices.sortWith { a, b ->
            val lCmp = langRanks[a].compareTo(langRanks[b])
            if (lCmp != 0) return@sortWith lCmp
            val sCmp = scores[a].compareTo(scores[b])
            if (sCmp != 0) return@sortWith sCmp
            val hdCmp = (!channels[a].isHd).compareTo(!channels[b].isHd)
            if (hdCmp != 0) return@sortWith hdCmp
            val nCmp = (channels[a].number ?: Int.MAX_VALUE).compareTo(channels[b].number ?: Int.MAX_VALUE)
            if (nCmp != 0) return@sortWith nCmp
            channels[a].name.compareTo(channels[b].name)
        }
        return ArrayList<Channel>(count).apply {
            for (idx in indices) add(channels[idx])
        }
    }

    fun filterForGenreTab(allChannels: List<Channel>, genre: String): List<Channel> {
        val genreMatches = allChannels.filter { it.genre.equals(genre, ignoreCase = true) }
        if (genreMatches.isEmpty()) return emptyList()
        val hindiAndEnglish = genreMatches.filter {
            it.language.equals("Hindi", ignoreCase = true) ||
                it.language.equals("English", ignoreCase = true)
        }
        return hindiAndEnglish.ifEmpty { genreMatches }
    }

    fun normalizeCachedChannel(channel: Channel): Channel {
        val cleanLang = classifyLanguage(channel)
        val cleanGenre = classifyGenre(channel)

        return if (cleanLang == channel.language && cleanGenre == channel.genre) {
            channel
        } else {
            channel.copy(
                language = cleanLang,
                genre = cleanGenre,
                categoryId = cleanGenre.lowercase(),
                categoryName = cleanGenre,
            )
        }
    }

    fun classifyGenre(channel: Channel): String {
        if (channel.kind == MediaKind.VOD) return "Movies"
        val cleanedGroup = GROUP_NOISE_REGEX.replace(channel.categoryName, " ")
        val combined = "${channel.name} $cleanedGroup"

        for ((genre, regex) in GENRE_RULES) {
            if (regex.containsMatchIn(combined)) {
                return genre
            }
        }
        return "Entertainment"
    }

    fun isStructurallyValidStream(channel: Channel): Boolean {
        val nameLower = channel.name.lowercase()
        if (DEAD_NAME_MARKERS.any { it in nameLower }) return false

        val cleanUrl = channel.streamUrl.substringBefore('|').trim()
        if (cleanUrl.isBlank() || cleanUrl.length < 10) return false
        val lower = cleanUrl.lowercase()
        if ("example.com" in lower || "0.0.0.0" in lower) return false

        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("rtmps://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("udp://") ||
            lower.startsWith("rtp://")
    }

    /**
     * Applies strict Indian geo-filtering, smart Language + Genre classification,
     * deduplication, and optional concurrent dead-link probing.
     */
    suspend fun processCatalog(
        rawChannels: List<Channel>,
        networkClients: NetworkClients? = null,
        probeLinks: Boolean = true,
        strictIndianOnly: Boolean = true,
    ): List<Channel> {
        val classified = rawChannels.asSequence()
            .filter { isStructurallyValidStream(it) }
            .filter { !strictIndianOnly || isIndianChannel(it) }
            .distinctBy { it.streamUrl.substringBefore('|').trim() }
            .mapIndexed { idx, ch ->
                val lang = classifyLanguage(ch)
                val genre = classifyGenre(ch)
                val hd = ch.isHd ||
                    ch.name.contains("HD", ignoreCase = true) ||
                    ch.name.contains("FHD", ignoreCase = true) ||
                    ch.name.contains("1080", ignoreCase = true) ||
                    ch.name.contains("4K", ignoreCase = true)
                ch.copy(
                    language = lang,
                    genre = genre,
                    categoryId = genre.lowercase(),
                    categoryName = genre,
                    isHd = hd,
                    number = ch.number?.takeIf { it > 0 } ?: (idx + 1),
                )
            }
            .toList()

        if (!probeLinks || networkClients == null || classified.isEmpty()) {
            return classified
        }

        return filterWorkingChannels(classified, networkClients)
    }

    /**
     * Fast parallel stream liveness check (`HEAD` / lightweight header-only `GET` with 2.5s connect,
     * 3s read timeout). Automatically skips pruning if the device appears completely offline.
     */
    suspend fun filterWorkingChannels(
        channels: List<Channel>,
        networkClients: NetworkClients,
    ): List<Channel> = withContext(Dispatchers.IO) {
        if (channels.isEmpty()) return@withContext emptyList()

        val base = networkClients.buildBaseClient(allowInsecureSsl = true)
        val probeClient = base.newBuilder()
            .connectTimeout(2_500L, TimeUnit.MILLISECONDS)
            .readTimeout(3_000L, TimeUnit.MILLISECONDS)
            .writeTimeout(3_000L, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(false)
            .build()

        val semaphore = Semaphore(20)
        val dnsOrOfflineFailures = AtomicInteger(0)

        val results = coroutineScope {
            channels.map { ch ->
                async {
                    semaphore.withPermit {
                        val alive = probeSingleChannel(ch, probeClient, networkClients, dnsOrOfflineFailures)
                        if (alive) ch else null
                    }
                }
            }.awaitAll()
        }

        val aliveList = results.filterNotNull()
        // Offline safety guard: if nearly everything failed DNS/socket (no internet), preserve structurally valid channels
        if (aliveList.isEmpty() && dnsOrOfflineFailures.get() >= (channels.size * 0.9).toInt()) {
            return@withContext channels
        }
        aliveList
    }

    private fun probeSingleChannel(
        channel: Channel,
        client: OkHttpClient,
        networkClients: NetworkClients,
        dnsFailures: AtomicInteger,
    ): Boolean {
        val parsed = StreamHeaderParser.parse(
            rawUrl = channel.streamUrl,
            channelHeaders = channel.httpHeaders,
            channelUserAgent = channel.userAgent,
            channelReferer = channel.referer,
            channelOrigin = channel.origin,
        )
        val url = parsed.cleanUrl
        val lower = url.lowercase()

        // Non-HTTP streams: verify TCP socket connectivity if host/port parseable
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return runCatching {
                val uri = URI(url)
                val host = uri.host ?: return true
                val port = if (uri.port > 0) uri.port else if (lower.startsWith("rtsp")) 554 else 1935
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), 1_500)
                }
                true
            }.getOrDefault(false)
        }

        val userAgents = listOfNotNull(
            parsed.userAgent,
            NetworkClients.DEFAULT_PLAYER_USER_AGENT,
            "VLC/3.0.21 LibVLC/3.0.21",
        ).distinct()

        for (ua in userAgents) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", networkClients.sanitizeHeaderValue(ua))
                    .header("Range", "bytes=0-511")
                    .apply {
                        parsed.headers.forEach { (k, v) ->
                            if (!k.equals("User-Agent", ignoreCase = true)) {
                                header(k, networkClients.sanitizeHeaderValue(v))
                            }
                        }
                    }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val code = resp.code
                    if (code in 200..299 || code == 206 || code == 304) {
                        return true
                    }
                    if (code == 404 || code == 410 || code >= 500) {
                        return false
                    }
                }
            } catch (e: UnknownHostException) {
                dnsFailures.incrementAndGet()
                return false
            } catch (_: Throwable) {
                // Retry with next UA or fail
            }
        }
        return false
    }
}
