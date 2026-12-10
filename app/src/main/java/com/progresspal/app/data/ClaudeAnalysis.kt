package com.progresspal.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import java.time.Duration
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Writes the বিশ্লেষণ with Claude (Opus 5.5) directly from the phone. The user's Anthropic API key is typed
 * into the app once and kept only on this phone, encrypted (never in the APK, the repo or the cloud).
 */
object ClaudeAnalysis {
    const val MODEL = "claude-opus-5-5"

    private const val SYSTEM_PROMPT =
        "তুমি একজন আন্তরিক, বন্ধুসুলভ বাংলা কোচ। ব্যবহারকারী একজন ব্যস্ত ডাক্তার (অর্থোপেডিক সার্জারির ছাত্র), মুসলিম — নামাজ, পড়াশোনা, OT, প্রজেক্ট ও টাকার হিসাব এই অ্যাপে রাখেন। " +
            "দেওয়া সংখ্যাগুলো (summary) ভালো করে দেখে বিশ্ববিখ্যাত প্রোডাক্টিভিটি বিশেষজ্ঞ (James Clear, Cal Newport, David Allen, Stephen Covey, Peter Drucker প্রমুখ) ও " +
            "পারসোনাল মানি ম্যানেজমেন্ট বিশেষজ্ঞদের (Morgan Housel, Ramit Sethi, Dave Ramsey, Warren Buffett, Suze Orman প্রমুখ) দৃষ্টিভঙ্গিতে বিশ্লেষণ করো। " +
            "সব লেখা সহজ, প্রাণবন্ত, মানুষের মতো কথ্য বাংলায় ('আপনি' সম্বোধন), ছোট ছোট বাক্যে — যেন একজন কাছের শুভাকাঙ্ক্ষী বন্ধু কথা বলছেন। " +
            "সংখ্যা উল্লেখ করো (বাংলা সংখ্যায়), previous থাকলে আগের সাথে তুলনা করো। কোনো কিছু বানিয়ে বলবে না — যে তথ্য নেই সেটা অনুমান না করে ট্র্যাক করার পরামর্শ দাও। " +
            "score ০–১০০ এর মধ্যে; trend শুধু up, down বা same। strengths, weaknesses, fixes প্রতিটিতে ৩–৫টি পয়েন্ট; tasks ৩–৬টি, বাস্তবসম্মত, ছোট, নির্দিষ্ট সময়সহ (when)। " +
            "expert_view: ২–৪ বাক্যে কোন বিশেষজ্ঞের কোন ধারণা তা নাম দিয়ে বলো। headline: আজকের অবস্থা নিয়ে একটি উষ্ণ বাক্য। closing: ১–২টি উৎসাহের বাক্য। " +
            "দোষারোপ নয়, উৎসাহ দাও। শুধু বাংলা লিখবে (বিশেষজ্ঞদের নাম ও প্রয়োজনীয় ইংরেজি পরিভাষা বাদে)।"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val c = context.applicationContext
        prefs = runCatching {
            val key = MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                c, "claude_secure", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrElse { c.getSharedPreferences("claude_secure_fallback", Context.MODE_PRIVATE) }
    }

    val hasKey: Boolean get() = ::prefs.isInitialized && !prefs.getString("api_key", null).isNullOrBlank()

    fun setKey(key: String?) {
        prefs.edit().apply { if (key.isNullOrBlank()) remove("api_key") else putString("api_key", key.trim()) }.apply()
    }

    private fun str() = mapOf("type" to "string")
    private fun strList() = mapOf("type" to "array", "items" to str())
    private fun section() = mapOf(
        "type" to "object",
        "properties" to mapOf(
            "score" to mapOf("type" to "integer"),
            "trend" to mapOf("type" to "string", "enum" to listOf("up", "down", "same")),
            "trend_text" to str(),
            "strengths" to strList(),
            "weaknesses" to strList(),
            "fixes" to strList(),
            "tasks" to mapOf(
                "type" to "array",
                "items" to mapOf(
                    "type" to "object",
                    "properties" to mapOf("title" to str(), "detail" to str(), "when" to str()),
                    "required" to listOf("title", "detail", "when"),
                    "additionalProperties" to false,
                ),
            ),
            "expert_view" to str(),
        ),
        "required" to listOf("score", "trend", "trend_text", "strengths", "weaknesses", "fixes", "tasks", "expert_view"),
        "additionalProperties" to false,
    )

