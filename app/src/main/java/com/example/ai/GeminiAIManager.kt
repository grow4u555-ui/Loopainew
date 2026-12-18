package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.BoosterButton
import com.example.model.BoosterType
import com.example.model.CurtainSection
import com.example.model.DetectedBus
import com.example.model.DetectedTile
import com.example.model.GameBoardState
import com.example.model.LearnedRuleSet
import com.example.model.MoveActionType
import com.example.model.MoveCandidate
import com.example.model.NormalizedPoint
import com.example.model.NormalizedRect
import com.example.model.TileColor
import com.example.model.TileSymbol
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

data class GeminiBoardAnalysisResult(
    val levelNumber: Int?,
    val completedObjectives: Int,
    val totalObjectives: Int,
    val isVictoryScreen: Boolean,
    val isCurtainAnimating: Boolean,
    val coveredCurtainCount: Int,
    val buses: List<DetectedBus>,
    val accessibleTiles: List<DetectedTile>,
    val boosters: List<BoosterButton>,
    val discoveredRuleNotes: List<String>,
    val confidence: Float
)

data class GeminiMoveRecommendation(
    val move: MoveCandidate?,
    val reasoning: String,
    val shouldPauseInstead: Boolean
)

data class GeminiCompletionCheck(
    val isLevelCompletedVictory: Boolean,
    val screenType: String,
    val confidence: Float,
    val reason: String
)

class GeminiAIManager {

