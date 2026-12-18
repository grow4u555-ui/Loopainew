package com.example.solver

import com.example.model.BoosterType
import com.example.model.DetectedBus
import com.example.model.DetectedTile
import com.example.model.GameBoardState
import com.example.model.LearnedRuleSet
import com.example.model.MoveActionType
import com.example.model.MoveCandidate
import com.example.model.TileColor
import com.example.model.TileSymbol

data class SolveDecision(
    val bestMove: MoveCandidate?,
    val confidence: Float,
    val needsGeminiAssist: Boolean,
    val reason: String
)

class PuzzleSolver {

    fun findBestMove(
        state: GameBoardState,
        rules: LearnedRuleSet,
        isFailedPoint: (com.example.model.NormalizedPoint) -> Boolean
    ): SolveDecision {
        // Safety check: Never make moves while animating, loading, or on a non-gameplay screen
        if (state.isTransitionOrLoading || state.hasAnimatingCurtain) {
            return SolveDecision(
                bestMove = null,
                confidence = 0f,
                needsGeminiAssist = false,
                reason = "Waiting for animation or curtain reveal to finish."
            )
        }
        if (state.isHomeOrMenuScreen) {
            return SolveDecision(
                bestMove = null,
                confidence = 0f,
                needsGeminiAssist = true,
                reason = "Home or non-gameplay screen detected."
            )
        }

        // Strict Curtain Rule: Filter ONLY visible, accessible tiles outside covered curtains
        val coveredCurtainRects = state.curtains.filter { it.isCovered }.map { it.bounds }
        val accessibleTiles = state.visibleTiles.filter { tile ->
            tile.isAccessible &&
                !tile.isCoveredMystery &&
                tile.color != TileColor.EMPTY &&
                tile.color != TileColor.UNKNOWN &&
                !isFailedPoint(tile.bounds.center) &&
                coveredCurtainRects.none { curtain ->
                    val c = tile.bounds.center
                    c.x in curtain.left..curtain.right && c.y in curtain.top..curtain.bottom
                }
        }

        val activeBuses = state.buses.filter { !it.isComplete && it.targetColor != TileColor.UNKNOWN }

        if (accessibleTiles.isEmpty() || activeBuses.isEmpty()) {
            return SolveDecision(
                bestMove = null,
                confidence = 0.25f,
                needsGeminiAssist = true,
                reason = "Insufficient local bus/tile visibility; requesting Gemini Vision."
            )
        }

        val candidates = mutableListOf<MoveCandidate>()

        // 1. Score direct bus matches & 2-step queue lookahead
        for (tile in accessibleTiles) {
            for (bus in activeBuses) {
                if (isCompatible(tile, bus, rules)) {
                    var score = 100f
                    // Huge bonus for completing a bus (advances progress & opens new bus slot)
                    if (bus.remainingNeeded == 1) {
                        score += 60f
                    } else if (bus.remainingNeeded == 2) {
                        score += 20f
                    }

                    // Lookahead: Does picking this tile uncover a hidden deeper tile in the same queue that ALSO matches an active bus?
                    val nextBehind = state.visibleTiles.firstOrNull {
                        it.queueIndex == tile.queueIndex && it.depthInQueue == tile.depthInQueue + 1
                    }
                    if (nextBehind != null && activeBuses.any { isCompatible(nextBehind, it, rules) }) {
                        score += 35f
                    }

                    // Symbol exactness bonus
                    if (tile.symbol == bus.requiredSymbol && tile.symbol != TileSymbol.NONE) {
                        score += 15f
                    }

                    val conf = ((tile.confidence + bus.confidence) / 2f).coerceIn(0f, 0.98f)
                    candidates.add(
                        MoveCandidate(
                            id = "match_${tile.id}_${bus.id}",
                            actionType = MoveActionType.TAP,
                            start = tile.bounds.center,
                            description = "Tap ${tile.color.displayName} ${tile.symbol.displayName} tile for ${bus.targetColor.displayName} bus",
                            targetTileId = tile.id,
                            targetBusId = bus.id,
                            score = score,
                            confidence = conf,
                            source = "LOCAL_SOLVER"
                        )
                    )
                }
            }
        }

        // 2. If no direct match on front tiles, lookahead for tiles blocking a matching depth-1 tile if staging has >= 2 empty slots
        if (candidates.isEmpty() && state.emptyStagingCount >= 2) {
            for (tile in accessibleTiles) {
                val behind = state.visibleTiles.firstOrNull {
                    it.queueIndex == tile.queueIndex && it.depthInQueue == tile.depthInQueue + 1
                }
                if (behind != null && activeBuses.any { isCompatible(behind, it, rules) }) {
                    val conf = (tile.confidence * 0.85f).coerceIn(0f, 0.9f)
                    candidates.add(
                        MoveCandidate(
                            id = "uncover_${tile.id}",
                            actionType = MoveActionType.TAP,
                            start = tile.bounds.center,
                            description = "Stage ${tile.color.displayName} tile to uncover ${behind.color.displayName} match",
                            targetTileId = tile.id,
                            score = 55f,
                            confidence = conf,
                            source = "LOCAL_SOLVER"
                        )
                    )
                }
            }
        }

        // 3. Booster fallback only if no tile moves found and Shuffle/Add Bus is available
        if (candidates.isEmpty()) {
            val shuffle = state.boosters.firstOrNull { it.type == BoosterType.SHUFFLE && it.isAvailable }
            if (shuffle != null && !isFailedPoint(shuffle.bounds.center)) {
                return SolveDecision(
                    bestMove = MoveCandidate(
                        id = "booster_shuffle",
                        actionType = MoveActionType.TAP,
                        start = shuffle.bounds.center,
                        description = "Use Shuffle booster (no direct bus matches visible)",
                        score = 30f,
                        confidence = 0.55f,
                        source = "LOCAL_SOLVER"
                    ),
                    confidence = 0.55f,
                    needsGeminiAssist = true,
                    reason = "No direct match; consulting Gemini before using booster."
                )
            }
            return SolveDecision(
                bestMove = null,
                confidence = 0.2f,
                needsGeminiAssist = true,
                reason = "No legal non-booster move found locally; requesting Gemini Vision."
            )
        }

        val best = candidates.maxByOrNull { it.score }!!
        val needsAssist = best.confidence < 0.65f
        return SolveDecision(
            bestMove = best,
            confidence = best.confidence,
            needsGeminiAssist = needsAssist,
            reason = if (needsAssist) "Local confidence modest; verify with Gemini." else "High-confidence bus match."
        )
    }

    private fun isCompatible(
        tile: DetectedTile,
        bus: DetectedBus,
        rules: LearnedRuleSet
    ): Boolean {
        if (tile.color != bus.targetColor) return false
        if (!rules.matchingUsesColorAndSymbol) return true
        // When both tile and bus exhibit a distinct geometric symbol, enforce symbol compatibility too
        val tileHasSymbol = tile.symbol != TileSymbol.NONE && tile.symbol != TileSymbol.UNKNOWN
        val busHasSymbol = bus.requiredSymbol != TileSymbol.NONE && bus.requiredSymbol != TileSymbol.UNKNOWN
        return !(tileHasSymbol && busHasSymbol && tile.symbol != bus.requiredSymbol)
    }
}
