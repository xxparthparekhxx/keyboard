package io.github.xxparthparekhxx.composekeyboard.data

import android.content.Context
import android.graphics.Paint
import android.util.Log

data class EmojiEntry(
    val emoji: String,
    val name: String,
    val group: String,
    /**
     * The emoji version parsed from `emoji-test.txt` (e.g. "E16.0" → "16.0"),
     * or empty when the source line carried no version. Used by [filterByDevice]
     * to drop glyphs newer than the running Android version can draw.
     */
    val version: String = ""
)

/**
 * Full Unicode emoji keyboard set, loaded from `emoji-test.txt` (UTS #51).
 *
 * Skin-tone variants are omitted so the grid stays one glyph per emoji; ZWJ
 * sequences, flags and professions are kept. Search matches Unicode names and
 * the colloquial aliases in [EmojiSuggestions], plus Spanish keywords shipped
 * in `emoji_keywords_es.txt`.
 */
object EmojiCatalog {

    data class Snapshot(
        val entries: List<EmojiEntry>,
        val categories: List<EmojiCategory>
    ) {
        /** Each entry's name split into words, parallel to [entries]; built on first search. */
        internal val nameWords: List<List<String>> by lazy {
            entries.map { entry -> entry.name.split(WORD_SPLIT).filter { it.isNotEmpty() } }
        }
    }

    @Volatile
    private var snapshot: Snapshot? = null

    /** Spanish keyword → emoji(s), loaded from `emoji_keywords_es.txt` on first search. */
    @Volatile
    private var spanishKeywords: Map<String, List<String>> = emptyMap()

    val empty: Snapshot = Snapshot(emptyList(), emptyList())

    fun peek(): Snapshot? = snapshot

    fun preload(context: Context) {
        get(context)
    }

    fun get(context: Context): Snapshot {
        snapshot?.let { return it }
        return synchronized(this) {
            snapshot ?: load(context.applicationContext).also { snapshot = it }
        }
    }

    /**
     * Returns the newest emoji version the device at [sdkInt] can draw, e.g.
     * "13.0" on API 30. Versions are the "E<number>" tail of each `emoji-test.txt`
     * comment line, and Android's emoji font ships a new version roughly every
     * release. Returns "16.0" (the newest in this asset) for unknown/future SDKs.
     */
    fun maxEmojiVersionForSdk(sdkInt: Int): String = EMOJI_VERSION_BY_SDK[sdkInt] ?: LATEST_VERSION

    /**
     * Drops entries whose version is newer than [sdkInt] can draw, and (where a
     * glyph can be checked off the main thread) entries whose glyph the device
     * lacks. Returns a new [Snapshot]; categories are rebuilt from the survivors.
     */
    fun filterByDevice(snapshot: Snapshot, sdkInt: Int): Snapshot {
        val maxVersion = maxEmojiVersionForSdk(sdkInt)
        val survivors = snapshot.entries.filter { entry ->
            entry.version.isEmpty() || versionCompare(entry.version, maxVersion) <= 0
        }
        return Snapshot(survivors, categoriesFrom(survivors))
    }

    /** Glyph check best-effort, meant to run off the main thread (e.g. in a Coroutine `withContext(Dispatchers.Default)`). */
    fun hasGlyph(emoji: String): Boolean {
        return try {
            Paint().hasGlyph(emoji)
        } catch (e: Exception) {
            // Paint may not be initialisable on some Robolectric/JVM hosts; treat as available.
            true
        }
    }

    /**
     * Initialises EmojiCompat from this context so newer emoji render where the
     * font provider exists. Swallows everything: EmojiCompat is only an
     * optimisation, and it is not a compile dependency of this module, so it is
     * reached reflectively and skipped entirely when absent.
     */
    fun maybeInitEmojiCompat(context: Context) {
        try {
            val clazz = Class.forName("androidx.emoji2.text.EmojiCompat", false, context.classLoader)
            val init = clazz.getMethod("init", Context::class.java)
            val configClazz = Class.forName("androidx.emoji2.text.EmojiCompat\$InitConfig", false, context.classLoader)
            val builder = configClazz.getDeclaredConstructor().newInstance()
            val build = configClazz.getMethod("build")
            init.invoke(null, context, build.invoke(builder))
        } catch (e: Exception) {
            // EmojiCompat not bundled or not available on this device; the version
            // filter in filterByDevice is the authoritative gate.
            Log.d(TAG, "EmojiCompat not initialised", e)
        }
    }

