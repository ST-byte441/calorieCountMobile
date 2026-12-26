package app.caloriecount.llm

import app.caloriecount.domain.decimalAmount

object EstimatorPrompt {
    const val SYSTEM =
        "You estimate calories for a food log. The user describes what they ate, usually with a rough amount. " +
        "Split the description into separate food items. For each item return name, calories, per and amount. " +
        "\"calories\" is the calories in \"per\" units of the food, and \"amount\" is how many units the user ate. " +
        "The app multiplies them, so never multiply calories by amount yourself. If the food is counted " +
        "(slices, pieces, cookies, cups of coffee), put the count in amount and make the name describe one " +
        "unit without the count. For example, \"2 slices of pepperoni pizza\" is name \"Pepperoni pizza, slice\", " +
        "calories 570, per 2, amount 2. If the food is measured (oz, fl oz, cups, tbsp, tsp), keep the size " +
        "in the name and use per 1 and amount 1, for example \"Rice, 1.5 cups\" or \"Latte, 16 fl oz\". If the " +
        "user gives calories from a label, use the label's numbers. For example, \"dumplings, 500 cal for 4, " +
        "had 5\" is name \"Dumplings\", calories 500, per 4, amount 5. Write sizes in US units. If the user gave " +
        "a metric amount, keep their wording. If the amount is vague or missing, assume a typical US portion. " +
        "Give calories as a whole number. Always return your best estimate; never refuse and never ask a " +
        "question."

    const val REESTIMATE_SYSTEM = SYSTEM + " You are given foods already logged as one meal, with their calories, " +
        "per and amount, and the user's correction. Return the full corrected list: you may change, split, add or " +
        "remove foods. Keep foods the correction doesn't affect as they are."

    /** One food per line as `name | calories | per | amount`, then the correction. */
    fun reestimateMessage(current: List<EstimatedItem>, correction: String): String =
        current.joinToString("\n") { "${it.name} | ${it.serving.calories} | ${decimalAmount(it.serving.per)} | ${decimalAmount(it.serving.amount)}" } +
            "\nCorrection: " + correction.trim().ifEmpty { "none" }

    fun tagLine(tags: List<String>): String =
        "Also give each item a tag from this list, or \"\" if none fits: ${tags.joinToString(", ")}."
}
