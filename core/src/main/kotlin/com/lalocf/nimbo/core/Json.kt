package com.lalocf.nimbo.core

/** JSON pequeño y sin dependencias: objetos = LinkedHashMap, listas = ArrayList. */
typealias Obj = MutableMap<String, Any?>
typealias Lista = MutableList<Any?>

fun obj(vararg p: Pair<String, Any?>): Obj = linkedMapOf(*p)
fun lista(xs: Iterable<Any?> = emptyList()): Lista = ArrayList<Any?>().apply { addAll(xs) }

fun Map<String, Any?>.txt(k: String, d: String = ""): String = this[k] as? String ?: d
fun Map<String, Any?>.num(k: String, d: Long = 0): Long = (this[k] as? Number)?.toLong() ?: d
fun Map<String, Any?>.si(k: String, d: Boolean = false): Boolean = this[k] as? Boolean ?: d
@Suppress("UNCHECKED_CAST")
fun Obj.hijo(k: String): Obj = this[k] as? Obj ?: obj().also { this[k] = it }
@Suppress("UNCHECKED_CAST")
fun Obj.hijos(k: String): MutableList<Obj> = this[k] as? MutableList<Obj> ?: ArrayList<Obj>().also { this[k] = it }

object Json {
    fun escribir(v: Any?): String = StringBuilder(256).also { w(it, v) }.toString()

    private fun w(b: StringBuilder, v: Any?) {
        when (v) {
            null -> b.append("null")
            is String -> s(b, v)
            is Double -> if (v.isFinite()) b.append(v) else b.append("null")
            is Float -> if (v.isFinite()) b.append(v) else b.append("null")
            is Number, is Boolean -> b.append(v)
            is Map<*, *> -> {
                b.append('{'); var i = 0
                for ((k, x) in v) { if (i++ > 0) b.append(','); s(b, k.toString()); b.append(':'); w(b, x) }
                b.append('}')
            }
            is Iterable<*> -> {
                b.append('['); var i = 0
                for (x in v) { if (i++ > 0) b.append(','); w(b, x) }
                b.append(']')
            }
            else -> s(b, v.toString())
        }
    }

    private fun s(b: StringBuilder, t: String) {
        b.append('"')
        for (c in t) when {
            c == '"' -> b.append("\\\"")
            c == '\\' -> b.append("\\\\")
            c == '\n' -> b.append("\\n")
            c == '\r' -> b.append("\\r")
            c == '\t' -> b.append("\\t")
            c < ' ' || c == '\u2028' || c == '\u2029' -> b.append(String.format("\\u%04x", c.code))
            else -> b.append(c)
        }
        b.append('"')
    }

    fun leer(t: String): Any? {
        val l = Lector(t); val v = l.valor(0); l.esp()
        if (l.i != t.length) l.mal()
        return v
    }

    @Suppress("UNCHECKED_CAST")
    fun leerObj(t: String): Obj = leer(t) as? Obj ?: throw IllegalArgumentException("Se esperaba un objeto JSON")

    private class Lector(val t: String) {
        var i = 0
        fun mal(): Nothing = throw IllegalArgumentException("JSON inválido en $i")
        fun esp() { while (i < t.length && t[i].let { it == ' ' || it == '\n' || it == '\r' || it == '\t' }) i++ }
        fun valor(n: Int): Any? {
            if (n > 60) mal()
            esp(); if (i >= t.length) mal()
            return when (t[i]) {
                '{' -> {
                    i++; val o = obj(); esp()
                    if (i < t.length && t[i] == '}') { i++; return o }
                    while (true) {
                        esp(); if (i >= t.length || t[i] != '"') mal()
                        val k = cad(); esp(); if (i >= t.length || t[i++] != ':') mal()
                        o[k] = valor(n + 1); esp(); if (i >= t.length) mal()
                        when (t[i++]) { ',' -> {}; '}' -> return o; else -> mal() }
                    }
                    @Suppress("UNREACHABLE_CODE") o
                }
                '[' -> {
                    i++; val a = lista(); esp()
                    if (i < t.length && t[i] == ']') { i++; return a }
                    while (true) {
                        a.add(valor(n + 1)); esp(); if (i >= t.length) mal()
                        when (t[i++]) { ',' -> {}; ']' -> return a; else -> mal() }
                    }
                    @Suppress("UNREACHABLE_CODE") a
                }
                '"' -> cad()
                't' -> pal("true", true); 'f' -> pal("false", false); 'n' -> pal("null", null)
                else -> {
                    val a = i
                    while (i < t.length && (t[i].isDigit() || t[i] in "+-.eE")) i++
                    val x = t.substring(a, i)
                    x.toLongOrNull() ?: x.toDoubleOrNull() ?: mal()
                }
            }
        }
        fun pal(p: String, v: Any?): Any? { if (!t.startsWith(p, i)) mal(); i += p.length; return v }
        fun cad(): String {
            i++; val b = StringBuilder()
            while (true) {
                if (i >= t.length) mal()
                val c = t[i++]
                if (c == '"') return b.toString()
                if (c != '\\') { b.append(c); continue }
                if (i >= t.length) mal()
                when (val e = t[i++]) {
                    'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r')
                    'b' -> b.append('\b'); 'f' -> b.append('\u000c')
                    'u' -> { if (i + 4 > t.length) mal(); b.append(t.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    '"', '\\', '/' -> b.append(e)
                    else -> mal()
                }
            }
        }
    }
}