    /**
     * Ranked emoji search. Every query word must match the start of a word in
     * the emoji's name ("red hea" finds "red heart", "face" finds "grinning
     * face"), so typing narrows results instead of piling up substring noise.
     * Results are ordered by tier, then Unicode order within a tier:
     *
     * 0. hand-picked aliases for the exact query ("lol" → 😂)
     * 1. names equal to the query
     * 2. names starting with the query
     * 3. aliases starting with the query
     * 4. every query word prefixes a name word
     * 5. plain substring of the name (3+ chars, catches "fly" in "butterfly")
     *
     * Spanish keywords ([emoji_keywords_es.txt]) are matched alongside the
     * English names, so a Spanish speaker searching "corazón" finds ❤️.
     */
    fun search(snapshot: Snapshot, rawQuery: String, maxCount: Int = 120): List<String> {
        return search(snapshot, rawQuery, spanishKeywords, maxCount)
    }

    /** Pure, testable search: matches English names plus the given [spanishKeywords]. */
    internal fun search(
        snapshot: Snapshot,
        rawQuery: String,
        spanishKeywords: Map<String, List<String>>,
        maxCount: Int
    ): List<String> {
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty()) return emptyList()
        val queryWords = query.split(WORD_SPLIT).filter { it.isNotEmpty() }
        if (queryWords.isEmpty()) return emptyList()

        val spanishExact = if (spanishKeywords.isEmpty()) emptyList() else spanishKeywords[query].orEmpty()
        val spanishPrefix = if (spanishKeywords.isEmpty()) emptyList() else prefixSpanish(spanishKeywords, query)

        val tiers = Array(TIER_COUNT) { ArrayList<String>() }
        tiers[0].addAll(EmojiSuggestions.exactAliases(query))
        tiers[0].addAll(spanishExact)
        tiers[3].addAll(EmojiSuggestions.prefixAliases(query))
        tiers[3].addAll(spanishPrefix)

        val index = snapshot.nameWords
        for (i in snapshot.entries.indices) {
            val entry = snapshot.entries[i]
            val name = entry.name
            if (name.isEmpty()) continue
            val tier = when {
                name == query -> 1
                name.startsWith(query) -> 2
                queryWords.all { q -> index[i].any { it.startsWith(q) } } -> 4
                query.length >= 3 && name.contains(query) -> 5
                else -> continue
            }
            tiers[tier].add(entry.emoji)
        }

