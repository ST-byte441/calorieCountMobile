package app.caloriecount.llm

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
    private data class Item(val name: String, val calories: Int)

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

    override suspend fun estimate(description: String): EstimateResult {
        val key = apiKey()?.takeIf { it.isNotBlank() }
            ?: return EstimateResult.Failure(EstimateError.NO_KEY)
        return withContext(io) {
            try {
                val params = MessageCreateParams.builder()
                    .model(LlmConfig.MODEL)
                    .maxTokens(LlmConfig.MAX_TOKENS)
                    .system(EstimatorPrompt.SYSTEM)
                    .addUserMessage(description)
                    .outputConfig(
                        OutputConfig.builder()
                            .effort(OutputConfig.Effort.LOW)
                            .format(JsonOutputFormat.builder().schema(schema()).build())
                            .build(),
                    )
                    .build()
                val message = clientFor(key).messages().create(params)
                if (message.stopReason().orElse(null) == StopReason.REFUSAL) {
                    return@withContext bad()
                }
                val text = message.content().firstNotNullOfOrNull { it.text().orElse(null) }?.text()
                    ?: return@withContext bad()
                parse(text)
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

    private fun parse(text: String): EstimateResult {
        val reply = try {
            json.decodeFromString<Reply>(text)
        } catch (e: Exception) {
            return bad()
        }
        val items = reply.items
            .map { EstimatedItem(it.name.trim(), it.calories.coerceIn(0, 20000)) }
            .filter { it.name.isNotBlank() }
        return if (items.isEmpty()) bad() else EstimateResult.Success(items)
    }

    private fun schema(): JsonOutputFormat.Schema {
        val item = mapOf(
            "type" to "object",
            "properties" to mapOf(
                "name" to mapOf("type" to "string"),
                "calories" to mapOf("type" to "integer"),
            ),
            "required" to listOf("name", "calories"),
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
