package com.ruipangpang.weightlog

import com.ruipangpang.weightlog.ai.AiError
import com.ruipangpang.weightlog.ai.DishJsonParser
import com.ruipangpang.weightlog.ai.AiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DishJsonParserTest {

    @Test
    fun standardObject() {
        val list = DishJsonParser.parse("""{"dishes":[{"name":"米饭","kcal":174,"portion":"一碗"}]}""")
        assertEquals(1, list.size)
        assertEquals("米饭", list[0].name)
        assertEquals(174, list[0].kcal)
    }

    @Test
    fun markdownFenceProseAndTrailingComma() {
        val raw = """
            好的，我识别到以下食物：
            ```json
            {"dishes":[{"name":"番茄炒蛋","kcal":180,"portion":"一盘",},],}
            ```
            希望对你有帮助！
        """.trimIndent()
        val list = DishJsonParser.parse(raw)
        assertEquals(1, list.size)
        assertEquals("番茄炒蛋", list[0].name)
    }

    @Test
    fun thinkBlockWithExampleBracesIsIgnored() {
        val raw = """
            <think>用户要格式 {"dishes":[{"name":"思考里的假菜","kcal":999}]} 我需要识别盘子里的食物...</think>
            {"dishes":[{"name":"红烧肉","kcal":350,"portion":"一份"}]}
        """.trimIndent()
        val list = DishJsonParser.parse(raw)
        assertEquals("红烧肉", list[0].name)
        assertTrue(list.none { it.name.contains("假菜") })
    }

    @Test
    fun topLevelJsonArray() {
        val raw = """[{"name":"牛奶","kcal":120,"portion":"一盒"},{"name":"鸡蛋","kcal":70}]"""
        val list = DishJsonParser.parse(raw)
        assertEquals(2, list.size)
        assertEquals(70, list[1].kcal)
    }

    @Test
    fun alternativeWrapperKeysAndNestedData() {
        assertEquals("A", DishJsonParser.parse("""{"foods":[{"name":"A","kcal":10}]}""")[0].name)
        assertEquals("B", DishJsonParser.parse("""{"data":{"dishes":[{"name":"B","kcal":20}]}}""")[0].name)
        assertEquals("C", DishJsonParser.parse("""{"items":[{"name":"C","kcal":30}]}""")[0].name)
    }

    @Test
    fun chineseKeysAndStringKcal() {
        val raw = """{"菜品":[{"菜名":"小炒肉","热量":"约 280 kcal","份量":"半份"}]}"""
        val list = DishJsonParser.parse(raw)
        assertEquals(1, list.size)
        assertEquals("小炒肉", list[0].name)
        assertEquals(280, list[0].kcal)
        assertEquals("半份", list[0].portion)
    }

    @Test
    fun truncatedOuterJsonSalvagesCompleteItems() {
        val raw = """
            以下是识别结果：
            {"dishes":[{"name":"鸡腿","kcal":210,"portion":"一个"},{"name":"西兰花","kcal":45,"portion":"一份"},{"name":"面包
        """.trimIndent()
        val list = DishJsonParser.parse(raw)
        assertEquals(2, list.size)
        assertEquals("鸡腿", list[0].name)
        assertEquals("西兰花", list[1].name)
    }

    @Test
    fun bracesInsideQuotedNamesIgnoredByScanner() {
        val raw = """{"dishes":[{"name":"饭团{特制}","kcal":200}],"other":{"x":1}}"""
        val list = DishJsonParser.parse(raw)
        assertEquals("饭团{特制}", list[0].name)
    }

    @Test
    fun singleDishObjectAccepted() {
        val list = DishJsonParser.parse("""{"name":"苹果","kcal":95,"portion":"一个"}""")
        assertEquals(1, list.size)
        assertEquals("苹果", list[0].name)
    }

    @Test
    fun validEmptyDishesThrowsNoFoodMessage() {
        try {
            DishJsonParser.parse("""{"dishes":[]}""")
            fail("should throw")
        } catch (e: AiError) {
            assertTrue(e.message!!.contains("没认出食物"))
            assertTrue(!e.message!!.startsWith("模型没按 JSON"))
        }
    }

    @Test
    fun nonJsonRefusalThrowsParseErrorWithPreview() {
        try {
            DishJsonParser.parse("抱歉，这张照片太暗了，我没办法识别里面有什么。")
            fail("should throw")
        } catch (e: AiError) {
            assertTrue(e.message!!.startsWith("模型没按 JSON 回话"))
            assertTrue(e.message!!.contains("抱歉"))
        }
    }

    @Test
    fun chatPayloadIncludesThinkingDisabledWhenRequested() {
        val client = AiClient("https://api.deepseek.com", "deepseek-flash", "dummy", 30)
        val msgs = org.json.JSONArray().put(org.json.JSONObject().put("role", "user").put("content", "hi"))
        val withOff = client.buildChatPayload(msgs, jsonMode = true, maxTokens = 1200, temperature = 0.1, disableThinking = true)
        assertEquals("disabled", withOff.getJSONObject("thinking").getString("type"))
        assertEquals("json_object", withOff.getJSONObject("response_format").getString("type"))
        val normal = client.buildChatPayload(msgs, jsonMode = true, maxTokens = 1200, temperature = 0.1, disableThinking = false)
        assertTrue(!normal.has("thinking"))
        val deep = client.buildChatPayload(msgs, jsonMode = false, maxTokens = 2500, temperature = 0.2, disableThinking = false, deepThinking = true)
        assertEquals("enabled", deep.getJSONObject("thinking").getString("type"))
    }
}
