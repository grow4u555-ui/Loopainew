package com.example

import com.example.model.CurtainSection
import com.example.model.DetectedBus
import com.example.model.DetectedTile
import com.example.model.GameBoardState
import com.example.model.LearnedRuleSet
import com.example.model.NormalizedRect
import com.example.model.TileColor
import com.example.model.TileSymbol
import com.example.solver.GameStateManager
import com.example.solver.PuzzleSolver
import com.example.vision.CompletionVerdict
import com.example.vision.LevelCompletionDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopShotSolverTest {

    private val solver = PuzzleSolver()
    private val completionDetector = LevelCompletionDetector()

    @Test
    fun `never selects tiles covered by red curtains`() {
        val curtainRect = NormalizedRect(0.06f, 0.13f, 0.35f, 0.36f)
        val state = GameBoardState(
            buses = listOf(
                DetectedBus(
                    id = "bus_0",
                    targetColor = TileColor.BLUE,
                    requiredSymbol = TileSymbol.CIRCLE,
                    totalCapacity = 3,
                    filledCount = 2,
                    bounds = NormalizedRect(0.10f, 0.40f, 0.30f, 0.54f),
                    confidence = 0.92f
                )
            ),
            curtains = listOf(
                CurtainSection(id = "curtain_0", bounds = curtainRect, isCovered = true)
            ),
            visibleTiles = listOf(
                DetectedTile(
                    id = "hidden_curtain_tile",
                    color = TileColor.BLUE,
                    symbol = TileSymbol.CIRCLE,
                    bounds = NormalizedRect(0.15f, 0.20f, 0.25f, 0.30f),
                    queueIndex = 0,
                    depthInQueue = 0,
                    isAccessible = true,
                    confidence = 0.95f
                ),
                DetectedTile(
                    id = "visible_queue_tile",
                    color = TileColor.BLUE,
                    symbol = TileSymbol.CIRCLE,
                    bounds = NormalizedRect(0.15f, 0.68f, 0.25f, 0.75f),
                    queueIndex = 0,
                    depthInQueue = 0,
                    isAccessible = true,
                    confidence = 0.90f
                )
            )
        )

        val decision = solver.findBestMove(state, LearnedRuleSet()) { false }
        assertNotNull(decision.bestMove)
        assertEquals("visible_queue_tile", decision.bestMove?.targetTileId)
    }

    @Test
    fun `prioritizes completing a nearly full bus`() {
        val state = GameBoardState(
            buses = listOf(
                DetectedBus(
                    id = "bus_almost_full",
                    targetColor = TileColor.GREEN,
                    requiredSymbol = TileSymbol.STAR,
                    totalCapacity = 3,
                    filledCount = 2,
                    bounds = NormalizedRect(0.10f, 0.40f, 0.30f, 0.54f),
                    confidence = 0.9f
                ),
                DetectedBus(
                    id = "bus_empty",
                    targetColor = TileColor.YELLOW,
                    requiredSymbol = TileSymbol.SQUARE,
                    totalCapacity = 3,
                    filledCount = 0,
                    bounds = NormalizedRect(0.40f, 0.40f, 0.60f, 0.54f),
                    confidence = 0.9f
                )
            ),
            visibleTiles = listOf(
                DetectedTile(
                    id = "tile_yellow",
                    color = TileColor.YELLOW,
                    symbol = TileSymbol.SQUARE,
                    bounds = NormalizedRect(0.10f, 0.68f, 0.20f, 0.75f),
                    queueIndex = 0,
                    depthInQueue = 0,
                    isAccessible = true,
                    confidence = 0.9f
                ),
                DetectedTile(
                    id = "tile_green",
                    color = TileColor.GREEN,
                    symbol = TileSymbol.STAR,
                    bounds = NormalizedRect(0.30f, 0.68f, 0.40f, 0.75f),
                    queueIndex = 1,
                    depthInQueue = 0,
                    isAccessible = true,
                    confidence = 0.9f
                )
            )
        )

        val decision = solver.findBestMove(state, LearnedRuleSet()) { false }
        assertEquals("tile_green", decision.bestMove?.targetTileId)
        assertEquals("bus_almost_full", decision.bestMove?.targetBusId)
    }

    @Test
    fun `pauses when curtain reveal animation is active`() {
        val state = GameBoardState(
            curtains = listOf(
                CurtainSection(
                    id = "curtain_0",
                    bounds = NormalizedRect(0.06f, 0.13f, 0.35f, 0.36f),
                    isCovered = false,
                    isAnimatingReveal = true
                )
            ),
            isTransitionOrLoading = true
        )

        val decision = solver.findBestMove(state, LearnedRuleSet()) { false }
        assertNull(decision.bestMove)
    }

    @Test
    fun `never mistakes covered or animating curtains for level completion`() {
        val midLevelWithCurtain = GameBoardState(
            completedObjectives = 6,
            totalObjectives = 6,
            isVictoryScreenCandidate = true,
            curtains = listOf(
                CurtainSection(
                    id = "curtain_1",
                    bounds = NormalizedRect(0.35f, 0.13f, 0.65f, 0.36f),
                    isCovered = true
                )
            )
        )
        assertEquals(CompletionVerdict.NOT_COMPLETED, completionDetector.evaluate(midLevelWithCurtain))

        val confirmedVictory = GameBoardState(
            completedObjectives = 6,
            totalObjectives = 6,
            isVictoryScreenCandidate = true,
            curtains = emptyList()
        )
        assertEquals(CompletionVerdict.CONFIRMED_COMPLETED, completionDetector.evaluate(confirmedVictory))
    }

    @Test
    fun `state manager detects curtain reveal and clears failed points`() {
        val manager = GameStateManager()
        val before = GameBoardState(
            curtains = listOf(
                CurtainSection("c0", NormalizedRect(0.1f, 0.1f, 0.3f, 0.3f), isCovered = true),
                CurtainSection("c1", NormalizedRect(0.4f, 0.1f, 0.6f, 0.3f), isCovered = true)
            )
        )
        val after = GameBoardState(
            curtains = listOf(
                CurtainSection("c0", NormalizedRect(0.1f, 0.1f, 0.3f, 0.3f), isCovered = false),
                CurtainSection("c1", NormalizedRect(0.4f, 0.1f, 0.6f, 0.3f), isCovered = true)
            )
        )

        val (_, firstReveal) = manager.mergeLocalAndAiState(before, null)
        val (_, secondReveal) = manager.mergeLocalAndAiState(after, null)

        assertTrue(!firstReveal)
        assertTrue(secondReveal)
    }
}
