package com.mindgrid.engine.core

/**
 * Tiny text codec for saved game states: `key=value;key=value`. Values must not contain ';' or '='.
 * Kept dependency-free so engines stay pure Kotlin.
 */
object Codec {
    fun encode(fields: Map<String, String>): String = fields.entries.joinToString(";") { "${it.key}=${it.value}" }

    fun decode(data: String): Map<String, String> = data.split(';').mapNotNull {
        val i = it.indexOf('=')
        if (i <= 0) null else it.substring(0, i) to it.substring(i + 1)
    }.toMap()

    fun ints(values: IntArray): String = values.joinToString(".")

    fun ints(text: String?): IntArray? {
        if (text == null) return null
        if (text.isEmpty()) return IntArray(0)
        val parts = text.split('.')
        val out = IntArray(parts.size)
        for (i in parts.indices) out[i] = parts[i].toIntOrNull() ?: return null
        return out
    }

    fun bools(values: BooleanArray): String = buildString(values.size) { values.forEach { append(if (it) '1' else '0') } }

    fun bools(text: String?, size: Int): BooleanArray? {
        if (text == null || text.length != size) return null
        return BooleanArray(size) { text[it] == '1' }
    }

    /** A list of int lists, e.g. paths: `count#list|list|...`, ints separated by '.'. Empty lists are kept. */
    fun intLists(lists: List<IntArray>): String = "${lists.size}#" + lists.joinToString("|") { ints(it) }

    fun intLists(text: String?): List<IntArray>? {
        if (text == null) return null
        val hash = text.indexOf('#')
        if (hash < 0) return null
        val count = text.substring(0, hash).toIntOrNull() ?: return null
        if (count == 0) return emptyList()
        val parts = text.substring(hash + 1).split('|')
        if (parts.size != count) return null
        return parts.map { ints(it) ?: return null }
    }
}
