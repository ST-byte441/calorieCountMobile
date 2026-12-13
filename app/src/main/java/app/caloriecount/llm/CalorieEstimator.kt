package app.caloriecount.llm

data class EstimatedItem(val name: String, val calories: Int)

enum class EstimateError { NO_KEY, AUTH, RATE_LIMITED, NETWORK, SERVER, BAD_RESPONSE }

sealed interface EstimateResult {
    data class Success(val items: List<EstimatedItem>) : EstimateResult
    data class Failure(val error: EstimateError) : EstimateResult
}

interface CalorieEstimator {
    suspend fun estimate(description: String): EstimateResult
}
