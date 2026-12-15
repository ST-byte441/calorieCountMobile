package app.caloriecount.llm

/** What to tell the owner when an estimate or re-estimate fails. */
fun errorCopy(e: EstimateError): String = when (e) {
    EstimateError.NO_KEY -> "Add your Anthropic API key in Settings to use AI estimates."
    EstimateError.AUTH -> "Your API key was rejected. Check it in Settings."
    EstimateError.NETWORK -> "Couldn't reach the AI service. Check your connection or enter calories yourself."
    EstimateError.RATE_LIMITED -> "The AI service is busy. Try again in a moment."
    EstimateError.SERVER, EstimateError.BAD_RESPONSE -> "Couldn't get an estimate. Try rephrasing or enter calories yourself."
}