    private fun schema(): JsonOutputFormat.Schema = JsonOutputFormat.Schema.builder()
        .putAdditionalProperty("type", JsonValue.from("object"))
        .putAdditionalProperty(
            "properties", JsonValue.from(
                mapOf("headline" to str(), "productivity" to section(), "finance" to section(), "closing" to str())
            )
        )
        .putAdditionalProperty("required", JsonValue.from(listOf("headline", "productivity", "finance", "closing")))
        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
        .build()

    /** Which AI the saved key belongs to: Google Gemini (free key from aistudio.google.com, starts with "AIza") or Claude. */
    val isGemini: Boolean get() = ::prefs.isInitialized && !prefs.getString("api_key", null).orEmpty().startsWith("sk-ant-")

    /** Sends the numbers to the AI and returns the analysis JSON text (same shape as AnResult). */
    fun analyse(userJson: String): String {
        val apiKey = prefs.getString("api_key", null) ?: error("no_key")
        return if (apiKey.startsWith("sk-ant-")) claude(apiKey, userJson) else gemini(apiKey, userJson)
    }

    // ---- Google Gemini (free tier) ----
    /** Tried in order: when one is busy (503/500/429), the next free model is used. */
    private val GEMINI_MODELS = listOf("gemini-flash-latest", "gemini-flash-lite-latest")

    private fun gStr() = buildJsonObject { put("type", "STRING") }
    private fun gList() = buildJsonObject { put("type", "ARRAY"); put("items", gStr()) }
    private fun gObj(props: Map<String, kotlinx.serialization.json.JsonObject>) = buildJsonObject {
        put("type", "OBJECT")
        put("properties", kotlinx.serialization.json.JsonObject(props))
        put("required", kotlinx.serialization.json.JsonArray(props.keys.map { kotlinx.serialization.json.JsonPrimitive(it) }))
    }
    private fun gSection() = gObj(linkedMapOf(
        "score" to buildJsonObject { put("type", "INTEGER") },
        "trend" to buildJsonObject { put("type", "STRING"); put("enum", kotlinx.serialization.json.JsonArray(listOf("up", "down", "same").map { kotlinx.serialization.json.JsonPrimitive(it) })) },
        "trend_text" to gStr(),
        "strengths" to gList(),
        "weaknesses" to gList(),
        "fixes" to gList(),
        "tasks" to buildJsonObject { put("type", "ARRAY"); put("items", gObj(linkedMapOf("title" to gStr(), "detail" to gStr(), "when" to gStr()))) },
        "expert_view" to gStr(),
    ))