    private val boardAnalysisSchema = Schema.obj(
        properties = mapOf(
            "screenType" to Schema.enumeration(
                values = listOf("GAMEPLAY", "LEVEL_COMPLETED", "HOME_MENU", "TRANSITION_OR_ANIMATION", "LEVEL_FAILED"),
                description = "Current screen classification"
            ),
            "levelNumber" to Schema.integer(description = "Visible level number or 0 if unseen", nullable = true),
            "completedObjectives" to Schema.integer(description = "Completed count from top counter like 0 in 0/6"),
            "totalObjectives" to Schema.integer(description = "Total count from top counter like 6 in 0/6"),
            "coveredCurtainCount" to Schema.integer(description = "Number of red curtains currently covering hidden sections"),
            "isCurtainAnimating" to Schema.boolean(description = "True if curtains are currently opening/animating"),
            "buses" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "color" to Schema.string(description = "RED, BLUE, GREEN, YELLOW, PURPLE, ORANGE, CYAN, PINK, UNKNOWN"),
                        "symbol" to Schema.string(description = "CIRCLE, TRIANGLE, SQUARE, STAR, DIAMOND, HEXAGON, ARROW, PLUS, NONE, UNKNOWN"),
                        "capacity" to Schema.integer(),
                        "filled" to Schema.integer(),
                        "centerX" to Schema.double(description = "Normalized 0.0..1.0 X coordinate"),
                        "centerY" to Schema.double(description = "Normalized 0.0..1.0 Y coordinate")
                    )
                )
            ),
            "accessibleTiles" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "color" to Schema.string(),
                        "symbol" to Schema.string(),
                        "queueIndex" to Schema.integer(),
                        "centerX" to Schema.double(description = "Normalized 0.0..1.0 X coordinate"),
                        "centerY" to Schema.double(description = "Normalized 0.0..1.0 Y coordinate")
                    )
                )
            ),
            "ruleObservations" to Schema.array(items = Schema.string()),
            "confidence" to Schema.double(description = "0.0 to 1.0 confidence")
        )
    )

    private val moveRecommendationSchema = Schema.obj(
        properties = mapOf(
            "shouldPauseInstead" to Schema.boolean(description = "True if board is ambiguous, animating, or unsafe to tap"),
            "actionType" to Schema.enumeration(values = listOf("TAP", "SWIPE")),
            "startX" to Schema.double(description = "Normalized 0.0..1.0 start X"),
            "startY" to Schema.double(description = "Normalized 0.0..1.0 start Y"),
            "endX" to Schema.double(description = "Normalized 0.0..1.0 end X for swipe", nullable = true),
            "endY" to Schema.double(description = "Normalized 0.0..1.0 end Y for swipe", nullable = true),
            "description" to Schema.string(),
            "reasoning" to Schema.string(),
            "confidence" to Schema.double(description = "0.0 to 1.0 confidence")
        ),
        optionalProperties = listOf("endX", "endY")
    )

    private val completionSchema = Schema.obj(
        properties = mapOf(
            "isLevelCompletedVictory" to Schema.boolean(description = "True ONLY if level victory/completion modal is clearly shown"),
            "screenType" to Schema.string(description = "VICTORY_SCREEN, CURTAIN_OPENING, ACTIVE_GAMEPLAY, LOADING, or OTHER"),
            "confidence" to Schema.double(),
            "reason" to Schema.string()
        )
    )

    private fun buildModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryAnalysisModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, boardAnalysisSchema)
    }
    private val fallbackAnalysisModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, boardAnalysisSchema)
    }

    private val primaryMoveModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, moveRecommendationSchema)
    }
    private val fallbackMoveModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, moveRecommendationSchema)
    }

    private val primaryCompletionModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, completionSchema)
    }
    private val fallbackCompletionModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, completionSchema)
    }

    suspend fun analyzeGameAndRules(
        bitmap: Bitmap,
        localState: GameBoardState
    ): GeminiBoardAnalysisResult {
        val scaled = scaleBitmapForVision(bitmap)
        val prompt = content {
            image(scaled)
            text(
                """
                Analyze this Loop Shot mobile puzzle screenshot.
                Identify ONLY currently visible and accessible objects:
                1. Top HUD: levelNumber and objective counter (e.g. 0/6 -> completedObjectives=0, totalObjectives=6).
                2. Upper section: count any red curtains covering hidden sections (coveredCurtainCount) and whether a curtain reveal animation is occurring. NEVER guess what is behind a red curtain.
                3. Middle section: visible active buses/containers with their target color, symbol, capacity, filled count, and normalized centerX/centerY (0..1).
                4. Bottom section: ONLY currently accessible front-of-queue tiles (color, symbol, queueIndex, normalized centerX/centerY). Ignore hidden/covered tiles.
                5. Classify screenType accurately (LEVEL_COMPLETED only for actual victory screen, never for curtain reveal).
                Local CV summary for reference: ${localState.frameSummary}
                """.trimIndent()
            )
        }

        val jsonText = streamJsonWithFallback(primaryAnalysisModel, fallbackAnalysisModel, prompt)
        val json = JSONObject(jsonText)

        val screenType = json.optString("screenType", "GAMEPLAY")
        val levelNum = if (json.isNull("levelNumber")) null else json.optInt("levelNumber", 0).takeIf { it > 0 }
        val completed = json.optInt("completedObjectives", localState.completedObjectives)
        val total = json.optInt("totalObjectives", localState.totalObjectives)
        val coveredCurtains = json.optInt("coveredCurtainCount", localState.coveredCurtainCount)
        val isAnimating = json.optBoolean("isCurtainAnimating", false)
        val confidence = json.optDouble("confidence", 0.75).toFloat().coerceIn(0f, 1f)

        val busesArray = json.optJSONArray("buses")
        val parsedBuses = mutableListOf<DetectedBus>()
        if (busesArray != null) {
            for (i in 0 until busesArray.length()) {
                val obj = busesArray.getJSONObject(i)
                val cx = obj.optDouble("centerX", 0.5).toFloat().coerceIn(0.05f, 0.95f)
                val cy = obj.optDouble("centerY", 0.47).toFloat().coerceIn(0.15f, 0.70f)
                parsedBuses.add(
                    DetectedBus(
                        id = obj.optString("id", "ai_bus_$i"),
                        targetColor = parseTileColor(obj.optString("color")),
                        requiredSymbol = parseTileSymbol(obj.optString("symbol")),
                        totalCapacity = obj.optInt("capacity", 3).coerceIn(1, 6),
                        filledCount = obj.optInt("filled", 0).coerceAtLeast(0),
                        bounds = NormalizedRect(cx - 0.08f, cy - 0.05f, cx + 0.08f, cy + 0.05f),
                        isActiveDock = true,
                        confidence = confidence
                    )
                )
            }
        }

        val tilesArray = json.optJSONArray("accessibleTiles")
        val parsedTiles = mutableListOf<DetectedTile>()
        if (tilesArray != null) {
            for (i in 0 until tilesArray.length()) {
                val obj = tilesArray.getJSONObject(i)
                val cx = obj.optDouble("centerX", 0.5).toFloat().coerceIn(0.05f, 0.95f)
                val cy = obj.optDouble("centerY", 0.72).toFloat().coerceIn(0.55f, 0.92f)
                parsedTiles.add(
                    DetectedTile(
                        id = obj.optString("id", "ai_tile_$i"),
                        color = parseTileColor(obj.optString("color")),
                        symbol = parseTileSymbol(obj.optString("symbol")),
                        bounds = NormalizedRect(cx - 0.06f, cy - 0.04f, cx + 0.06f, cy + 0.04f),
                        queueIndex = obj.optInt("queueIndex", i),
                        depthInQueue = 0,
                        isAccessible = true,
                        confidence = confidence
                    )
                )
            }
        }

        val notesArray = json.optJSONArray("ruleObservations")
        val notes = mutableListOf<String>()
        if (notesArray != null) {
            for (i in 0 until notesArray.length()) {
                notes.add(notesArray.optString(i))
            }
        }

        return GeminiBoardAnalysisResult(
            levelNumber = levelNum,
            completedObjectives = completed,
            totalObjectives = total,
            isVictoryScreen = screenType == "LEVEL_COMPLETED",
            isCurtainAnimating = isAnimating || screenType == "TRANSITION_OR_ANIMATION",
            coveredCurtainCount = coveredCurtains,
            buses = parsedBuses,
            accessibleTiles = parsedTiles,
            boosters = localState.boosters,
            discoveredRuleNotes = notes.filter { it.isNotBlank() },
            confidence = confidence
        )
    }

    suspend fun recommendMove(
        bitmap: Bitmap,
        state: GameBoardState,
        rules: LearnedRuleSet,
        failedNotes: List<String>
    ): GeminiMoveRecommendation {
        val scaled = scaleBitmapForVision(bitmap)
        val busDesc = state.buses.joinToString("; ") {
            "${it.id}:${it.targetColor}/${it.requiredSymbol}(${it.filledCount}/${it.totalCapacity})@${"%.2f".format(it.bounds.center.x)},${"%.2f".format(it.bounds.center.y)}"
        }
        val tileDesc = state.visibleTiles.filter { it.isAccessible }.joinToString("; ") {
            "${it.id}:${it.color}/${it.symbol}@${"%.2f".format(it.bounds.center.x)},${"%.2f".format(it.bounds.center.y)}"
        }
        val prompt = content {
            image(scaled)
            text(
                """
                Choose the single safest, optimal legal move in this Loop Shot screenshot.
                STRICT RULES:
                - NEVER tap on red curtains or covered areas.
                - ONLY tap/swipe currently visible accessible queue tiles (or a booster if no tile move is legal).
                - If the screen is animating, ambiguous, or loading, set shouldPauseInstead=true.
                Known rules: ${rules.mechanicNotes.joinToString(" | ")}
                Detected buses: $busDesc
                Detected accessible tiles: $tileDesc
                Recent failed attempts to avoid: ${failedNotes.joinToString(" | ")}
                """.trimIndent()
            )
        }

        val jsonText = streamJsonWithFallback(primaryMoveModel, fallbackMoveModel, prompt)
        val json = JSONObject(jsonText)
        val shouldPause = json.optBoolean("shouldPauseInstead", false)
        val actionStr = json.optString("actionType", "TAP")
        val sx = json.optDouble("startX", 0.5).toFloat().coerceIn(0.04f, 0.96f)
        val sy = json.optDouble("startY", 0.72).toFloat().coerceIn(0.15f, 0.96f)
        val ex = if (json.isNull("endX")) null else json.optDouble("endX").toFloat().coerceIn(0.04f, 0.96f)
        val ey = if (json.isNull("endY")) null else json.optDouble("endY").toFloat().coerceIn(0.15f, 0.96f)
        val confidence = json.optDouble("confidence", 0.65).toFloat().coerceIn(0f, 1f)
        val description = json.optString("description", "Gemini vision move")
        val reasoning = json.optString("reasoning", "")

        val move = if (shouldPause) {
            null
        } else {
            MoveCandidate(
                id = "gemini_${System.currentTimeMillis()}",
                actionType = if (actionStr == "SWIPE" && ex != null && ey != null) MoveActionType.SWIPE else MoveActionType.TAP,
                start = NormalizedPoint(sx, sy),
                end = if (actionStr == "SWIPE" && ex != null && ey != null) NormalizedPoint(ex, ey) else null,
                description = description,
                score = confidence * 100f,
                confidence = confidence,
                source = "GEMINI_AI"
            )
        }
        return GeminiMoveRecommendation(move = move, reasoning = reasoning, shouldPauseInstead = shouldPause)
    }

    suspend fun verifyLevelCompletion(
        bitmap: Bitmap,
        localState: GameBoardState
    ): GeminiCompletionCheck {
        val scaled = scaleBitmapForVision(bitmap)
        val prompt = content {
            image(scaled)
            text(
                """
                Verify whether this Loop Shot screenshot shows the FINAL LEVEL COMPLETED victory screen.
                IMPORTANT:
                - Do NOT confuse a red curtain opening/revealing new sections with level completion!
                - Do NOT confuse a temporary transition or pause dialog with level completion!
                - Return isLevelCompletedVictory=true ONLY if the current level is genuinely finished with a victory/complete banner.
                Local telemetry: ${localState.frameSummary}
                """.trimIndent()
            )
        }

        val jsonText = streamJsonWithFallback(primaryCompletionModel, fallbackCompletionModel, prompt)
        val json = JSONObject(jsonText)
        return GeminiCompletionCheck(
            isLevelCompletedVictory = json.optBoolean("isLevelCompletedVictory", false),
            screenType = json.optString("screenType", "OTHER"),
            confidence = json.optDouble("confidence", 0.5).toFloat().coerceIn(0f, 1f),
            reason = json.optString("reason", "")
        )
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: com.google.firebase.ai.type.Content
    ): String {
        val result = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (result.isBlank()) {
            throw IllegalStateException("Gemini returned an empty JSON response.")
        }
        return result
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private fun scaleBitmapForVision(source: Bitmap): Bitmap {
        val maxDim = max(source.width, source.height)
        if (maxDim <= 1024) return source
        val scale = 1024f / maxDim
        val newW = (source.width * scale).toInt().coerceAtLeast(1)
        val newH = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }

    private fun parseTileColor(raw: String): TileColor =
        TileColor.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: TileColor.UNKNOWN

    private fun parseTileSymbol(raw: String): TileSymbol =
        TileSymbol.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: TileSymbol.UNKNOWN

    companion object {
        private const val TAG = "GeminiAIManager"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
