package com.tambapps.pokemon.alakastats.recorder

/** kana and kanji, e.g. ジョルノ: not what's misread from latin letters */
internal fun isJapanese(c: Char) = c in '぀'..'ヿ' || c in '一'..'鿿' || c in 'ｦ'..'ﾟ'

/** Whether a text read as Japanese has a Japanese name in it: a single character may be a misread dash or letter */
internal fun hasJapaneseName(text: String) = text.count { isJapanese(it) && it != 'ー' } >= 2

/**
 * How close two names read are. The characters Vision takes for each other are the same here: it misses a dakuten, reads
 * a small kana as a big one, or a kana as the kanji looking like it, e.g. セーシユ for ゼーシュ or 三ダーシュ for ミダーシュ
 */
internal fun nameSimilarity(a: String, b: String) = similarity(comparable(a), comparable(b))

/** What gives each Japanese name of a text the spelling it's read with the most in the [texts], e.g. ミダーシュ for 三ダーシユ */
internal fun japaneseSpellings(texts: Collection<String>): (String) -> String {
    val counts = texts.flatMap { text -> JAPANESE.findAll(text).map { inKatakana(it.value) } }.groupingBy { it }.eachCount()
    val spellings = counts.entries.groupBy { comparable(it.key) }.mapValues { (_, same) -> same.maxBy { it.value }.key }
    return { text -> JAPANESE.replace(text) { spellings[comparable(it.value)] ?: it.value } }
}

private val JAPANESE = Regex("""[\u3041-\u30FF\u4E00-\u9FFF]{2,}""")

/** a name all in katakana but for kanji looking like some has these katakana */
private fun inKatakana(name: String): String {
    val katakana = name.map { c -> if (c in KANJI) lookalikes.getValue(c) else c }
    return if (katakana.all { it in 'ァ'..'ヿ' }) katakana.joinToString("") else name
}

private const val KANJI = "三二一力口工夕八"

private fun comparable(name: String): String {
    if (name.none(::isJapanese)) return name
    return name.filter { it.isLetterOrDigit() }.map { lookalikes[it] ?: it }.joinToString("")
}

private val lookalikes: Map<Char, Char> = listOf(
    "ガギグゲゴザジズゼゾダヂヅデドバビブベボパピプペポヴ" to "カキクケコサシスセソタチツテトハヒフヘホハヒフヘホウ",
    "がぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽ" to "かきくけこさしすせそたちつてとはひふへほはひふへほ",
    "ァィゥェォッャュョ" to "アイウエオツヤユヨ",
    "ぁぃぅぇぉっゃゅょ" to "あいうえおつやゆよ",
    KANJI to "ミニーカロエタハ",
).flatMap { (read, same) -> read.toList().zip(same.toList()) }.toMap()
