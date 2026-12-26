package com.example.domain

import kotlin.math.abs

/**
 * Pure domain logic for Avenzo Smart Weight Progression.
 *
 * Keeps original saved program prescriptions, historical actual performance,
 * and next-session suggested weights strictly separate.
 */
object WeightProgressionEngine {

    /**
     * Generates a stable, normalized identity key for an exercise when no explicit key exists yet.
     * Existing exercises keep their original key even when renamed.
     */
    fun normalizeKey(name: String): String = name.trim().lowercase()

    fun stableKeyFor(explicitKey: String?, exerciseName: String): String {
        val cleaned = explicitKey?.trim().orEmpty()
        return if (cleaned.isNotEmpty()) cleaned else normalizeKey(exerciseName)
    }

    /**
     * Computes suggested weights for the next session from an eligible completed session's
     * actual completed weights (ordered by set index).
     *
     * Exact rule for standard exercises:
     * - Let w0 = Set 1 actual completed weight.
     * - Let maxLater = maximum actual completed weight among Sets 2..N.
     * - If maxLater > w0: suggest maxLater for every set
     *   (e.g., 50/54/54 -> 54/54/54, 50/52/55 -> 55/55/55).
     * - Otherwise (w0 >= maxLater or only 1 set): preserve each set's individual actual weight
     *   (e.g., 57/54/54 -> 57/54/54, 60/55/57 -> 60/55/57, 45/45/45 -> 45/45/45).
     *
     * Special cases:
     * - Empty / invalid weights: returns emptyList() so caller falls back to prescription.
     * - Bodyweight exercises (all actual weights == 0.0): preserves 0.0 without inventing external load.
     * - Dropsets: never promote a later stage weight to earlier stages; preserve stage weights individually.
     * - Different set counts: matches available positions; extra sets carry forward the last valid suggestion.
     */
    fun computeSuggestedWeights(
        completedWeights: List<Double>,
        isDropset: Boolean = false,
        targetSetCount: Int? = null
    ): List<Double> {
        val validWeights = completedWeights
            .filter { !it.isNaN() && !it.isInfinite() && it >= 0.0 }
        if (validWeights.isEmpty()) return emptyList()

        // Bodyweight exercises: never invent external weight
        val isBodyweightOnly = validWeights.all { abs(it) < 1e-6 }
        val baseSuggestions = when {
            isBodyweightOnly -> List(validWeights.size) { 0.0 }
            isDropset -> validWeights
            validWeights.size == 1 -> validWeights
            else -> {
                val firstSetWeight = validWeights.first()
                val maxLaterWeight = validWeights.drop(1).maxOrNull() ?: firstSetWeight
                if (maxLaterWeight > firstSetWeight + 1e-6) {
                    List(validWeights.size) { maxLaterWeight }
                } else {
                    validWeights
                }
            }
        }

        if (targetSetCount == null || targetSetCount <= 0) {
            return baseSuggestions
        }

        if (targetSetCount <= baseSuggestions.size) {
            return baseSuggestions.take(targetSetCount)
        }

        val lastValid = baseSuggestions.last()
        return buildList(targetSetCount) {
            addAll(baseSuggestions)
            repeat(targetSetCount - baseSuggestions.size) {
                add(lastValid)
            }
        }
    }

    /**
     * Resolves a suggested starting weight for a specific set position.
     * Returns null when no valid suggestion exists so the caller keeps the prescription or fallback.
     */
    fun suggestWeightForSetIndex(
        previous: PreviousPerformance?,
        setIndex: Int,
        isDropset: Boolean
    ): Double? {
        if (previous == null) return null
        if (previous.isDropset != isDropset) return null
        val suggested = previous.suggestedWeights
        if (suggested.isEmpty()) return null
        return if (setIndex in suggested.indices) {
            suggested[setIndex]
        } else {
            suggested.last()
        }
    }

    /**
     * Computes suggested weights for a target set list from an optional [PreviousPerformance],
     * falling back to each set's planned weight when no compatible suggestion exists.
     */
    fun resolveInitialWeightsForSets(
        previous: PreviousPerformance?,
        targetSetCount: Int,
        isDropset: Boolean,
        fallbackWeights: List<Double>
    ): List<Double> {
        if (targetSetCount <= 0) return emptyList()
        if (previous == null || previous.isDropset != isDropset || previous.suggestedWeights.isEmpty()) {
            return (0 until targetSetCount).map { idx ->
                fallbackWeights.getOrNull(idx) ?: fallbackWeights.lastOrNull() ?: 0.0
            }
        }
        val expanded = computeSuggestedWeights(
            completedWeights = previous.actualWeights.ifEmpty { previous.suggestedWeights },
            isDropset = isDropset,
            targetSetCount = targetSetCount
        )
        return (0 until targetSetCount).map { idx ->
            expanded.getOrNull(idx)
                ?: fallbackWeights.getOrNull(idx)
                ?: fallbackWeights.lastOrNull()
                ?: 0.0
        }
    }

    /**
     * Formats suggested weights cleanly for subtle UI display (e.g., "54 / 54 / 54 kg").
     */
    fun formatSuggestedSummary(suggestedWeights: List<Double>, weightUnit: String): String {
        if (suggestedWeights.isEmpty()) return ""
        val formatted = suggestedWeights.map { Formatters.formatWeightNumber(it) }
        return if (formatted.distinct().size == 1) {
            "${formatted.first()} $weightUnit × ${formatted.size}"
        } else {
            "${formatted.joinToString("/")} $weightUnit"
        }
    }
}
