package app.caloriecount.llm

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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

    private fun escape(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun reply(text: String, stop: String = "end_turn") = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(
            """{"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5",
            "content":[{"type":"text","text":"${escape(text)}"}],"stop_reason":"$stop","stop_sequence":null,
            "usage":{"input_tokens":10,"output_tokens":10}}""",
        )

    private fun run(e: CalorieEstimator = estimator()) = runBlocking { e.estimate("pizza and latte") }

    @Test fun sendsModelKeyEffortAndSchema() {
        server.enqueue(reply("""{"items":[{"name":"A","calories":1}]}"""))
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
        assertTrue(body["system"].toString().contains("never ask a question"))
        assertTrue(body["thinking"] == null && body["temperature"] == null)
    }

    @Test fun parsesItems() {
        server.enqueue(
            reply("""{"items":[{"name":"Pepperoni pizza, 2 slices","calories":570},{"name":"Latte, 16 fl oz","calories":190}]}"""),
        )
        assertEquals(
            EstimateResult.Success(
                listOf(EstimatedItem("Pepperoni pizza, 2 slices", 570), EstimatedItem("Latte, 16 fl oz", 190)),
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
        server.enqueue(reply("""{"items":[{"name":"A","calories":1}]}""", stop = "refusal"))
        assertEquals(EstimateResult.Failure(EstimateError.BAD_RESPONSE), run())
    }

    @Test fun cleansValues() {
        server.enqueue(
            reply("""{"items":[{"name":"  Toast ","calories":-5},{"name":"","calories":100},{"name":"Feast","calories":50000}]}"""),
        )
        assertEquals(
            EstimateResult.Success(listOf(EstimatedItem("Toast", 0), EstimatedItem("Feast", 20000))),
            run(),
        )
    }

    @Test fun serverDownIsNetwork() {
        val e = estimator()
        server.shutdown()
        assertEquals(EstimateResult.Failure(EstimateError.NETWORK), run(e))
    }
}
