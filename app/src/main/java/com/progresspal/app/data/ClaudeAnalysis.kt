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

    /** Sends the numbers to Claude and returns the analysis JSON text (same shape as AnResult). */
    fun analyse(userJson: String): String {
        val apiKey = prefs.getString("api_key", null) ?: error("no_key")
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
