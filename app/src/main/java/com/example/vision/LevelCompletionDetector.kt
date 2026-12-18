package com.example.vision

import com.example.model.GameBoardState

enum class CompletionVerdict {
    NOT_COMPLETED,
    CANDIDATE_NEEDS_AI_CONFIRMATION,
    CONFIRMED_COMPLETED
}

class LevelCompletionDetector {

    fun evaluate(state: GameBoardState): CompletionVerdict {
        // Rule: Never mistake a curtain reveal animation or active covered curtains for level completion
        if (state.coveredCurtainCount > 0 || state.hasAnimatingCurtain) {
            return CompletionVerdict.NOT_COMPLETED
        }

        // Rule: Temporary transitions / loading frames must never trigger completion
        if (state.isTransitionOrLoading || state.isHomeOrMenuScreen) {
            return CompletionVerdict.NOT_COMPLETED
        }

        val allObjectivesDone = state.totalObjectives > 0 &&
            state.completedObjectives >= state.totalObjectives

        return when {
            allObjectivesDone && state.isVictoryScreenCandidate -> {
                CompletionVerdict.CONFIRMED_COMPLETED
            }
            allObjectivesDone || state.isVictoryScreenCandidate -> {
                CompletionVerdict.CANDIDATE_NEEDS_AI_CONFIRMATION
            }
            else -> CompletionVerdict.NOT_COMPLETED
        }
    }
}
