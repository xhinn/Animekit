package com.animekit.app.sumber

import kotlin.math.pow

/**
 * Pembuka JavaScript yang dipadatkan (Dean Edwards Packer) — port dari
 * keiyoushi.lib.jsunpacker (JsUnpacker + Unbaser) di aniyomi-extensions.
 * Dipakai StreamWish (dan pengekstrak lain) untuk membaca alamat video
 * dari skrip `eval(function(p,a,c,k,e,d){...})`.
 */
object JsUnpacker {

    private val packedRegex by lazy {
        Regex("""eval\(function\(p,a,c,k,e,[rd]?""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    }

    private val packedExtractRegex by lazy {
        Regex("""\}\s*\('(.*)',\s*(\d+),\s*(\d+),\s*'(.*?)'\.split\('\|'\)""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    }

    private val unpackReplaceRegex by lazy {
        Regex("""\b\w+\b""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    }

    fun detect(scriptBlock: String): Boolean = scriptBlock.contains(packedRegex)

    fun unpack(scriptBlock: String): Sequence<String> = if (!detect(scriptBlock)) {
        emptySequence()
    } else {
        unpacking(scriptBlock)
    }

    fun unpackAndCombine(scriptBlock: String): String? {
        val unpacked = unpack(scriptBlock)
        return unpacked.joinToString(" ").takeIf(String::isNotBlank)
    }

    private fun unpacking(scriptBlock: String): Sequence<String> {
        val unpacked = packedExtractRegex.findAll(scriptBlock).mapNotNull { result ->
            val payload = result.groups[1]?.value
            val symtab = result.groups[4]?.value?.split('|')
            val radix = result.groups[2]?.value?.toIntOrNull() ?: 10
            val count = result.groups[3]?.value?.toIntOrNull()
            val unbaser = Unbaser(radix)

            if (payload == null || symtab == null || count == null || symtab.size != count) {
                null
            } else {
                payload.replace(unpackReplaceRegex) { match ->
                    val word = match.value
                    val unbased = symtab.getOrNull(unbaser.unbase(word)) ?: ""
                    unbased.ifEmpty { word }
                }
            }
        }
        return unpacked
    }
}

internal data class Unbaser(
    private val base: Int
) {
    private val selector: Int = when {
        base > 62 -> 95
        base > 54 -> 62
        base > 52 -> 54
        else -> 52
    }

    private val dict by lazy {
        if (base in 2..36) {
            null
        } else {
            ALPHABET[selector]?.let { str -> str.indices.associateBy { str[it] } }
        }
    }

    fun unbase(value: String): Int = if (base in 2..36) {
        value.toIntOrNull(base) ?: 0
    } else {
        var returnVal = 0
        val valArray = value.toCharArray().reversed()
        for (i in valArray.indices) {
            val cipher = valArray[i]
            returnVal += (base.toFloat().pow(i) * (dict?.get(cipher) ?: 0)).toInt()
        }
        returnVal
    }

    companion object {
        private val ALPHABET = mapOf(
            52 to "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOP",
            54 to "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQR",
            62 to "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ",
            95 to " !\"#$%&\\'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~"
        )
    }
}
