package com.ruipangpang.weightlog.ai

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/** 调用失败时抛这个，调用方负责降级。文案与桌面版 ai.py 一致。 */
class AiError(message: String) : Exception(message)

data class Dish(val name: String, val kcal: Int, val portion: String)

/**
 * OpenAI 兼容的模型客户端（只依赖 HttpURLConnection，不引第三方网络库）。
 * base_url / model / key 三样在「AI 设置」里填，任何兼容服务都能用。
 */
class AiClient(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
    private val timeoutSeconds: Int,
) {
    private fun endpoint(): String {
        val normalized = baseUrl.trim()
            .replace('：', ':').replace('／', '/').replace('、', '/')
            .replace('．', '.').replace('。', '.').replace(" ", "")
        val base = normalized.trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    private fun post(urlText: String, payload: JSONObject): JSONObject {
        val url = try {
            URL(urlText)
        } catch (e: Exception) {
            throw AiError("接口地址不对：${e.message ?: urlText}")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutSeconds * 1000
            readTimeout = timeoutSeconds * 1000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val detail = text.take(300)
                throw AiError("服务返回 $code：$detail")
            }
            return try {
                JSONObject(text)
            } catch (_: Exception) {
                throw AiError("返回的不是 JSON，可能不是兼容接口")
            }
        } catch (e: AiError) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw AiError("请求超时")
        } catch (e: IOException) {
            throw AiError("连不上服务：${e.message ?: e.javaClass.simpleName}")
        } catch (e: Exception) {
            throw AiError("连不上服务：${e.message ?: e.javaClass.simpleName}")
        } finally {
            conn.disconnect()
        }
    }

    private fun contentOf(response: JSONObject): String {
        val choices = response.optJSONArray("choices")
        val message = choices?.optJSONObject(0)?.optJSONObject("message")
        if (choices == null || message == null || !message.has("content")) {
            throw AiError("返回格式不对，缺少 choices[0].message.content")
        }
        val raw = message.opt("content")
        val content = when (raw) {
            is JSONArray -> buildString {
                for (i in 0 until raw.length()) {
                    val part = raw.optJSONObject(i) ?: continue
                    append(part.optString("text", ""))
                }
            }
            null, JSONObject.NULL -> ""
            else -> raw.toString()
        }
        return content.trim()
    }

    /** 模型爱把 JSON 包在 ``` 里或者前后加废话，这里都剥掉。 */
    private fun jsonOf(text: String): JSONObject {
        var cleaned = text.trim()
        cleaned = Regex("^```(?:json)?\\s*|\\s*```$", RegexOption.MULTILINE).replace(cleaned, "").trim()
        try {
            return JSONObject(cleaned)
        } catch (_: Exception) {
            // 继续尝试抠出花括号里的内容
        }
        val match = Regex("\\{.*\\}", RegexOption.DOT_MATCHES_ALL).find(cleaned)
        if (match != null) {
            try {
                return JSONObject(match.value)
            } catch (_: Exception) {
            }
        }
        throw AiError("模型没按 JSON 回话")
    }

    fun chat(messages: JSONArray, jsonMode: Boolean = false, maxTokens: Int = 800): String {
        val payload = JSONObject()
        payload.put("model", model)
        payload.put("messages", messages)
        payload.put("temperature", 0.2)
        payload.put("max_tokens", maxTokens)
        if (jsonMode) payload.put("response_format", JSONObject().put("type", "json_object"))

        val response = post(endpoint(), payload)
        return contentOf(response)
    }

    fun ping(): String = chat(
        JSONArray().put(JSONObject().put("role", "user").put("content", "回一个字：好")),
        maxTokens = 8,
    )

    /** 认菜。返回 [{name, kcal, portion}]，只认看得清的，不猜份量克数。 */
    fun recognize(imageFile: File): List<Dish> {
        if (!imageFile.exists()) throw AiError("照片文件找不到了，可能被移动或删除")

        val raw = imageFile.readBytes()
        if (raw.size > 32 * 1024 * 1024) throw AiError("照片超过 32MB，先压缩一下")

        val suffix = imageFile.extension.lowercase()
        val mime = mapOf(
            "jpg" to "jpeg", "jpeg" to "jpeg", "png" to "png", "webp" to "webp", "gif" to "gif",
        )[suffix] ?: "jpeg"
        val encoded = Base64.encodeToString(raw, Base64.NO_WRAP)

        val userContent = JSONArray()
            .put(
                JSONObject().put("type", "text").put(
                    "text",
                    "识别这张照片里的食物，输出格式：" +
                        "{\"dishes\":[{\"name\":\"菜名\",\"kcal\":整数,\"portion\":\"一份大概是什么量\"}]}" +
                        "。最多 6 条，没有食物就返回空数组。"
                )
            )
            .put(
                JSONObject().put("type", "image_url").put(
                    "image_url",
                    JSONObject().put("url", "data:image/$mime;base64,$encoded").put("detail", "low")
                )
            )

        val messages = JSONArray()
            .put(
                JSONObject().put("role", "system").put(
                    "content",
                    "你是饮食记录助手。看照片识别食物，只输出 JSON，不要解释、不要寒暄。" +
                        "只列看得清的食物；看不清或不确定的宁可不列。" +
                        "热量按常见一人份估算，不猜克数。"
                )
            )
            .put(JSONObject().put("role", "user").put("content", userContent))

        val data = jsonOf(chat(messages, jsonMode = true, maxTokens = 600))
        val dishes = data.optJSONArray("dishes") ?: JSONArray()

        val clean = ArrayList<Dish>()
        for (i in 0 until minOf(dishes.length(), 6)) {
            val item = dishes.optJSONObject(i) ?: continue
            val name = item.optString("name", "").trim()
            if (name.isEmpty()) continue
            val rawKcal = item.optDouble("kcal", 0.0).takeUnless { it.isNaN() } ?: 0.0
            val kcal = Math.round(rawKcal).toInt().coerceIn(0, 3000)
            clean.add(Dish(name = name, kcal = kcal, portion = item.optString("portion", "").trim()))
        }
        if (clean.isEmpty()) throw AiError("没认出食物，换张更清楚的图，或者手动填")
        return clean
    }

    /** 把本地算好的数字交给模型，让它说人话；不许它自己编数据。 */
    fun advice(facts: JSONObject, localRules: JSONArray): String {
        val messages = JSONArray()
            .put(
                JSONObject().put("role", "system").put(
                    "content",
                    "你是减脂教练，只能依据用户给的数据说话，不许编造数据、不许提研究文献。" +
                        "禁止医疗诊断、禁止建议每日摄入低于基础代谢、禁止提到任何药物或补剂。" +
                        "用中文说，3 到 5 条，每条一句话结论加一句话依据，总字数不超过 220 字。" +
                        "如果数据不足以下结论，就直说数据不够。"
                )
            )
            .put(
                JSONObject().put("role", "user").put(
                    "content",
                    "我的数据（JSON）：\n" +
                        facts.toString(2) +
                        "\n本地规则算出的结论：\n" +
                        localRules.toString(2) +
                        "\n请给建议。"
                )
            )
        return chat(messages, maxTokens = 600)
    }
}
