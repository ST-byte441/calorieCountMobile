package app.caloriecount.llm

import app.caloriecount.domain.MAX_CALORIES
import app.caloriecount.domain.Serving
import app.caloriecount.domain.roundAmount
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import java.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

class AnthropicCalorieEstimator(
    private val apiKey: () -> String?,
    private val baseUrl: String = LlmConfig.BASE_URL,
    private val maxRetries: Int = 2,
    private val timeout: Duration = Duration.ofSeconds(30),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : CalorieEstimator {

    @Serializable
    private data class Reply(val items: List<Item>)

    @Serializable
    private data class Item(val name: String, val calories: Int, val per: Double, val amount: Double, val tag: String? = null)

    private val json = Json { ignoreUnknownKeys = true }
    private var cached: Pair<String, AnthropicClient>? = null

    @Synchronized
    private fun clientFor(key: String): AnthropicClient {
        cached?.let { if (it.first == key) return it.second }
        val client = AnthropicOkHttpClient.builder()
            .putHeader("X-Api-Key", key)
            .baseUrl(baseUrl)
            .maxRetries(maxRetries)
            .timeout(timeout)
            .build()
        cached = key to client
        return client
    }

    override suspend fun estimate(description: String, tags: List<String>): EstimateResult =
        send(EstimatorPrompt.SYSTEM, description, tags)

    override suspend fun reestimate(current: List<EstimatedItem>, correction: String, tags: List<String>): EstimateResult =
        send(EstimatorPrompt.REESTIMATE_SYSTEM, EstimatorPrompt.reestimateMessage(current, correction), tags, current.map { it.serving })

    private suspend fun send(system: String, userMessage: String, tags: List<String>, sent: List<Serving> = emptyList()): EstimateResult {
        val key = apiKey()?.takeIf { it.isNotBlank() }
            ?: return EstimateResult.Failure(EstimateError.NO_KEY)
        return withContext(io) {
            try {
                val params = MessageCreateParams.builder()
                    .model(LlmConfig.MODEL)
                    .maxTokens(LlmConfig.MAX_TOKENS)
                    .system(if (tags.isEmpty()) system else system + " " + EstimatorPrompt.tagLine(tags))
                    .addUserMessage(userMessage)
                    .outputConfig(
                        OutputConfig.builder()
                            .effort(OutputConfig.Effort.LOW)
                            .format(JsonOutputFormat.builder().schema(schema(tags)).build())
                            .build(),
                    )
                    .build()
                val message = clientFor(key).messages().create(params)
                if (message.stopReason().orElse(null) == StopReason.REFUSAL) {
                    return@withContext bad()
                }
                val text = message.content().firstNotNullOfOrNull { it.text().orElse(null) }?.text()
                    ?: return@withContext bad()
                parse(text, tags, sent)
            } catch (e: UnauthorizedException) {
                EstimateResult.Failure(EstimateError.AUTH)
            } catch (e: PermissionDeniedException) {
                EstimateResult.Failure(EstimateError.AUTH)
            } catch (e: RateLimitException) {
                EstimateResult.Failure(EstimateError.RATE_LIMITED)
            } catch (e: AnthropicIoException) {
                EstimateResult.Failure(EstimateError.NETWORK)
            } catch (e: AnthropicServiceException) {
                EstimateResult.Failure(EstimateError.SERVER)
            } catch (e: AnthropicException) {
                bad()
            }
        }
    }

    private fun bad() = EstimateResult.Failure(EstimateError.BAD_RESPONSE)

    private fun parse(text: String, tags: List<String>, sent: List<Serving>): EstimateResult {
        val reply = try {
            json.decodeFromString<Reply>(text)
        } catch (e: Exception) {
            return bad()
        }
        val items = reply.items
            .map { EstimatedItem(it.name.trim(), serving(it, sent), tags.firstOrNull { t -> t.equals(it.tag?.trim(), ignoreCase = true) }) }
            .filter { it.name.isNotBlank() }
        return if (items.isEmpty()) bad() else EstimateResult.Success(items)
    }

    /** A per or amount that can't be used makes the item one unit; the user still reviews it before saving. */
    private fun serving(item: Item, sent: List<Serving>): Serving {
        val calories = item.calories.coerceIn(0, MAX_CALORIES)
        val per = exactAmount(item.per, sent.map { it.per })
        val amount = exactAmount(item.amount, sent.map { it.amount })
        val usable = listOf(per, amount).all { it > 0 && it <= 99999.99 }
        return if (usable) Serving(calories, per, amount) else Serving(calories)
    }

    /** The AI sees 1/3 as 0.333333, so an amount it repeats goes back to the one that was sent. */
    private fun exactAmount(value: Double, sent: List<Double>): Double =
        sent.minByOrNull { abs(it - value) }?.takeIf { abs(it - value) < 1e-4 } ?: roundAmount(value)

    private fun schema(tags: List<String>): JsonOutputFormat.Schema {
        val fields = mutableMapOf<String, Any>(
            "name" to mapOf("type" to "string"),
            "calories" to mapOf("type" to "integer"),
            "per" to mapOf("type" to "number"),
            "amount" to mapOf("type" to "number"),
        )
        if (tags.isNotEmpty()) fields["tag"] = mapOf("type" to "string", "enum" to tags + "")
        val item = mapOf(
            "type" to "object",
            "properties" to fields,
            "required" to fields.keys.toList(),
            "additionalProperties" to false,
        )
        val root = mapOf(
            "type" to "object",
            "properties" to mapOf("items" to mapOf("type" to "array", "items" to item)),
            "required" to listOf("items"),
            "additionalProperties" to false,
        )
        return JsonOutputFormat.Schema.builder().putAllAdditionalProperties(
            root.mapValues { JsonValue.from(it.value) },
        ).build()
    }
}
