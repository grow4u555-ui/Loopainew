package com.example.vision

import android.graphics.Bitmap
import com.example.model.BoosterButton
import com.example.model.BoosterType
import com.example.model.CurtainSection
import com.example.model.DetectedBus
import com.example.model.DetectedTile
import com.example.model.GameBoardState
import com.example.model.NormalizedRect
import com.example.model.StagingSlot
import com.example.model.TileColor
import com.example.model.TileSymbol

class GameObjectDetector(
    private val recognizer: ColorAndSymbolRecognizer = ColorAndSymbolRecognizer()
) {

    fun detectBoard(
        currentFrame: Bitmap,
        previousFrame: Bitmap? = null
    ): GameBoardState {
        val width = currentFrame.width
        val height = currentFrame.height

        // 1. Detect Upper Section Red Curtains (0.12 .. 0.37) without ever assuming hidden contents
        val curtains = detectCurtainSections(currentFrame, previousFrame)

        // 2. Detect Middle Section Buses (0.37 .. 0.59) via adaptive horizontal column profiling
        val buses = detectBuses(currentFrame)

        // 3. Detect Staging / Holding Slots between buses and queues (0.58 .. 0.65)
        val stagingSlots = detectStagingSlots(currentFrame)

        // 4. Detect Bottom Section Tile Queues (0.65 .. 0.87) across dynamic columns & rows
        val visibleTiles = detectQueueTiles(currentFrame)

        // 5. Detect Bottom Boosters (0.87 .. 0.97)
        val boosters = detectBoosters(currentFrame)

        // 6. Check if screen looks like Home/Menu, Transition, or Victory modal candidate
        val upperChromatic = recognizer.estimateChromaticDensity(
            currentFrame,
            NormalizedRect(0.08f, 0.14f, 0.92f, 0.36f)
        )
        val boardChromatic = recognizer.estimateChromaticDensity(
            currentFrame,
            NormalizedRect(0.08f, 0.40f, 0.92f, 0.85f)
        )
        val isVictoryCandidate = curtains.none { it.isCovered } &&
            recognizer.isBrightVictoryBanner(currentFrame) &&
            visibleTiles.none { it.isAccessible && it.color != TileColor.EMPTY }

        val isTransition = previousFrame != null &&
            recognizer.computeFrameDelta(previousFrame, currentFrame) > 0.085f

        val isHomeOrMenu = buses.isEmpty() && visibleTiles.isEmpty() &&
            curtains.none { it.isCovered } && upperChromatic < 0.18f && boardChromatic < 0.22f

        val avgConfidence = computeBoardConfidence(buses, visibleTiles, curtains)

        val summary = buildString {
            append("Curtains covered=${curtains.count { it.isCovered }}/${curtains.size}")
            append(", Buses=${buses.size}")
            append(", AccessibleTiles=${visibleTiles.count { it.isAccessible }}")
            append(", TotalVisibleTiles=${visibleTiles.size}")
            append(", VictoryCandidate=$isVictoryCandidate")
        }

        return GameBoardState(
            timestampMs = System.currentTimeMillis(),
            screenWidth = width,
            screenHeight = height,
            isHomeOrMenuScreen = isHomeOrMenu,
            isVictoryScreenCandidate = isVictoryCandidate,
            isTransitionOrLoading = isTransition,
            curtains = curtains,
            buses = buses,
            stagingSlots = stagingSlots,
            visibleTiles = visibleTiles,
            boosters = boosters,
            visualConfidence = avgConfidence,
            frameSummary = summary
        )
    }

    private fun detectCurtainSections(
        frame: Bitmap,
        previousFrame: Bitmap?
    ): List<CurtainSection> {
        val columns = 3
        val leftMargin = 0.06f
        val rightMargin = 0.94f
        val colWidth = (rightMargin - leftMargin) / columns
        val sections = mutableListOf<CurtainSection>()

        for (i in 0 until columns) {
            val rect = NormalizedRect(
                left = leftMargin + i * colWidth + 0.01f,
                top = 0.13f,
                right = leftMargin + (i + 1) * colWidth - 0.01f,
                bottom = 0.36f
            )
            val covered = recognizer.isRedCurtainRegion(frame, rect)
            val regionDelta = if (previousFrame != null) {
                recognizer.computeRegionDelta(previousFrame, frame, rect)
            } else {
                0f
            }
            sections.add(
                CurtainSection(
                    id = "curtain_$i",
                    bounds = rect,
                    isCovered = covered,
                    isAnimatingReveal = regionDelta > 0.065f
                )
            )
        }
        return sections
    }

    private fun detectBuses(frame: Bitmap): List<DetectedBus> {
        // Scan up to 4 candidate bus slots in the active middle lane
        val slotCount = 4
        val leftMargin = 0.06f
        val rightMargin = 0.94f
        val slotWidth = (rightMargin - leftMargin) / slotCount
        val detected = mutableListOf<DetectedBus>()

        for (i in 0 until slotCount) {
            val busBounds = NormalizedRect(
                left = leftMargin + i * slotWidth + 0.012f,
                top = 0.40f,
                right = leftMargin + (i + 1) * slotWidth - 0.012f,
                bottom = 0.54f
            )
            val colorInfo = recognizer.classifyPatchColor(frame, busBounds)
            if (colorInfo.color != TileColor.EMPTY &&
                colorInfo.color != TileColor.UNKNOWN &&
                colorInfo.confidence >= 0.42f
            ) {
                val symbolInfo = recognizer.classifyPatchSymbol(frame, busBounds, colorInfo.color)
                // Inspect inner sub-cells inside bus to estimate filled vs empty seats
                var filled = 0
                val seatCols = 3
                val seatW = (busBounds.right - busBounds.left) / seatCols
                for (s in 0 until seatCols) {
                    val seatRect = NormalizedRect(
                        left = busBounds.left + s * seatW + 0.005f,
                        top = busBounds.top + 0.03f,
                        right = busBounds.left + (s + 1) * seatW - 0.005f,
                        bottom = busBounds.bottom - 0.02f
                    )
                    val seatColor = recognizer.classifyPatchColor(frame, seatRect)
                    if (seatColor.color == colorInfo.color && seatColor.saturation > 0.48f) {
                        filled++
                    }
                }
                detected.add(
                    DetectedBus(
                        id = "bus_$i",
                        targetColor = colorInfo.color,
                        requiredSymbol = symbolInfo.symbol,
                        totalCapacity = 3,
                        filledCount = filled.coerceAtMost(2),
                        bounds = busBounds,
                        isActiveDock = true,
                        confidence = ((colorInfo.confidence + symbolInfo.confidence) / 2f)
                    )
                )
            }
        }
        return detected
    }

    private fun detectStagingSlots(frame: Bitmap): List<StagingSlot> {
        val count = 5
        val leftMargin = 0.08f
        val rightMargin = 0.92f
        val w = (rightMargin - leftMargin) / count
        val slots = mutableListOf<StagingSlot>()

        for (i in 0 until count) {
            val rect = NormalizedRect(
                left = leftMargin + i * w + 0.01f,
                top = 0.56f,
                right = leftMargin + (i + 1) * w - 0.01f,
                bottom = 0.63f
            )
            val colorInfo = recognizer.classifyPatchColor(frame, rect)
            val occupied = colorInfo.color != TileColor.EMPTY &&
                colorInfo.color != TileColor.UNKNOWN &&
                colorInfo.saturation > 0.35f
            val symbolInfo = if (occupied) {
                recognizer.classifyPatchSymbol(frame, rect, colorInfo.color)
            } else {
                SymbolClassification(TileSymbol.NONE, 0.8f)
            }
            slots.add(
                StagingSlot(
                    id = "staging_$i",
                    color = if (occupied) colorInfo.color else TileColor.EMPTY,
                    symbol = symbolInfo.symbol,
                    isOccupied = occupied,
                    bounds = rect
                )
            )
        }
        return slots
    }

    private fun detectQueueTiles(frame: Bitmap): List<DetectedTile> {
        val columns = 5
        val rows = 3
        val leftMargin = 0.07f
        val rightMargin = 0.93f
        val topMargin = 0.65f
        val bottomMargin = 0.86f
        val colW = (rightMargin - leftMargin) / columns
        val rowH = (bottomMargin - topMargin) / rows
        val tiles = mutableListOf<DetectedTile>()

        for (col in 0 until columns) {
            for (row in 0 until rows) {
                val rect = NormalizedRect(
                    left = leftMargin + col * colW + 0.012f,
                    top = topMargin + row * rowH + 0.01f,
                    right = leftMargin + (col + 1) * colW - 0.012f,
                    bottom = topMargin + (row + 1) * rowH - 0.01f
                )
                val colorInfo = recognizer.classifyPatchColor(frame, rect)
                if (colorInfo.color != TileColor.EMPTY && colorInfo.confidence >= 0.36f) {
                    val symbolInfo = recognizer.classifyPatchSymbol(frame, rect, colorInfo.color)
                    tiles.add(
                        DetectedTile(
                            id = "tile_q${col}_r$row",
                            color = colorInfo.color,
                            symbol = symbolInfo.symbol,
                            bounds = rect,
                            queueIndex = col,
                            depthInQueue = row,
                            isAccessible = row == 0,
                            isCoveredMystery = false,
                            confidence = (colorInfo.confidence * 0.7f + symbolInfo.confidence * 0.3f)
                        )
                    )
                }
            }
        }
        return tiles
    }

    private fun detectBoosters(frame: Bitmap): List<BoosterButton> {
        val types = listOf(
            BoosterType.UNDO,
            BoosterType.SHUFFLE,
            BoosterType.ADD_BOX,
            BoosterType.ADD_BUS
        )
        val leftMargin = 0.08f
        val rightMargin = 0.92f
        val w = (rightMargin - leftMargin) / types.size

        return types.mapIndexed { idx, type ->
            val rect = NormalizedRect(
                left = leftMargin + idx * w + 0.015f,
                top = 0.885f,
                right = leftMargin + (idx + 1) * w - 0.015f,
                bottom = 0.955f
            )
            val density = recognizer.estimateChromaticDensity(frame, rect)
            BoosterButton(
                type = type,
                bounds = rect,
                isAvailable = density > 0.12f
            )
        }
    }

    private fun computeBoardConfidence(
        buses: List<DetectedBus>,
        tiles: List<DetectedTile>,
        curtains: List<CurtainSection>
    ): Float {
        if (buses.isEmpty() && tiles.isEmpty()) return 0.25f
        val busConf = buses.map { it.confidence }.average().toFloat().takeIf { !it.isNaN() } ?: 0.5f
        val tileConf = tiles.map { it.confidence }.average().toFloat().takeIf { !it.isNaN() } ?: 0.5f
        val curtainPenalty = if (curtains.any { it.isAnimatingReveal }) 0.35f else 0f
        return ((busConf + tileConf) / 2f - curtainPenalty).coerceIn(0.1f, 0.98f)
    }
}