    private fun gemini(apiKey: String, userJson: String): String {
        val body = buildJsonObject {
            put("systemInstruction", buildJsonObject { put("parts", buildJsonArray { add(buildJsonObject { put("text", SYSTEM_PROMPT) }) }) })
            put("contents", buildJsonArray { add(buildJsonObject { put("role", "user"); put("parts", buildJsonArray { add(buildJsonObject { put("text", userJson) }) }) }) })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
                put("responseSchema", gObj(linkedMapOf("headline" to gStr(), "productivity" to gSection(), "finance" to gSection(), "closing" to gStr())))
            })
        }.toString()
        var last: Exception? = null
        for (attempt in 0 until 4) {
            val model = GEMINI_MODELS[attempt % GEMINI_MODELS.size]
            try {
                return geminiOnce(apiKey, model, body)
            } catch (e: java.io.IOException) {
                last = e
                val m = e.message.orEmpty()
                val busy = m.contains("HTTP 503") || m.contains("HTTP 500") || m.contains("HTTP 429") || e is java.net.SocketTimeoutException
                if (!busy) throw e
                Thread.sleep(if (attempt == 0) 3_000L else 10_000L)
            }
        }
        throw last ?: java.io.IOException("Gemini HTTP 503")
    }

    private fun geminiOnce(apiKey: String, model: String, body: String): String {
        val url = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val con = (url.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 30_000; readTimeout = 180_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = con.responseCode
            val text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw java.io.IOException("Gemini HTTP $code: ${text.take(300)}")
            val root = Json.parseToJsonElement(text).jsonObject
            val out = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }.orEmpty()
            if (out.isBlank()) error("empty_answer")
            return out.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        } finally { con.disconnect() }
    }

    // ---- Short comments (Weekly Goals) ----

    /**
     * Asks the AI for a small JSON answer with string fields [texts] and string-list fields [lists],
     * using [system] as instructions. Works with either key (Gemini or Claude).
     */
    fun askSmall(system: String, user: String, texts: List<String>, lists: List<String>): String {
        val apiKey = prefs.getString("api_key", null) ?: error("no_key")
        if (apiKey.startsWith("sk-ant-")) {
            val props = texts.associateWith { str() } + lists.associateWith { strList() }
            val sc = JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(props))
                .putAdditionalProperty("required", JsonValue.from(texts + lists))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build()
            val client = AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(Duration.ofMinutes(3)).build()
            try {
                val params = MessageCreateParams.builder()
                    .model(MODEL).maxTokens(8000L).system(system)
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).format(JsonOutputFormat.builder().schema(sc).build()).build())
                    .addUserMessage(user).build()
                val msg = client.messages().create(params)
                if (msg.stopReason().orElse(null) == StopReason.REFUSAL) error("refusal")
                val text = msg.content().mapNotNull { b -> b.text().orElse(null)?.text() }.joinToString("")
                if (text.isBlank()) error("empty_answer")
                return text
            } finally { client.close() }
        }
        val gProps = linkedMapOf<String, kotlinx.serialization.json.JsonObject>()
        texts.forEach { gProps[it] = gStr() }
        lists.forEach { gProps[it] = gList() }
        val body = buildJsonObject {
            put("systemInstruction", buildJsonObject { put("parts", buildJsonArray { add(buildJsonObject { put("text", system) }) }) })
            put("contents", buildJsonArray { add(buildJsonObject { put("role", "user"); put("parts", buildJsonArray { add(buildJsonObject { put("text", user) }) }) }) })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
                put("responseSchema", gObj(gProps))
            })
        }.toString()
        var last: Exception? = null
        for (attempt in 0 until 4) {
            try {
                return geminiOnce(apiKey, GEMINI_MODELS[attempt % GEMINI_MODELS.size], body)
            } catch (e: java.io.IOException) {
                last = e
                val m = e.message.orEmpty()
                if (!(m.contains("HTTP 503") || m.contains("HTTP 500") || m.contains("HTTP 429") || e is java.net.SocketTimeoutException)) throw e
                Thread.sleep(if (attempt == 0) 3_000L else 10_000L)
            }
        }
        throw last ?: java.io.IOException("Gemini HTTP 503")
    }

    // ---- Claude ----
    private fun claude(apiKey: String, userJson: String): String {
        val client = AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(Duration.ofMinutes(4)).build()
        try {
            val params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(16000L)
                .system(SYSTEM_PROMPT)
                .outputConfig(
                    OutputConfig.builder()
                        .effort(OutputConfig.Effort.MEDIUM)
                        .format(JsonOutputFormat.builder().schema(schema()).build())
                        .build()
                )
                .addUserMessage(userJson)
                .build()
            val msg = client.messages().create(params)
            if (msg.stopReason().orElse(null) == StopReason.REFUSAL) error("refusal")
            val text = msg.content().mapNotNull { b -> b.text().orElse(null)?.text() }.joinToString("")
            if (text.isBlank()) error("empty_answer")
            return text
        } finally {
            client.close()
        }
    }
}
