package com.xpend.app.ml

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

enum class TxMlClass {
    IGNORE, EXPENSE, INCOME, TRANSFER
}

data class TxMlPrediction(
    val predictedClass: TxMlClass,
    val confidence: Float,
    val ignoreProb: Float,
    val expenseProb: Float,
    val incomeProb: Float,
    val transferProb: Float,
    val normalizedTokens: List<String>
)

@Serializable
data class TxModelPayload(
    val version: Int = 1,
    val classes: List<String>,
    val vocab: Map<String, Int>,
    val idf: List<Double>,
    val weights: List<List<Double>>,
    val biases: List<Double>
)

class TxMlClassifier(modelJsonText: String) {

    private val model: TxModelPayload = json.decodeFromString(modelJsonText)

    fun predict(
        rawMessage: String,
        personalizer: OnDevicePersonalizer? = null
    ): TxMlPrediction {
        val tokens = extractNgrams(normalizeText(rawMessage))
        val tfMap = HashMap<Int, Int>()
        for (tok in tokens) {
            val idx = model.vocab[tok] ?: continue
            tfMap[idx] = (tfMap[idx] ?: 0) + 1
        }

        // Compute sublinear TF-IDF and L2-normalize to match scikit-learn TfidfVectorizer
        val tfidf = HashMap<Int, Double>(tfMap.size)
        var normSq = 0.0
        for ((idx, count) in tfMap) {
            val tf = 1.0 + ln(count.toDouble())
            val valIdf = tf * model.idf[idx]
            tfidf[idx] = valIdf
            normSq += valIdf * valIdf
        }
        val norm = if (normSq > 0.0) sqrt(normSq) else 1.0

        val logits = DoubleArray(4) { c -> model.biases[c] }
        for ((idx, v) in tfidf) {
            val x = v / norm
            for (c in 0 until 4) {
                logits[c] += model.weights[c][idx] * x
            }
        }

        if (personalizer != null) {
            val delta = personalizer.scoreTokens(tokens)
            for (c in 0 until 4) {
                logits[c] += delta[c]
            }
        }

        val probs = softmax(logits)
        var bestIdx = 0
        for (c in 1 until 4) {
            if (probs[c] > probs[bestIdx]) bestIdx = c
        }

        return TxMlPrediction(
            predictedClass = TxMlClass.entries[bestIdx],
            confidence = probs[bestIdx].toFloat(),
            ignoreProb = probs[0].toFloat(),
            expenseProb = probs[1].toFloat(),
            incomeProb = probs[2].toFloat(),
            transferProb = probs[3].toFloat(),
            normalizedTokens = tokens
        )
    }

    private fun softmax(logits: DoubleArray): DoubleArray {
        val maxVal = logits.maxOrNull() ?: 0.0
        val exps = DoubleArray(logits.size) { exp(logits[it] - maxVal) }
        val sum = exps.sum().coerceAtLeast(1e-9)
        return DoubleArray(logits.size) { exps[it] / sum }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val AMT_REGEX = Regex("""(?:rs\.?|inr|₹)\s*[0-9,]+(?:\.[0-9]+)?""", RegexOption.IGNORE_CASE)
        private val NUM_REGEX = Regex("""\b[0-9]{4,}\b""")
        private val TOKEN_REGEX = Regex("""\b[a-z0-9_]{2,}\b""")

        @Volatile
        private var INSTANCE: TxMlClassifier? = null

        fun getInstance(context: Context): TxMlClassifier {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val jsonStr = context.assets.open("xpend_tx_model.json")
                        .bufferedReader()
                        .use { it.readText() }
                    TxMlClassifier(jsonStr).also { INSTANCE = it }
                }
            }
        }

        fun normalizeText(input: String): String {
            var s = input.lowercase()
            s = AMT_REGEX.replace(s, " __amt__ ")
            s = NUM_REGEX.replace(s, " __num__ ")
            return s.replace(Regex("""\s+"""), " ").trim()
        }

        fun extractNgrams(normalized: String): List<String> {
            val words = TOKEN_REGEX.findAll(normalized).map { it.value }.toList()
            val out = ArrayList<String>(words.size * 2)
            for (i in words.indices) {
                out.add(words[i])
                if (i + 1 < words.size) {
                    out.add("${words[i]} ${words[i + 1]}")
                }
            }
            return out
        }
    }
}
