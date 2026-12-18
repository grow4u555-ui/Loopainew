package com.example.solver

import com.example.ai.GeminiBoardAnalysisResult
import com.example.model.ActionLogEntry
import com.example.model.CurtainSection
import com.example.model.GameBoardState
import com.example.model.LearnedRuleSet
import com.example.model.MoveCandidate
import com.example.model.NormalizedPoint
import kotlin.math.hypot

class GameStateManager {

    var currentState: GameBoardState? = null
        private set

    var previousCurtainCount: Int? = null
        private set

    var learnedRules: LearnedRuleSet = LearnedRuleSet()
        private set

    private val failedPointsOnCurrentBoard = mutableListOf<NormalizedPoint>()
    private val logs = mutableListOf<ActionLogEntry>()
    private var logSeq = 1L

    fun resetForNewSession() {
        currentState = null
        previousCurtainCount = null
        failedPointsOnCurrentBoard.clear()
    }

    fun resetLearnedRules() {
        learnedRules = LearnedRuleSet()
        appendLog("Rules Reset", "Cleared learned mechanic observations for fresh investigation.")
    }

    fun mergeLocalAndAiState(
        local: GameBoardState,
        ai: GeminiBoardAnalysisResult?
    ): Pair<GameBoardState, Boolean> {
        val merged = if (ai == null) {
            local
        } else {
            val mergedCurtains = if (ai.coveredCurtainCount != local.coveredCurtainCount) {
                (0 until maxOf(local.curtains.size, ai.coveredCurtainCount)).map { idx ->
                    val existing = local.curtains.getOrNull(idx)
                    val covered = idx < ai.coveredCurtainCount
                    CurtainSection(
                        id = existing?.id ?: "curtain_$idx",
                        bounds = existing?.bounds ?: com.example.model.NormalizedRect(0.06f, 0.13f, 0.94f, 0.36f),
                        isCovered = covered,
                        isAnimatingReveal = ai.isCurtainAnimating
                    )
                }
            } else {
                local.curtains.map { it.copy(isAnimatingReveal = it.isAnimatingReveal || ai.isCurtainAnimating) }
            }

            // Preserve deeper queue tiles from local CV while enriching front accessible tiles & buses from Gemini
            val deeperTiles = local.visibleTiles.filter { !it.isAccessible }
            val mergedTiles = if (ai.accessibleTiles.isNotEmpty()) {
                ai.accessibleTiles + deeperTiles
            } else {
                local.visibleTiles
            }

            local.copy(
                levelNumber = ai.levelNumber ?: local.levelNumber,
                completedObjectives = ai.completedObjectives,
                totalObjectives = ai.totalObjectives,
                isVictoryScreenCandidate = ai.isVictoryScreen || local.isVictoryScreenCandidate,
                isTransitionOrLoading = ai.isCurtainAnimating || local.isTransitionOrLoading,
                curtains = mergedCurtains,
                buses = if (ai.buses.isNotEmpty()) ai.buses else local.buses,
                visibleTiles = mergedTiles,
                visualConfidence = maxOf(local.visualConfidence, ai.confidence)
            )
        }

        if (ai != null && ai.discoveredRuleNotes.isNotEmpty()) {
            val updatedNotes = (learnedRules.mechanicNotes + ai.discoveredRuleNotes).distinct().takeLast(8)
            learnedRules = learnedRules.copy(mechanicNotes = updatedNotes)
        }

        val prevCount = previousCurtainCount
        val newCount = merged.coveredCurtainCount
        val curtainJustRevealed = prevCount != null && newCount < prevCount

        if (curtainJustRevealed) {
            failedPointsOnCurrentBoard.clear()
            appendLog(
                "Curtain Revealed",
                "Hidden sections opened automatically ($prevCount -> $newCount remaining)."
            )
        }

        previousCurtainCount = newCount
        currentState = merged
        return merged to curtainJustRevealed
    }

    fun recordMoveOutcome(
        move: MoveCandidate,
        before: GameBoardState,
        after: GameBoardState,
        visualDelta: Float
    ): Boolean {
        val objectiveAdvanced = after.completedObjectives > before.completedObjectives
        val busCountChanged = after.buses.sumOf { it.filledCount } != before.buses.sumOf { it.filledCount }
        val tilesChanged = after.visibleTiles.size != before.visibleTiles.size ||
            after.visibleTiles.take(5).map { it.color } != before.visibleTiles.take(5).map { it.color }
        val curtainChanged = after.coveredCurtainCount < before.coveredCurtainCount
        val succeeded = visualDelta > 0.018f || objectiveAdvanced || busCountChanged || tilesChanged || curtainChanged

        if (succeeded) {
            failedPointsOnCurrentBoard.clear()
            val updatedMatches = if (move.targetBusId != null) {
                learnedRules.verifiedColorMatches + 1
            } else {
                learnedRules.verifiedColorMatches
            }
            learnedRules = learnedRules.copy(
                confirmedObservations = learnedRules.confirmedObservations + 1,
                verifiedColorMatches = updatedMatches,
                objectiveCounterTracksBuses = learnedRules.objectiveCounterTracksBuses || objectiveAdvanced,
                curtainsAutoRevealOnSectionClear = learnedRules.curtainsAutoRevealOnSectionClear || curtainChanged
            )
            appendLog(
                "Verified Move",
                "${move.description} (delta=${"%.3f".format(visualDelta)})",
                isSuccess = true
            )
        } else {
            failedPointsOnCurrentBoard.add(move.start)
            learnedRules = learnedRules.copy(
                rejectedAttempts = learnedRules.rejectedAttempts + 1
            )
            appendLog(
                "Move Unchanged",
                "No board change after ${move.description}; blacklisting spot & reconsidering.",
                isSuccess = false
            )
        }
        return succeeded
    }

    fun isRecentlyFailedPoint(point: NormalizedPoint): Boolean {
        return failedPointsOnCurrentBoard.any {
            hypot((it.x - point.x).toDouble(), (it.y - point.y).toDouble()) < 0.045
        }
    }

    fun failedPointDescriptions(): List<String> =
        failedPointsOnCurrentBoard.map { "(${"%.2f".format(it.x)}, ${"%.2f".format(it.y)})" }

    fun appendLog(title: String, detail: String, isSuccess: Boolean = true) {
        logs.add(
            0,
            ActionLogEntry(
                id = logSeq++,
                timestampMs = System.currentTimeMillis(),
                stepTitle = title,
                detail = detail,
                isSuccess = isSuccess
            )
        )
        if (logs.size > 30) {
            logs.removeAt(logs.lastIndex)
        }
    }

    fun recentLogs(): List<ActionLogEntry> = logs.toList()
}
