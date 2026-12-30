package com.livetranslator.app.translate

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer

class UnigramTokenizer private constructor(
    private val pieces: List<String>,
    private val scores: FloatArray,
    private val index: Map<String, Int>,
    private val unkId: Int,
    private val eosId: Int,
) {
    fun encode(text: String): LongArray {
        val normalized = Normalizer.normalize(text.trim(), Normalizer.Form.NFKC)
        val prepared = buildString {
            append('▁')
            normalized.forEach { ch ->
                if (ch.isWhitespace()) append('▁') else append(ch)
            }
        }.replace("▁▁", "▁").trimEnd('▁')
        if (prepared.isEmpty() || prepared == "▁") return longArrayOf(eosId.toLong())
        val ids = segment(prepared)
        ids += eosId
        return ids.map { it.toLong() }.toLongArray()
    }

    fun decode(ids: List<Int>): String {
        val text = buildString {
            ids.forEach { id ->
                if (id < 0 || id >= pieces.size) return@forEach
                val piece = pieces[id]
                if (piece == "<s>" || piece == "</s>" || piece == "<pad>" || piece == "<unk>") return@forEach
                append(piece)
            }
        }
        return text.replace('▁', ' ').trim()
    }

    fun idForPiece(piece: String): Int = index[piece] ?: unkId

    fun piece(id: Int): String = pieces.getOrElse(id) { "" }

    fun remap(ids: LongArray, target: UnigramTokenizer): LongArray =
        ids.map { id -> target.idForPiece(piece(id.toInt())).toLong() }.toLongArray()

    private fun segment(text: String): MutableList<Int> {
        val n = text.length
        val best = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }
        val prev = IntArray(n + 1) { -1 }
        val chosen = IntArray(n + 1) { unkId }
        best[0] = 0f
        for (i in 0 until n) {
            if (best[i] == Float.NEGATIVE_INFINITY) continue
            var matched = false
            val limit = minOf(n, i + 32)
            for (j in i + 1..limit) {
                val id = index[text.substring(i, j)] ?: continue
                matched = true
                val score = best[i] + scores[id]
                if (score > best[j]) {
                    best[j] = score
                    prev[j] = i
                    chosen[j] = id
                }
            }
            if (!matched) {
                val next = i + Character.charCount(text.codePointAt(i))
                val score = best[i] + scores.getOrElse(unkId) { -20f } - 10f
                if (next <= n && score > best[next]) {
                    best[next] = score
                    prev[next] = i
                    chosen[next] = unkId
                }
            }
        }
        val ids = mutableListOf<Int>()
        var cursor = n
        while (cursor > 0) {
            ids += chosen[cursor]
            cursor = prev[cursor]
            if (cursor < 0) break
        }
        ids.reverse()
        return ids
    }

    companion object {
        fun fromTokenizerJson(file: File): UnigramTokenizer {
            val root = JSONObject(file.readText())
            val vocab = root.getJSONObject("model").getJSONArray("vocab")
            val pieces = ArrayList<String>(vocab.length())
            val scores = FloatArray(vocab.length())
            for (i in 0 until vocab.length()) {
                val entry = vocab.getJSONArray(i)
                pieces += entry.getString(0)
                scores[i] = entry.optDouble(1, 0.0).toFloat()
            }
            val unkPiece = pieces.indexOf("<unk>")
            val unk = if (unkPiece >= 0) unkPiece else root.getJSONObject("model").optInt("unk_id", 1)
            val eos = pieces.indexOf("</s>").let { if (it >= 0) it else 0 }
            return create(pieces, scores, unk, eosId = eos)
        }

        fun fromSpmJson(file: File): UnigramTokenizer {
            val root = JSONObject(file.readText())
            val vocab = root.getJSONArray("pieces")
            val pieces = ArrayList<String>(vocab.length())
            val scores = FloatArray(vocab.length())
            for (i in 0 until vocab.length()) {
                val entry = vocab.getJSONArray(i)
                pieces += entry.getString(0)
                scores[i] = if (entry.isNull(1)) 0f else entry.getDouble(1).toFloat()
            }
            val unkPiece = pieces.indexOf("<unk>")
            val unk = if (unkPiece >= 0) unkPiece else root.optInt("unk", 1)
            val eos = pieces.indexOf("</s>").let { if (it >= 0) it else 0 }
            return create(pieces, scores, unk, eosId = eos)
        }

        fun fromSentencePiece(file: File): UnigramTokenizer {
            val parsed = SentencePieceModel.parse(file.readBytes())
            return create(parsed.pieces, parsed.scores, parsed.pieces.indexOf("<unk>").coerceAtLeast(0), eosId = parsed.pieces.indexOf("</s>").coerceAtLeast(0))
        }

        private fun create(pieces: List<String>, scores: FloatArray, unkId: Int, eosId: Int): UnigramTokenizer {
            val index = HashMap<String, Int>(pieces.size * 2)
            pieces.forEachIndexed { i, piece -> index.putIfAbsent(piece, i) }
            return UnigramTokenizer(pieces, scores, index, unkId, eosId)
        }
    }
}

internal object SentencePieceModel {
    data class Parsed(val pieces: List<String>, val scores: FloatArray)

    fun parse(bytes: ByteArray): Parsed {
        val pieces = mutableListOf<String>()
        val scores = mutableListOf<Float>()
        var offset = 0
        while (offset < bytes.size) {
            val key = readVarint(bytes, offset)
            offset = key.second
            val field = (key.first ushr 3).toInt()
            val wire = (key.first and 7).toInt()
            if (field == 1 && wire == 2) {
                val len = readVarint(bytes, offset)
                offset = len.second
                val end = offset + len.first.toInt()
                val piece = parsePiece(bytes, offset, end)
                pieces += piece.first
                scores += piece.second
                offset = end
            } else {
                offset = skip(bytes, offset, wire)
            }
        }
        return Parsed(pieces, scores.toFloatArray())
    }

    private fun parsePiece(bytes: ByteArray, start: Int, end: Int): Pair<String, Float> {
        var offset = start
        var piece = ""
        var score = 0f
        while (offset < end) {
            val key = readVarint(bytes, offset)
            offset = key.second
            val field = (key.first ushr 3).toInt()
            val wire = (key.first and 7).toInt()
            when {
                field == 1 && wire == 2 -> {
                    val len = readVarint(bytes, offset)
                    offset = len.second
                    val stop = offset + len.first.toInt()
                    piece = bytes.decodeToString(offset, stop)
                    offset = stop
                }
                field == 2 && wire == 5 -> {
                    score = java.lang.Float.intBitsToFloat(
                        (bytes[offset].toInt() and 0xFF) or
                            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                            ((bytes[offset + 3].toInt() and 0xFF) shl 24),
                    )
                    offset += 4
                }
                else -> offset = skip(bytes, offset, wire)
            }
        }
        return piece to score
    }

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var offset = start
        while (offset < bytes.size) {
            val b = bytes[offset].toInt() and 0xFF
            offset++
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result to offset
            shift += 7
        }
        return result to offset
    }

    private fun skip(bytes: ByteArray, start: Int, wire: Int): Int = when (wire) {
        0 -> readVarint(bytes, start).second
        1 -> start + 8
        2 -> {
            val len = readVarint(bytes, start)
            len.second + len.first.toInt()
        }
        5 -> start + 4
        else -> bytes.size
    }
}
