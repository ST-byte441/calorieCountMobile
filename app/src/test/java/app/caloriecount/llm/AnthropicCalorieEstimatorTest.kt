package app.caloriecount.llm

import app.caloriecount.domain.Serving
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AnthropicCalorieEstimatorTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().apply { start() } }
    @After fun tearDown() { try { server.shutdown() } catch (_: Exception) {} }

    private fun estimator(key: String? = "test-key") = AnthropicCalorieEstimator(
        apiKey = { key },
        baseUrl = server.url("/").toString(),
        maxRetries = 0,
    )

    private fun escape(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

    private fun reply(text: String, stop: String = "end_turn") = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(
            """{"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5",
            "content":[{"type":"text","text":"${escape(text)}"}],"stop_reason":"$stop","stop_sequence":null,
            "usage":{"input_tokens":10,"output_tokens":10}}""",
        )

    private fun run(e: CalorieEstimator = estimator()) = runBlocking { e.estimate("pizza and latte") }

    @Test fun sendsModelKeyEffortAndSchema() {
        server.enqueue(reply("""{"items":[{"name":"A","calories":1,"per":1,"amount":1}]}"""))
        run()
        val req = server.takeRequest()
        assertEquals("/v1/messages", req.path)
        assertEquals("test-key", req.getHeader("x-api-key"))
        assertEquals(null, req.getHeader("Authorization"))
        assertTrue(!req.getHeader("anthropic-version").isNullOrBlank())
        val body = Json.parseToJsonElement(req.body.readUtf8()).jsonObject
        assertEquals("claude-haiku-5-5", body["model"]!!.jsonPrimitive.content)
        val oc = body["output_config"]!!.jsonObject
        assertEquals("low", oc["effort"]!!.jsonPrimitive.content)
        assertEquals("json_schema", oc["format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        val item = oc["format"]!!.jsonObject["schema"]!!.jsonObject["properties"]!!.jsonObject["items"]!!.jsonObject["items"]!!.jsonObject
        val fields = setOf("name", "calories", "per", "amount")
        assertEquals(fields, item["required"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet())
        assertEquals(fields, item["properties"]!!.jsonObject.keys)
        assertTrue(body["system"].toString().contains("never ask a question"))
        assertTrue(body["thinking"] == null && body["temperature"] == null)
    }

    @Test fun parsesItems() {
        server.enqueue(
            reply("""{"items":[{"name":"Pepperoni pizza, slice","calories":570,"per":2,"amount":2},{"name":"Latte, 16 fl oz","calories":190,"per":1,"amount":1.0}]}"""),
        )
        assertEquals(
            EstimateResult.Success(
                listOf(EstimatedItem("Pepperoni pizza, slice", Serving(570, 2.0, 2.0)), EstimatedItem("Latte, 16 fl oz", 190)),
            ),
            run(),
        )
    }

    @Test fun noKeySendsNothing() {
        assertEquals(EstimateResult.Failure(EstimateError.NO_KEY), run(estimator(null)))
        assertEquals(0, server.requestCount)
    }

    @Test fun status401IsAuth() = status(401, EstimateError.AUTH)
    @Test fun status429IsRateLimited() = status(429, EstimateError.RATE_LIMITED)
    @Test fun status500IsServer() = status(500, EstimateError.SERVER)

    private fun status(code: Int, error: EstimateError) {
        server.enqueue(
            MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json")
                .setBody("""{"type":"error","error":{"type":"x","message":"m"}}"""),
        )
        assertEquals(EstimateResult.Failure(error), run())
    }

    @Test fun nonJsonTextIsBadResponse() {
        server.enqueue(reply("sorry, no"))
        assertEquals(EstimateResult.Failure(EstimateError.BAD_RESPONSE), run())
    }

    @Test fun nonMessageJsonBodyIsBadResponse() {
        server.enqueue(MockResponse().setHeader("Content-Type", "text/html").setBody("<html>login</html>"))
        assertEquals(EstimateResult.Failure(EstimateError.BAD_RESPONSE), run())
    }

    @Test fun emptyItemsIsBadResponse() {
        server.enqueue(reply("""{"items":[]}"""))
        assertEquals(EstimateResult.Failure(EstimateError.BAD_RESPONSE), run())
    }

    @Test fun refusalIsBadResponse() {
        server.enqueue(reply("""{"items":[{"name":"A","calories":1,"per":1,"amount":1}]}""", stop = "refusal"))
        assertEquals(EstimateResult.Failure(EstimateError.BAD_RESPONSE), run())
    }

    @Test fun cleansValues() {
        server.enqueue(
            reply("""{"items":[{"name":"  Toast ","calories":-5,"per":1,"amount":1},{"name":"","calories":100,"per":1,"amount":1},
                {"name":"Feast","calories":50000,"per":1,"amount":1},{"name":"Eggs","calories":70,"per":0,"amount":5},
                {"name":"Rolls","calories":90,"per":1,"amount":-2},{"name":"Nuts","calories":160,"per":1,"amount":1.255},
                {"name":"Rice","calories":1,"per":1,"amount":1e9}]}"""),
        )
        assertEquals(
            EstimateResult.Success(
                listOf(
                    EstimatedItem("Toast", 0), EstimatedItem("Feast", 20000), EstimatedItem("Eggs", 70), EstimatedItem("Rolls", 90),
                    EstimatedItem("Nuts", Serving(160, 1.0, 1.26)), EstimatedItem("Rice", 1),
                ),
            ),
            run(),
        )
    }

    @Test fun missingAmountIsBadResponse() {
        server.enqueue(reply("""{"items":[{"name":"A","calories":1,"per":1}]}"""))
        assertEquals(EstimateResult.Failure(EstimateError.BAD_RESPONSE), run())
    }

    @Test fun serverDownIsNetwork() {
        val e = estimator()
        server.shutdown()
        assertEquals(EstimateResult.Failure(EstimateError.NETWORK), run(e))
    }

    private fun runWithTags(tags: List<String>) = runBlocking { estimator().estimate("latte", tags) }

    private fun firstItem(body: String) = Json.parseToJsonElement(body).jsonObject["output_config"]!!.jsonObject["format"]!!
        .jsonObject["schema"]!!.jsonObject["properties"]!!.jsonObject["items"]!!.jsonObject["items"]!!.jsonObject

    @Test fun requestListsTagsInSchemaAndPrompt() {
        server.enqueue(reply("""{"items":[{"name":"A","calories":1,"per":1,"amount":1,"tag":""}]}"""))
        runWithTags(listOf("Drink", "Coffee"))
        val body = server.takeRequest().body.readUtf8()
        val item = firstItem(body)
        assertTrue(item["required"]!!.jsonArray.map { it.jsonPrimitive.content }.contains("tag"))
        val tag = item["properties"]!!.jsonObject["tag"]!!.jsonObject
        assertEquals(listOf("Drink", "Coffee", ""), tag["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
        val system = Json.parseToJsonElement(body).jsonObject["system"].toString()
        assertTrue(system.contains("Also give each item a tag from this list, or \\\"\\\" if none fits: Drink, Coffee."))
    }

    @Test fun tagMatchedIgnoringCase() {
        server.enqueue(reply("""{"items":[{"name":"Latte","calories":190,"per":1,"amount":1,"tag":"drink"}]}"""))
        val r = runWithTags(listOf("Drink", "Coffee")) as EstimateResult.Success
        assertEquals("Drink", r.items.single().tag)
    }

    @Test fun unknownTagIsNull() {
        server.enqueue(
            reply("""{"items":[{"name":"A","calories":1,"per":1,"amount":1,"tag":"Dessert"},{"name":"B","calories":1,"per":1,"amount":1,"tag":""}]}"""),
        )
        val r = runWithTags(listOf("Drink")) as EstimateResult.Success
        assertEquals(listOf<String?>(null, null), r.items.map { it.tag })
    }

    @Test fun noTagsMeansNoTagField() {
        server.enqueue(reply("""{"items":[{"name":"A","calories":1,"per":1,"amount":1}]}"""))
        run()
        val body = server.takeRequest().body.readUtf8()
        val item = firstItem(body)
        assertEquals(setOf("name", "calories", "per", "amount"), item["properties"]!!.jsonObject.keys)
        assertTrue(!body.contains("Also give each item a tag"))
    }
    @Test fun reestimateSendsCurrentFoodsAndCorrection() {
        server.enqueue(reply("""{"items":[{"name":"A","calories":1,"per":1,"amount":1,"tag":""}]}"""))
        runBlocking {
            estimator().reestimate(
                listOf(EstimatedItem("Pepperoni pizza, slice", Serving(570, 2.0, 3.0)), EstimatedItem("Latte, 16 fl oz", 190)),
                "it was a small latte", listOf("Drink"),
            )
        }
        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val system = body["system"].toString()
        assertTrue(system.contains("never ask a question"))
        assertTrue(system.contains("Return the full corrected list: you may change, split, add or remove foods."))
        assertTrue(system.contains("Also give each item a tag from this list"))
        val user = body["messages"]!!.jsonArray.single().jsonObject["content"].toString()
        assertTrue(user, user.contains("Pepperoni pizza, slice | 570 | 2 | 3\\nLatte, 16 fl oz | 190 | 1 | 1\\nCorrection: it was a small latte"))
        assertTrue(firstItem(body.toString())["properties"]!!.jsonObject.keys.contains("tag"))

        server.enqueue(reply("""{"items":[{"name":"A","calories":1,"per":1,"amount":1}]}"""))
        runBlocking { estimator().reestimate(listOf(EstimatedItem("Toast", 100)), "  ", emptyList()) }
        val second = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertTrue(second["messages"].toString().contains("Toast | 100 | 1 | 1\\nCorrection: none"))
    }

    @Test fun reestimateParsesSplitItems() {
        server.enqueue(
            reply("""{"items":[{"name":"Burger","calories":550,"per":1,"amount":1,"tag":"meal"},{"name":"Fries, medium","calories":320,"per":1,"amount":1,"tag":""}]}"""),
        )
        val r = runBlocking { estimator().reestimate(listOf(EstimatedItem("Burger and fries", 900)), "split them", listOf("Meal")) }
        assertEquals(
            EstimateResult.Success(listOf(EstimatedItem("Burger", Serving(550), "Meal"), EstimatedItem("Fries, medium", 320))),
            r,
        )
        server.enqueue(reply("""{"items":[]}"""))
        assertEquals(
            EstimateResult.Failure(EstimateError.BAD_RESPONSE),
            runBlocking { estimator().reestimate(listOf(EstimatedItem("A", 1)), "", emptyList()) },
        )
    }

    /** The AI gets decimals, and a food it leaves alone keeps its exact third. */
    @Test fun reestimateKeepsFractions() {
        val chicken = EstimatedItem("Spicy chicken", Serving(1060, 1.0, 1.0 / 3))
        val pie = EstimatedItem("Pie", Serving(900, 1.0 / 132, 1.5))
        server.enqueue(
            reply("""{"items":[{"name":"Spicy chicken","calories":1060,"per":1,"amount":0.3333},{"name":"Pie","calories":900,"per":0.007576,"amount":1.5},
                {"name":"Rice","calories":200,"per":1,"amount":0.666}]}"""),
        )
        val r = runBlocking { estimator().reestimate(listOf(chicken, pie), "add rice", emptyList()) }
        val sent = server.takeRequest().body.readUtf8()
        assertTrue(sent, sent.contains("Spicy chicken | 1060 | 1 | 0.333333\\nPie | 900 | 0.007576 | 1.5\\n"))
        assertEquals(EstimateResult.Success(listOf(chicken, pie, EstimatedItem("Rice", Serving(200, 1.0, 0.67)))), r)
    }
}
