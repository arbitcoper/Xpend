package com.xpend.app.ml

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.sqrt

class OnDevicePersonalizer(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("xpend_ml_personalizer", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val weights: MutableMap<String, FloatArray> = loadWeights()

    private fun loadWeights(): MutableMap<String, FloatArray> {
        val raw = prefs.getString("weights_json", null) ?: return HashMap()
        return runCatching {
            val map = json.decodeFromString<Map<String, List<Float>>>(raw)
            map.mapValuesTo(HashMap()) { (_, list) ->
                FloatArray(4) { i -> list.getOrElse(i) { 0f } }
            }
        }.getOrDefault(HashMap())
    }

    @Synchronized
    fun scoreTokens(tokens: List<String>): DoubleArray {
        val out = DoubleArray(4)
        if (tokens.isEmpty() || weights.isEmpty()) return out
        val norm = sqrt(tokens.size.toDouble()).coerceAtLeast(1.0)
        for (tok in tokens) {
            val w = weights[tok] ?: continue
            for (c in 0 until 4) {
                out[c] += w[c] / norm
            }
        }
        return out
    }

    @Synchronized
    fun learn(rawMessage: String, targetClass: TxMlClass, stepSize: Float = 0.4f) {
        if (rawMessage.isBlank()) return
        val tokens = TxMlClassifier.extractNgrams(TxMlClassifier.normalizeText(rawMessage)).distinct()
        if (tokens.isEmpty()) return

        val targetIdx = targetClass.ordinal
        for (tok in tokens) {
            val arr = weights.getOrPut(tok) { FloatArray(4) }
            for (c in 0 until 4) {
                if (c == targetIdx) {
                    arr[c] = (arr[c] + stepSize).coerceIn(-2.5f, 2.5f)
                } else {
                    arr[c] = (arr[c] - stepSize * 0.35f).coerceIn(-2.5f, 2.5f)
                }
            }
        }

        // Keep map bounded to top 1,500 most-recent tokens
        if (weights.size > 1500) {
            val keysToDrop = weights.keys.take(weights.size - 1200)
            keysToDrop.forEach { weights.remove(it) }
        }

        val serializable = weights.mapValues { it.value.toList() }
        prefs.edit()
            .putString("weights_json", json.encodeToString(serializable))
            .putInt("feedback_count", getFeedbackCount() + 1)
            .apply()
    }

    fun getFeedbackCount(): Int = prefs.getInt("feedback_count", 0)

    @Synchronized
    fun reset() {
        weights.clear()
        prefs.edit().clear().apply()
    }
}