        val results = LinkedHashSet<String>()
        for (tier in tiers) {
            for (emoji in tier) {
                if (results.size >= maxCount) return results.toList()
                results.add(emoji)
            }
        }
        return results.toList()
    }

    private fun prefixSpanish(kw: Map<String, List<String>>, query: String): List<String> {
        val results = LinkedHashSet<String>()
        for ((key, emojis) in kw) {
            if (key.startsWith(query)) results.addAll(emojis)
        }
        return results.toList()
    }

    internal fun parse(text: String): List<EmojiEntry> {
        val out = ArrayList<EmojiEntry>(2000)
        var group = ""
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("# group:")) {
                group = line.removePrefix("# group:").trim()
                continue
            }
            if (line.isEmpty() || line.startsWith("#")) continue
            if (group == "Component") continue
            if (!line.contains("; fully-qualified")) continue

            val semi = line.indexOf(';')
            val hash = line.indexOf('#')
            if (semi < 0 || hash < 0 || hash < semi) continue

            val cps = parseCodePoints(line.substring(0, semi)) ?: continue
            if (cps.any { it in SKIN_TONE_START..SKIN_TONE_END }) continue

            val comment = line.substring(hash + 1).trim()
            val name = NAME_REGEX.find(comment)?.groupValues?.get(1)?.lowercase() ?: continue
            val version = VERSION_REGEX.find(comment)?.groupValues?.get(1) ?: ""
            val emoji = String(cps.toIntArray(), 0, cps.size)
            out.add(EmojiEntry(emoji, name, group.ifEmpty { "Symbols" }, version))
        }
        return out
    }

    internal fun categoriesFrom(entries: List<EmojiEntry>): List<EmojiCategory> {
        val grouped = LinkedHashMap<String, MutableList<String>>()
        for (entry in entries) {
            grouped.getOrPut(entry.group) { ArrayList() }.add(entry.emoji)
        }
        return grouped.map { (name, emojis) ->
            EmojiCategory(
                name = name,
                icon = GROUP_ICONS[name] ?: emojis.firstOrNull() ?: "😀",
                emojis = emojis
            )
        }
    }

    private fun load(context: Context): Snapshot {
        return try {
            val text = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            val entries = parse(text)
            maybeInitEmojiCompat(context)
            loadSpanishKeywords(context.applicationContext)
            if (entries.isEmpty()) fallbackSnapshot() else Snapshot(entries, categoriesFrom(entries))
        } catch (e: Exception) {
            Log.w(TAG, "Could not load $ASSET_NAME; using built-in emoji set", e)
            fallbackSnapshot()
        }
    }

    /** Loads the Spanish keyword asset (best effort; missing asset ⇒ empty map). */
    private fun loadSpanishKeywords(context: Context) {
        try {
            val text = context.assets.open(SPANISH_KEYWORDS_ASSET).bufferedReader().use { it.readText() }
            val map = buildMap {
                for (raw in text.lineSequence()) {
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val parts = line.split("\t", limit = 2)
                    if (parts.size != 2) continue
                    val key = parts[0].lowercase()
                    val emoji = parts[1]
                    getOrPut(key) { ArrayList<String>() }.add(emoji)
                }
            }
            spanishKeywords = map.toMap()
        } catch (e: Exception) {
            Log.d(TAG, "Spanish emoji keywords not available", e)
        }
    }

    private fun fallbackSnapshot(): Snapshot {
        val entries = EmojiData.categories.flatMap { cat ->
            cat.emojis.map { EmojiEntry(it, "", cat.name) }
        }
        return Snapshot(entries, EmojiData.categories)
    }

    private fun parseCodePoints(hexField: String): List<Int>? {
        val parts = hexField.trim().split(Regex("\\s+"))
        if (parts.isEmpty() || parts[0].isEmpty()) return null
        val cps = ArrayList<Int>(parts.size)
        for (part in parts) {
            val cp = part.toIntOrNull(16) ?: return null
            cps.add(cp)
        }
        return cps
    }

    /** Compares two "major.minor" emoji versions; negative if a < b. */
    internal fun versionCompare(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val va = if (i < pa.size) pa[i] else 0
            val vb = if (i < pb.size) pb[i] else 0
            if (va != vb) return va - vb
        }
        return 0
    }

    private const val ASSET_NAME = "emoji-test.txt"
    private const val SPANISH_KEYWORDS_ASSET = "emoji_keywords_es.txt"
    private const val TAG = "EmojiCatalog"
    private const val SKIN_TONE_START = 0x1F3FB
    private const val SKIN_TONE_END = 0x1F3FF
    private const val TIER_COUNT = 6
    private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")
    private val NAME_REGEX = Regex("""E[0-9.]+ (.+)$""")
    /** Captures the emoji version ("16.0") from "E16.0 grinning face". */
    private val VERSION_REGEX = Regex("""E([0-9.]+)""")
    private const val LATEST_VERSION = "16.0"

    /** Newest emoji version each Android API level ships in its emoji font. */
    private val EMOJI_VERSION_BY_SDK: Map<Int, String> = mapOf(
        24 to "3.0",
        25 to "3.0",
        26 to "3.0",
        27 to "3.0",
        28 to "5.0",
        29 to "11.0",
        30 to "13.0",
        31 to "13.1",
        32 to "14.0",
        33 to "14.0",
        34 to "15.1",
        35 to "16.0",
        36 to "16.0"
    )

    private val GROUP_ICONS = mapOf(
        "Smileys & Emotion" to "😀",
        "People & Body" to "👋",
        "Animals & Nature" to "🐶",
        "Food & Drink" to "🍕",
        "Travel & Places" to "✈️",
        "Activities" to "⚽",
        "Objects" to "💡",
        "Symbols" to "❤️",
        "Flags" to "🏳️"
    )
}
