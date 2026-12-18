package com.example.model

enum class AiStatus(val label: String) {
    WAITING_FOR_GAME("Waiting for Game"),
    CAPTURING_SCREEN("Capturing Screen"),
    ANALYZING_GAME("Analyzing Game"),
    UNDERSTANDING_RULES("Understanding Game Rules"),
    CALCULATING_MOVE("Calculating Best Move"),
    PERFORMING_ACTION("Performing Action"),
    VERIFYING_MOVE("Verifying Move"),
    RECOVERING_ERROR("Recovering from Error"),
    LEVEL_COMPLETED("Level Completed"),
    AUTOMATION_STOPPED("Automation Stopped")
}

enum class TileColor(val displayName: String) {
    RED("Red"),
    BLUE("Blue"),
    GREEN("Green"),
    YELLOW("Yellow"),
    PURPLE("Purple"),
    ORANGE("Orange"),
    CYAN("Cyan"),
    PINK("Pink"),
    EMPTY("Empty"),
    UNKNOWN("Unknown")
}

enum class TileSymbol(val displayName: String) {
    CIRCLE("Circle"),
    TRIANGLE("Triangle"),
    SQUARE("Square"),
    STAR("Star"),
    DIAMOND("Diamond"),
    HEXAGON("Hexagon"),
    ARROW("Arrow"),
    PLUS("Plus"),
    NONE("Solid"),
    UNKNOWN("Unknown")
}

enum class BoosterType(val displayName: String) {
    UNDO("Undo"),
    SHUFFLE("Shuffle"),
    ADD_BOX("Add Box"),
    ADD_BUS("Add Bus"),
    UNKNOWN("Booster")
}

enum class MoveActionType {
    TAP,
    SWIPE
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
) {
    fun toScreenPixels(width: Int, height: Int): Pair<Float, Float> =
        (x.coerceIn(0.02f, 0.98f) * width) to (y.coerceIn(0.02f, 0.98f) * height)
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val center: NormalizedPoint
        get() = NormalizedPoint((left + right) / 2f, (top + bottom) / 2f)
}

data class CurtainSection(
    val id: String,
    val bounds: NormalizedRect,
    val isCovered: Boolean,
    val isAnimatingReveal: Boolean = false
)

data class DetectedTile(
    val id: String,
    val color: TileColor,
    val symbol: TileSymbol,
    val bounds: NormalizedRect,
    val queueIndex: Int,
    val depthInQueue: Int,
    val isAccessible: Boolean,
    val isCoveredMystery: Boolean = false,
    val confidence: Float = 0.8f
)

data class DetectedBus(
    val id: String,
    val targetColor: TileColor,
    val requiredSymbol: TileSymbol,
    val totalCapacity: Int,
    val filledCount: Int,
    val bounds: NormalizedRect,
    val isActiveDock: Boolean = true,
    val confidence: Float = 0.8f
) {
    val remainingNeeded: Int get() = (totalCapacity - filledCount).coerceAtLeast(0)
    val isComplete: Boolean get() = totalCapacity > 0 && filledCount >= totalCapacity
}

data class StagingSlot(
    val id: String,
    val color: TileColor,
    val symbol: TileSymbol,
    val isOccupied: Boolean,
    val bounds: NormalizedRect
)

data class BoosterButton(
    val type: BoosterType,
    val bounds: NormalizedRect,
    val isAvailable: Boolean = true
)

data class GameBoardState(
    val timestampMs: Long = System.currentTimeMillis(),
    val screenWidth: Int = 1080,
    val screenHeight: Int = 2400,
    val levelNumber: Int? = null,
    val completedObjectives: Int = 0,
    val totalObjectives: Int = 0,
    val isHomeOrMenuScreen: Boolean = false,
    val isVictoryScreenCandidate: Boolean = false,
    val isTransitionOrLoading: Boolean = false,
    val curtains: List<CurtainSection> = emptyList(),
    val buses: List<DetectedBus> = emptyList(),
    val stagingSlots: List<StagingSlot> = emptyList(),
    val visibleTiles: List<DetectedTile> = emptyList(),
    val boosters: List<BoosterButton> = emptyList(),
    val visualConfidence: Float = 0f,
    val frameSummary: String = ""
) {
    val coveredCurtainCount: Int get() = curtains.count { it.isCovered }
    val hasAnimatingCurtain: Boolean get() = curtains.any { it.isAnimatingReveal }
    val emptyStagingCount: Int get() = stagingSlots.count { !it.isOccupied }
}

data class MoveCandidate(
    val id: String,
    val actionType: MoveActionType,
    val start: NormalizedPoint,
    val end: NormalizedPoint? = null,
    val description: String,
    val targetTileId: String? = null,
    val targetBusId: String? = null,
    val score: Float,
    val confidence: Float,
    val source: String // "LOCAL_SOLVER" or "GEMINI_AI"
)

data class LearnedRuleSet(
    val tapMovesFrontTileToBus: Boolean = true,
    val matchingUsesColorAndSymbol: Boolean = true,
    val busesDepartWhenFull: Boolean = true,
    val objectiveCounterTracksBuses: Boolean = true,
    val curtainsAutoRevealOnSectionClear: Boolean = true,
    val confirmedObservations: Int = 0,
    val verifiedColorMatches: Int = 0,
    val rejectedAttempts: Int = 0,
    val mechanicNotes: List<String> = listOf(
        "Only visible & uncovered queue front tiles are legal targets.",
        "Red curtains auto-open after active visible sections complete; never tap curtains.",
        "Matching tiles fill active buses; full buses advance the objective counter."
    )
)

data class ActionLogEntry(
    val id: Long,
    val timestampMs: Long,
    val stepTitle: String,
    val detail: String,
    val isSuccess: Boolean = true
)

data class AutomationTelemetry(
    val isAiOn: Boolean = false,
    val isPaused: Boolean = false,
    val status: AiStatus = AiStatus.AUTOMATION_STOPPED,
    val currentLevel: Int? = null,
    val completedObjectives: Int = 0,
    val totalObjectives: Int = 0,
    val actionsPerformed: Int = 0,
    val confidence: Float = 0f,
    val coveredCurtainsRemaining: Int = 0,
    val visibleBusCount: Int = 0,
    val visibleTileCount: Int = 0,
    val lastActionSummary: String = "Ready. Open a Loop Shot level and press AI ON.",
    val lastErrorMessage: String? = null,
    val learnedRules: LearnedRuleSet = LearnedRuleSet(),
    val recentLogs: List<ActionLogEntry> = emptyList(),
    val latestState: GameBoardState? = null
)

data class SolverSettings(
    val confidenceThreshold: Float = 0.68f,
    val animationWaitMs: Long = 700L,
    val useGeminiForRuleDiscovery: Boolean = true,
    val useGeminiOnLowConfidence: Boolean = true,
    val autoStopOnLevelComplete: Boolean = true,
    val overlayOpacity: Float = 0.94f,
    val maxConsecutiveRetries: Int = 3
)
