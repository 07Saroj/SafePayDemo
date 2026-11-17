package com.example.safepaydemo.model

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.LongBuffer
import kotlin.math.exp

/**
 * Loads the quantized DistilBERT ONNX model plus its HuggingFace tokenizer and exposes
 * a single call: [predict] (text -> fraud probability in 0.0..1.0).
 *
 * Pipeline:  text -> HuggingFaceTokenizer(tokenizer.json) -> input_ids + attention_mask
 *            (int64, [1, maxLength]) -> ONNX Runtime -> raw logit -> sigmoid.
 *
 * Create it with [FraudClassifier.load] on a background thread (it copies the model out of
 * the APK and builds the ONNX session, which takes a moment). [load] throws an
 * [IllegalStateException] with a readable message if anything is missing or broken.
 */
class FraudClassifier private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val tokenizer: HuggingFaceTokenizer,
    private val maxLength: Int,
    private val hasAttentionMask: Boolean,
    private val hasTokenTypeIds: Boolean,
) : AutoCloseable {

    @Volatile
    private var isClosed = false

    /**
     * Returns the fraud probability (0.0..1.0) for [text]. Blank text scores 0.
     * Thread-safe; calls are serialized.
     */
    @Synchronized
    fun predict(text: String): Float {
        if (isClosed) return 0f
        val clean = text.trim()
        if (clean.isEmpty()) return 0f

        val encoding = tokenizer.encode(clean)
        val inputIds = fit(encoding.ids, PAD_TOKEN_ID)
        val attentionMask = fit(encoding.attentionMask, 0L)
        val shape = longArrayOf(1L, maxLength.toLong())

        val tensors = ArrayList<OnnxTensor>(3)
        fun tensorOf(data: LongArray): OnnxTensor =
            OnnxTensor.createTensor(env, LongBuffer.wrap(data), shape).also { tensors.add(it) }

        try {
            val inputs = LinkedHashMap<String, OnnxTensor>()
            inputs[INPUT_IDS] = tensorOf(inputIds)
            if (hasAttentionMask) {
                inputs[ATTENTION_MASK] = tensorOf(attentionMask)
            }
            if (hasTokenTypeIds) {
                // DistilBERT normally has no token_type_ids; supply zeros if this export does.
                inputs[TOKEN_TYPE_IDS] = tensorOf(LongArray(maxLength))
            }

            val t0 = SystemClock.elapsedRealtimeNanos()
            val logit = session.run(inputs).use { result -> extractLogit(result[0].value) }
            val inferMs = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0
            val prob = sigmoid(logit)
            Log.i(
                "SafePayBench",
                String.format(
                    java.util.Locale.US,
                    "ONNX_INFER | latency_ms=%.2f | words=%d | prob=%.4f",
                    inferMs,
                    clean.split(Regex("\\s+")).size,
                    prob,
                ),
            )
            return prob
        } finally {
            tensors.forEach { it.close() }
        }
    }

    @Synchronized
    override fun close() {
        if (isClosed) return
        isClosed = true
        runCatching { tokenizer.close() }
        runCatching { session.close() }
    }

    /** Pads (with [fill]) or truncates [source] to exactly [maxLength] entries. */
    private fun fit(source: LongArray, fill: Long): LongArray {
        if (source.size == maxLength) return source
        val out = LongArray(maxLength) { fill }
        System.arraycopy(source, 0, out, 0, minOf(source.size, maxLength))
        return out
    }

    /**
     * The model is specified to output one raw logit ([1,1] or [1]). To be forgiving we also
     * accept a two-class output [1,2] (logit of class 1 minus class 0, whose sigmoid equals the
     * softmax probability of class 1).
     */
    private fun extractLogit(value: Any?): Float {
        val flat: FloatArray = when (value) {
            is FloatArray -> value
            is Array<*> -> (value.firstOrNull() as? FloatArray)
                ?: error("Unexpected model output layout: ${value.javaClass.simpleName}")
            is Float -> floatArrayOf(value)
            else -> error("Unexpected model output type: ${value?.javaClass?.name}")
        }
        return when (flat.size) {
            0 -> error("Model returned an empty output")
            1 -> flat[0]
            else -> flat[1] - flat[0]
        }
    }

    private fun sigmoid(x: Float): Float = 1f / (1f + exp(-x))

    companion object {
        private const val TAG = "FraudClassifier"

        const val MODEL_ASSET = "Text_Model2/BERT_model_quantized.onnx"
        const val TOKENIZER_ASSET = "Text_Model2/tokenizer (2).json"
        const val TOKENIZER_CONFIG_ASSET = "Text_Model2/tokenizer_config (2).json"

        private const val DEFAULT_MAX_LENGTH = 128
        private const val PAD_TOKEN_ID = 0L // [PAD] is id 0 for BERT-family vocabularies

        private const val INPUT_IDS = "input_ids"
        private const val ATTENTION_MASK = "attention_mask"
        private const val TOKEN_TYPE_IDS = "token_type_ids"

        // Real files are far larger than this; bundled placeholders are tiny.
        private const val MIN_MODEL_BYTES = 100_000L
        private const val MIN_TOKENIZER_BYTES = 10_000L

        /**
         * Loads everything needed for inference. Blocking and heavy: call from a background
         * thread. Throws [IllegalStateException] with a user-readable message on failure.
         */
        fun load(context: Context): FraudClassifier {
            val app = context.applicationContext

            // Disable DJL telemetry/network calls for strict offline on-device inference.
            System.setProperty("ai.djl.offline", "true")
            System.setProperty("OPT_OUT_TRACKING", "true")

            val tLoadStart = SystemClock.elapsedRealtimeNanos()

            try {
                val modelFile = materializeAsset(app, MODEL_ASSET, MIN_MODEL_BYTES)
                val tokenizerFile = materializeAsset(app, TOKENIZER_ASSET, MIN_TOKENIZER_BYTES)

                val env = OrtEnvironment.getEnvironment()
                val session = OrtSession.SessionOptions().use { options ->
                    options.setIntraOpNumThreads(2)
                    env.createSession(modelFile.absolutePath, options)
                }

                try {
                    val inputNames = session.inputNames
                    check(INPUT_IDS in inputNames) {
                        "The model has no \"$INPUT_IDS\" input (found: $inputNames)."
                    }

                    val maxLength = resolveMaxLength(app, session)
                    Log.i(TAG, "Model inputs=$inputNames maxLength=$maxLength")

                    val tokenizer = createTokenizer(tokenizerFile, maxLength)
                    val classifier = FraudClassifier(
                        env = env,
                        session = session,
                        tokenizer = tokenizer,
                        maxLength = maxLength,
                        hasAttentionMask = ATTENTION_MASK in inputNames,
                        hasTokenTypeIds = TOKEN_TYPE_IDS in inputNames,
                    )
                    val loadMs = (SystemClock.elapsedRealtimeNanos() - tLoadStart) / 1_000_000.0
                    Log.i("SafePayBench", String.format(java.util.Locale.US, "ONNX_LOAD | load_ms=%.2f | maxLength=%d", loadMs, maxLength))
                    return classifier
                } catch (t: Throwable) {
                    session.close()
                    throw t
                }
            } catch (e: IllegalStateException) {
                throw e
            } catch (t: Throwable) {
                // Includes ai.onnxruntime.OrtException, UnsatisfiedLinkError from the native
                // tokenizer library, and DJL's EngineException.
                throw IllegalStateException(getErrorMessage(t), t)
            }
        }

        private fun getErrorMessage(t: Throwable): String = t.message ?: t.javaClass.simpleName

        private fun createTokenizer(tokenizerFile: File, maxLength: Int): HuggingFaceTokenizer {
            val options = mapOf(
                "addSpecialTokens" to "true",
                "truncation" to "true",
                "padding" to "MAX_LENGTH",
                "maxLength" to maxLength.toString(),
                "modelMaxLength" to maxLength.toString(),
            )
            return tokenizerFile.inputStream().use { input ->
                HuggingFaceTokenizer.newInstance(input, options)
            }
        }

        /**
         * Sequence length: the model's own fixed input length wins, then max_length /
         * model_max_length from tokenizer_config.json, then 128.
         */
        private fun resolveMaxLength(context: Context, session: OrtSession): Int {
            val fromModel = (session.inputInfo[INPUT_IDS]?.info as? TensorInfo)
                ?.shape
                ?.getOrNull(1)
                ?.takeIf { it > 0 }
                ?.toInt()
            if (fromModel != null) return fromModel

            val fromConfig = runCatching {
                context.assets.open(TOKENIZER_CONFIG_ASSET).bufferedReader().use { reader ->
                    val json = JSONObject(reader.readText())
                    json.optInt("max_length", json.optInt("model_max_length", -1))
                }
            }.getOrNull()?.takeIf { it in 1..4096 }

            return fromConfig ?: DEFAULT_MAX_LENGTH
        }

        /**
         * Copies an asset into the app's private files dir (ONNX Runtime and the tokenizer load
         * from real files) and refuses to continue if the file is obviously a placeholder.
         */
        private fun materializeAsset(context: Context, name: String, minBytes: Long): File {
            val target = File(context.filesDir, name)
            val assetLength = assetLengthOrUnknown(context, name)

            if (!target.exists() || assetLength < 0 || target.length() != assetLength) {
                val input = try {
                    context.assets.open(name)
                } catch (e: IOException) {
                    throw IllegalStateException(
                        "\"$name\" is missing from app/src/main/assets/. Copy your exported file there and rebuild.",
                        e,
                    )
                }
                target.parentFile?.mkdirs()
                val tmp = File(context.filesDir, "$name.tmp")
                tmp.parentFile?.mkdirs()
                input.use { src -> tmp.outputStream().use { dst -> src.copyTo(dst) } }
                target.delete()
                if (!tmp.renameTo(target)) {
                    throw IllegalStateException("Could not write \"$name\" to internal storage.")
                }
            }

            if (target.length() < minBytes) {
                throw IllegalStateException(
                    "\"$name\" is still the placeholder file. Copy your real exported file into app/src/main/assets/ and rebuild.",
                )
            }
            return target
        }

        private fun assetLengthOrUnknown(context: Context, name: String): Long = try {
            context.assets.openFd(name).use { it.length }
        } catch (_: IOException) {
            -1L // compressed or missing asset: fall back to always re-copying
        }
    }
}