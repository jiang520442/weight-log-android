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

    private fun post(urlText: String, payload: JSONObject, readTimeoutSeconds: Int = timeoutSeconds): JSONObject {
        val url = try {
            URL(urlText)
        } catch (e: Exception) {
            throw AiError("接口地址不对：${e.message ?: urlText}")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutSeconds * 1000
            readTimeout = readTimeoutSeconds * 1000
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

    /** 构建请求体（纯函数，便于单测核对参数）。disableThinking 与 deepThinking 互斥。 */
    fun buildChatPayload(
        messages: JSONArray,
        jsonMode: Boolean,
        maxTokens: Int,
        temperature: Double,
        disableThinking: Boolean,
        deepThinking: Boolean = false,
    ): JSONObject {
        val payload = JSONObject()
        payload.put("model", model)
        payload.put("messages", messages)
        payload.put("temperature", temperature)
        payload.put("max_tokens", maxTokens)
        if (jsonMode) payload.put("response_format", JSONObject().put("type", "json_object"))
        when {
            disableThinking -> payload.put("thinking", JSONObject().put("type", "disabled"))
            deepThinking -> payload.put("thinking", JSONObject().put("type", "enabled"))
        }
        return payload
    }

    private fun isDeepSeekProvider(): Boolean =
        baseUrl.contains("deepseek", ignoreCase = true)

    fun chat(
        messages: JSONArray,
        jsonMode: Boolean = false,
        maxTokens: Int = 800,
        temperature: Double = 0.2,
        disableThinking: Boolean = false,
        deepThinking: Boolean = false,
    ): String {
        // thinking 字段是 DeepSeek 扩展参数，其他兼容接口不传以免报未知参数；
        // 非 DeepSeek 开启深度思考时只放大 token 预算与读取超时，由模型自身默认策略推理。
        val isDs = isDeepSeekProvider()
        val payload = buildChatPayload(
            messages = messages,
            jsonMode = jsonMode,
            maxTokens = maxTokens,
            temperature = temperature,
            disableThinking = disableThinking && isDs,
            deepThinking = deepThinking && isDs,
        )
        val readTimeout = if (deepThinking) maxOf(timeoutSeconds, 120) else timeoutSeconds
        val response = post(endpoint(), payload, readTimeout)
        return contentOf(response)
    }

    fun ping(): String = chat(
        JSONArray().put(JSONObject().put("role", "user").put("content", "回一个字：好")),
        maxTokens = 16,
        disableThinking = isDeepSeekProvider(),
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

        val baseUserText = "识别这张照片里的食物，输出格式：" +
            "{\"dishes\":[{\"name\":\"菜名\",\"kcal\":整数,\"portion\":\"一份大概是什么量\"}]}" +
            "。最多 6 条，没有食物就返回 {\"dishes\":[]}。"

        fun buildMessages(extraHint: String): JSONArray {
            val userText = if (extraHint.isEmpty()) baseUserText else "$baseUserText\n$extraHint"
            val userContent = JSONArray()
                .put(JSONObject().put("type", "text").put("text", userText))
                .put(
                    JSONObject().put("type", "image_url").put(
                        "image_url",
                        JSONObject().put("url", "data:image/$mime;base64,$encoded").put("detail", "low")
                    )
                )
            return JSONArray()
                .put(
                    JSONObject().put("role", "system").put(
                        "content",
                        "你是饮食记录助手。看照片识别食物，只输出一个 JSON 对象，不要 Markdown 代码块、不要思考过程、不要任何解释文字。" +
                            "只列看得清的食物；看不清或不确定的宁可不列。热量按常见一人份估算（整数千卡），不猜克数。"
                    )
                )
                .put(JSONObject().put("role", "user").put("content", userContent))
        }

        // 第一次：jsonMode + 1600 token（给推理模型留思考余量）
        try {
            val reply = chat(buildMessages(""), jsonMode = true, maxTokens = 1200, temperature = 0.1, disableThinking = isDeepSeekProvider())
            return DishJsonParser.parse(reply)
        } catch (e: AiError) {
            // 网络、鉴权、额度等非格式类错误直接抛出，不做无意义重试
            if (!shouldRetryJson(e)) throw e
        }

        // 第二次降级重试：关闭 response_format（兼容不支持或在该参数下表现差的模型），纯提示词强约束 + 2048 token
        try {
            val retry = chat(
                buildMessages("请务必只输出纯 JSON 文本（首字符是 {，尾字符是 }），不要任何多余内容，例如：{\"dishes\":[{\"name\":\"米饭\",\"kcal\":174,\"portion\":\"一碗\"}]}"),
                jsonMode = false,
                maxTokens = 1600,
                temperature = 0.1,
                disableThinking = isDeepSeekProvider(),
            )
            return DishJsonParser.parse(retry)
        } catch (e: AiError) {
            throw e
        }
    }

    private fun shouldRetryJson(e: AiError): Boolean {
        val m = e.message ?: return false
        if (m.startsWith("模型没按 JSON") || m.contains("返回格式不对") || m.contains("返回为空")) return true
        // 接口不支持 response_format 时的 4xx 参数错误也降级重试
        if (m.startsWith("服务返回 4") && ("response_format" in m || "json_object" in m || "json mode" in m.lowercase())) return true
        return false
    }

    /** 把本地算好的数字交给模型，让它说人话；不许它自己编数据。 */
    fun advice(facts: JSONObject, localRules: JSONArray, deepThinking: Boolean = false): String {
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
        return chat(
            messages,
            maxTokens = if (deepThinking) 2500 else 800,
            disableThinking = isDeepSeekProvider() && !deepThinking,
            deepThinking = deepThinking,
        )
    }
}
