package com.usediver.push

/**
 * The little JSON this library writes: objects of strings and string lists.
 * Written by hand rather than through a library, so the package brings no
 * JSON dependency into an app that already has one of its own.
 */
internal object Json {
    fun obj(vararg fields: Pair<String, Any?>): String =
        fields.joinToString(",", "{", "}") { (name, value) -> "${string(name)}:${value(value)}" }

    private fun value(v: Any?): String = when (v) {
        null -> "null"
        is String -> string(v)
        is List<*> -> v.joinToString(",", "[", "]") { value(it) }
        is Map<*, *> -> v.entries.joinToString(",", "{", "}") { (k, item) -> "${string(k.toString())}:${value(item)}" }
        else -> throw IllegalArgumentException("Not a JSON value: $v")
    }

    private fun string(s: String): String = buildString(s.length + 2) {
        append('"')
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }
}
