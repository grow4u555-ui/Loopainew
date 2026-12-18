package com.example.automation

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.ai.GeminiAIManager
import com.example.data.SettingsRepository
import com.example.model.AiStatus
import com.example.model.AutomationTelemetry
import com.example.model.MoveActionType
import com.example.model.MoveCandidate
import com.example.model.SolverSettings
import com.example.solver.GameStateManager
import com.example.solver.PuzzleSolver
import com.example.vision.ColorAndSymbolRecognizer
import com.example.vision.CompletionVerdict
import com.example.vision.GameObjectDetector
import com.example.vision.LevelCompletionDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AutoPlayController(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settingsRepo = SettingsRepository(appContext)
    val screenCaptureManager = ScreenCaptureManager(appContext)
    private val recognizer = ColorAndSymbolRecognizer()
    private val objectDetector = GameObjectDetector(recognizer)
    private val completionDetector = LevelCompletionDetector()
    private val geminiManager = GeminiAIManager()
    private val stateManager = GameStateManager()
    private val puzzleSolver = PuzzleSolver()

    private val _telemetry = MutableStateFlow(AutomationTelemetry())
    val telemetry: StateFlow<AutomationTelemetry> = _telemetry.asStateFlow()

    private val _settings = MutableStateFlow(SolverSettings())
    val settings: StateFlow<SolverSettings> = _settings.asStateFlow()

    private var loopJob: Job? = null
    private var previousBitmap: Bitmap? = null
    private var hasRunInitialRuleDiscovery = false

    init {
        scope.launch {
            settingsRepo.settingsFlow.collect { latest ->
                _settings.value = latest
            }
        }
        screenCaptureManager.setOnProjectionRevoked {
            turnAiOff("Screen capture stopped.")
        }
    }

    fun setWaitingStatus() {
        if (!_telemetry.value.isAiOn) {
            _telemetry.update {
                it.copy(
                    status = AiStatus.WAITING_FOR_GAME,
                    lastActionSummary = "Floating panel ready. Open Loop Shot and press AI ON."
                )
            }
        }
    }

    fun turnAiOn() {
        if (_telemetry.value.isAiOn) {
            if (_telemetry.value.isPaused) resume()
            return
        }

        if (!screenCaptureManager.isReady.value) {
            updateStatus(
                status = AiStatus.RECOVERING_ERROR,
                summary = "Screen capture permission required before starting AI.",
                error = "Grant Screen Capture access in LoopShot AI."
            )
            return
        }

        if (!AccessibilityAutomationService.isAccessibilityEnabled(appContext) ||
            AccessibilityAutomationService.instance == null
        ) {
            updateStatus(
                status = AiStatus.RECOVERING_ERROR,
                summary = "Accessibility gesture service is disabled.",
                error = "Enable LoopShot AI Gesture Engine in Accessibility Settings."
            )
            return
        }

        stateManager.resetForNewSession()
        hasRunInitialRuleDiscovery = false
        previousBitmap?.recycle()
        previousBitmap = null

        _telemetry.update {
            it.copy(
                isAiOn = true,
                isPaused = false,
                status = AiStatus.CAPTURING_SCREEN,
                actionsPerformed = 0,
                lastErrorMessage = null,
                lastActionSummary = "Starting level observation..."
            )
        }
        stateManager.appendLog("AI ON", "Started observing active Loop Shot level.")
        publishLogs()

        loopJob?.cancel()
        loopJob = scope.launch {
            runAutomationLoop()
        }
    }

    fun turnAiOff(reason: String = "Automation stopped by user.") {
        loopJob?.cancel()
        loopJob = null
        previousBitmap?.recycle()
        previousBitmap = null
        _telemetry.update {
            it.copy(
                isAiOn = false,
                isPaused = false,
                status = AiStatus.AUTOMATION_STOPPED,
                lastActionSummary = reason
            )
        }
        stateManager.appendLog("AI OFF", reason)
        publishLogs()
    }

    fun pause(reason: String = "Paused by user.") {
        if (!_telemetry.value.isAiOn) return
        _telemetry.update {
            it.copy(
                isPaused = true,
                lastActionSummary = reason
            )
        }
        stateManager.appendLog("Paused", reason)
        publishLogs()
    }

    fun resume() {
        if (!_telemetry.value.isAiOn) return
        _telemetry.update {
            it.copy(
                isPaused = false,
                lastErrorMessage = null,
                lastActionSummary = "Resuming level analysis..."
            )
        }
        stateManager.appendLog("Resumed", "Automation resumed.")
        publishLogs()
    }

    fun resetLearnedRules() {
        stateManager.resetLearnedRules()
        _telemetry.update { it.copy(learnedRules = stateManager.learnedRules) }
        publishLogs()
    }

    /**
     * Allows inspecting a user-picked Loop Shot screenshot from the dashboard using the exact
     * same local CV + Gemini Vision pipeline.
     */
    suspend fun inspectStaticScreenshot(bitmap: Bitmap) {
        updateStatus(AiStatus.ANALYZING_GAME, "Analyzing selected screenshot...")
        val localState = objectDetector.detectBoard(bitmap, null)
        updateStatus(AiStatus.UNDERSTANDING_RULES, "Investigating rules & objects with Gemini Vision...")
        try {
            val aiResult = geminiManager.analyzeGameAndRules(bitmap, localState)
            val (merged, _) = stateManager.mergeLocalAndAiState(localState, aiResult)
            val decision = puzzleSolver.findBestMove(merged, stateManager.learnedRules) {
                stateManager.isRecentlyFailedPoint(it)
            }
            val verdict = completionDetector.evaluate(merged)
            val summary = if (verdict != CompletionVerdict.NOT_COMPLETED && aiResult.isVictoryScreen) {
                "Detected Level Completed screen."
            } else {
                decision.bestMove?.description ?: decision.reason
            }
            _telemetry.update {
                it.copy(
                    status = AiStatus.WAITING_FOR_GAME,
                    currentLevel = merged.levelNumber,
                    completedObjectives = merged.completedObjectives,
                    totalObjectives = merged.totalObjectives,
                    confidence = merged.visualConfidence,
                    coveredCurtainsRemaining = merged.coveredCurtainCount,
                    visibleBusCount = merged.buses.size,
                    visibleTileCount = merged.visibleTiles.count { t -> t.isAccessible },
                    learnedRules = stateManager.learnedRules,
                    latestState = merged,
                    lastErrorMessage = null,
                    lastActionSummary = "Inspection: $summary"
                )
            }
            stateManager.appendLog("Screenshot Inspected", summary)
            publishLogs()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Screenshot inspection failed", e)
            _telemetry.update {
                it.copy(
                    status = AiStatus.RECOVERING_ERROR,
                    lastErrorMessage = e.localizedMessage ?: "Gemini Vision inspection failed.",
                    lastActionSummary = "Inspection error — check network or App Check."
                )
            }
        }
    }

    private suspend fun runAutomationLoop() {
        var consecutiveErrors = 0
        val currentSettings = { _settings.value }

        while (_telemetry.value.isAiOn) {
            if (_telemetry.value.isPaused) {
                delay(250L)
                continue
            }

            try {
                // STEP 1: Capture the current game screen
                updateStatus(AiStatus.CAPTURING_SCREEN, "Capturing game frame...")
                val frame = screenCaptureManager.captureLatestFrame()
                if (frame == null) {
                    consecutiveErrors++
                    updateStatus(
                        AiStatus.RECOVERING_ERROR,
                        "Waiting for screen frame...",
                        "Could not acquire screen frame."
                    )
                    if (consecutiveErrors >= currentSettings().maxConsecutiveRetries) {
                        pause("Paused: screen capture returned empty frames.")
                    } else {
                        delay(450L)
                    }
                    continue
                }

                // STEP 2: Detect all visible game objects
                updateStatus(AiStatus.ANALYZING_GAME, "Detecting buses, tiles & curtains...")
                val localState = objectDetector.detectBoard(frame, previousBitmap)

                // Wait cleanly if animations or curtain reveal transitions are active
                if (localState.isTransitionOrLoading || localState.hasAnimatingCurtain) {
                    previousBitmap?.recycle()
                    previousBitmap = frame
                    updateStatus(
                        AiStatus.ANALYZING_GAME,
                        "Waiting for curtain/board animation to finish..."
                    )
                    delay(currentSettings().animationWaitMs)
                    continue
                }

                // STEP 3 & 4: Investigate rules & merge Gemini Vision when needed
                val needsGeminiBoardSync = !hasRunInitialRuleDiscovery ||
                    (stateManager.previousCurtainCount != null &&
                        localState.coveredCurtainCount < (stateManager.previousCurtainCount ?: 0)) ||
                    localState.visualConfidence < currentSettings().confidenceThreshold

                val aiAnalysis = if (needsGeminiBoardSync && currentSettings().useGeminiForRuleDiscovery) {
                    updateStatus(AiStatus.UNDERSTANDING_RULES, "Analyzing Loop Shot rules & revealed sections...")
                    geminiManager.analyzeGameAndRules(frame, localState).also {
                        hasRunInitialRuleDiscovery = true
                    }
                } else {
                    null
                }

                val (boardState, curtainRevealed) = stateManager.mergeLocalAndAiState(localState, aiAnalysis)
                publishBoardTelemetry(boardState)

                if (curtainRevealed) {
                    // Wait briefly for newly revealed section to stabilize, then re-capture fresh screenshot
                    previousBitmap?.recycle()
                    previousBitmap = frame
                    delay(currentSettings().animationWaitMs)
                    continue
                }

                // MANDATORY: Check Level Completion BEFORE taking any move, and NEVER mistake curtain reveal for completion
                val completionVerdict = completionDetector.evaluate(boardState)
                if (completionVerdict != CompletionVerdict.NOT_COMPLETED) {
                    val confirmed = if (completionVerdict == CompletionVerdict.CONFIRMED_COMPLETED) {
                        true
                    } else {
                        updateStatus(AiStatus.ANALYZING_GAME, "Verifying level completion...")
                        val check = geminiManager.verifyLevelCompletion(frame, boardState)
                        check.isLevelCompletedVictory && check.confidence >= 0.75f
                    }
                    if (confirmed) {
                        handleLevelCompleted(boardState.levelNumber)
                        frame.recycle()
                        break
                    }
                }

                // STEP 5 & 6: Identify legal moves, calculate best move
                updateStatus(AiStatus.CALCULATING_MOVE, "Calculating optimal move...")
                val solveDecision = puzzleSolver.findBestMove(boardState, stateManager.learnedRules) {
                    stateManager.isRecentlyFailedPoint(it)
                }

                var chosenMove: MoveCandidate? = solveDecision.bestMove
                if ((chosenMove == null || solveDecision.needsGeminiAssist ||
                        solveDecision.confidence < currentSettings().confidenceThreshold) &&
                    currentSettings().useGeminiOnLowConfidence
                ) {
                    val rec = geminiManager.recommendMove(
                        bitmap = frame,
                        state = boardState,
                        rules = stateManager.learnedRules,
                        failedNotes = stateManager.failedPointDescriptions()
                    )
                    if (rec.shouldPauseInstead) {
                        previousBitmap?.recycle()
                        previousBitmap = frame
                        pause("Paused safely: ${rec.reasoning.ifBlank { "uncertain board state" }}")
                        continue
                    }
                    if (rec.move != null) {
                        chosenMove = rec.move
                    }
                }

                if (chosenMove == null || chosenMove.confidence < currentSettings().confidenceThreshold) {
                    previousBitmap?.recycle()
                    previousBitmap = frame
                    pause("Paused safely: confidence below threshold (${((chosenMove?.confidence ?: 0f) * 100).toInt()}%).")
                    continue
                }

                // STEP 7: Perform the required touch action via AccessibilityService
                val a11y = AccessibilityAutomationService.instance
                if (a11y == null) {
                    frame.recycle()
                    pause("Paused: Accessibility Gesture Engine disconnected.")
                    continue
                }

                updateStatus(AiStatus.PERFORMING_ACTION, chosenMove.description)
                val (sx, sy) = chosenMove.start.toScreenPixels(frame.width, frame.height)
                val gestureDispatched = when (chosenMove.actionType) {
                    MoveActionType.TAP -> a11y.performTap(sx, sy)
                    MoveActionType.SWIPE -> {
                        val (ex, ey) = (chosenMove.end ?: chosenMove.start)
                            .toScreenPixels(frame.width, frame.height)
                        a11y.performSwipe(sx, sy, ex, ey)
                    }
                }

                if (!gestureDispatched) {
                    consecutiveErrors++
                    updateStatus(
                        AiStatus.RECOVERING_ERROR,
                        "Gesture dispatch failed; recovering...",
                        "Accessibility gesture was cancelled."
                    )
                    frame.recycle()
                    if (consecutiveErrors >= currentSettings().maxConsecutiveRetries) {
                        pause("Paused after repeated gesture failures.")
                    } else {
                        delay(450L)
                    }
                    continue
                }

                // STEP 8: Wait for animations
                delay(currentSettings().animationWaitMs)

                // STEP 9: Capture another screenshot
                updateStatus(AiStatus.VERIFYING_MOVE, "Verifying move outcome...")
                val afterFrame = screenCaptureManager.captureLatestFrame()
                if (afterFrame == null) {
                    previousBitmap?.recycle()
                    previousBitmap = frame
                    consecutiveErrors++
                    continue
                }

                // STEP 10: Verify whether the move succeeded
                val delta = recognizer.computeFrameDelta(frame, afterFrame)
                val afterLocalState = objectDetector.detectBoard(afterFrame, frame)
                val moveVerified = stateManager.recordMoveOutcome(chosenMove, boardState, afterLocalState, delta)

                previousBitmap?.recycle()
                previousBitmap = afterFrame
                frame.recycle()

                if (moveVerified) {
                    consecutiveErrors = 0
                    _telemetry.update {
                        it.copy(
                            actionsPerformed = it.actionsPerformed + 1,
                            confidence = chosenMove.confidence,
                            learnedRules = stateManager.learnedRules,
                            lastActionSummary = chosenMove.description,
                            lastErrorMessage = null
                        )
                    }
                } else {
                    consecutiveErrors++
                    updateStatus(
                        AiStatus.RECOVERING_ERROR,
                        "Move had no visible effect; recalculating...",
                        "No visual progression after action."
                    )
                    if (consecutiveErrors >= currentSettings().maxConsecutiveRetries) {
                        pause("Paused: board unresponsive after $consecutiveErrors attempts.")
                    }
                }
                publishLogs()
                delay(180L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Automation loop error", e)
                consecutiveErrors++
                updateStatus(
                    AiStatus.RECOVERING_ERROR,
                    "Recovering from error...",
                    e.localizedMessage ?: "Unexpected solver error."
                )
                if (consecutiveErrors >= currentSettings().maxConsecutiveRetries) {
                    pause("Paused due to error: ${e.localizedMessage ?: "Unknown"}")
                } else {
                    delay(800L)
                }
            }
        }
    }

    private suspend fun handleLevelCompleted(levelNumber: Int?) {
        val label = if (levelNumber != null) "Level $levelNumber Completed!" else "Level Completed!"
        stateManager.appendLog("Level Completed", "$label Stopping automation automatically.")
        _telemetry.update {
            it.copy(
                isAiOn = false,
                isPaused = false,
                status = AiStatus.LEVEL_COMPLETED,
                completedObjectives = it.totalObjectives.coerceAtLeast(it.completedObjectives),
                lastActionSummary = "$label Open next level manually and press AI ON.",
                lastErrorMessage = null
            )
        }
        publishLogs()
        loopJob = null
        // Brief status highlight before settling into Automation Stopped state (never opens next level!)
        delay(2200L)
        if (!_telemetry.value.isAiOn) {
            _telemetry.update {
                it.copy(status = AiStatus.AUTOMATION_STOPPED)
            }
        }
    }

    private fun updateStatus(status: AiStatus, summary: String, error: String? = null) {
        _telemetry.update {
            it.copy(
                status = status,
                lastActionSummary = summary,
                lastErrorMessage = error
            )
        }
    }

    private fun publishBoardTelemetry(boardState: com.example.model.GameBoardState) {
        _telemetry.update {
            it.copy(
                currentLevel = boardState.levelNumber ?: it.currentLevel,
                completedObjectives = boardState.completedObjectives,
                totalObjectives = boardState.totalObjectives,
                confidence = boardState.visualConfidence,
                coveredCurtainsRemaining = boardState.coveredCurtainCount,
                visibleBusCount = boardState.buses.size,
                visibleTileCount = boardState.visibleTiles.count { t -> t.isAccessible },
                learnedRules = stateManager.learnedRules,
                latestState = boardState
            )
        }
    }

    private fun publishLogs() {
        _telemetry.update { it.copy(recentLogs = stateManager.recentLogs()) }
    }

    companion object {
        private const val TAG = "AutoPlayController"
    }
}

object AutoPlayControllerHolder {
    @Volatile
    private var instance: AutoPlayController? = null

    fun get(context: Context): AutoPlayController {
        return instance ?: synchronized(this) {
            instance ?: AutoPlayController(context.applicationContext).also { instance = it }
        }
    }
}
