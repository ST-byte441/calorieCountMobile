package app.caloriecount.llm

import app.caloriecount.domain.Serving

data class EstimatedItem(val name: String, val serving: Serving, val tag: String? = null) {
    constructor(name: String, calories: Int) : this(name, Serving(calories))
}

enum class EstimateError { NO_KEY, AUTH, RATE_LIMITED, NETWORK, SERVER, BAD_RESPONSE }

sealed interface EstimateResult {
    data class Success(val items: List<EstimatedItem>) : EstimateResult
    data class Failure(val error: EstimateError) : EstimateResult
}

interface CalorieEstimator {
    suspend fun estimate(description: String, tags: List<String> = emptyList()): EstimateResult

    /** Corrects foods already logged together, as [estimate] would: the result is the full new list. */
    suspend fun reestimate(current: List<EstimatedItem>, correction: String, tags: List<String>): EstimateResult
}
