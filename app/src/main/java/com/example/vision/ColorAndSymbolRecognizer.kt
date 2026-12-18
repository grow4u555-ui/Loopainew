package com.example.vision

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.NormalizedRect
import com.example.model.TileColor
import com.example.model.TileSymbol
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ColorClassification(
    val color: TileColor,
    val confidence: Float,
    val saturation: Float,
    val brightness: Float
)

data class SymbolClassification(
    val symbol: TileSymbol,
    val confidence: Float
)

class ColorAndSymbolRecognizer {

    fun classifyPatchColor(bitmap: Bitmap, rect: NormalizedRect): ColorClassification {
        val left = (rect.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val right = (rect.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val top = (rect.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (rect.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)

        val stepX = max(1, (right - left) / 10)
        val stepY = max(1, (bottom - top) / 10)

        val votes = mutableMapOf<TileColor, Int>()
        var totalSamples = 0
        var satSum = 0f
        var valSum = 0f
        val hsv = FloatArray(3)

        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val pixel = bitmap.getPixel(x, y)
                Color.colorToHSV(pixel, hsv)
                val h = hsv[0]
                val s = hsv[1]
                val v = hsv[2]
                satSum += s
                valSum += v
                totalSamples++

                val mapped = mapHsvToTileColor(h, s, v)
                votes[mapped] = (votes[mapped] ?: 0) + 1
                x += stepX
            }
            y += stepY
        }

        if (totalSamples == 0) {
            return ColorClassification(TileColor.UNKNOWN, 0f, 0f, 0f)
        }

        // Prefer saturated chromatic votes over neutral background/white symbol pixels
        val chromaticVotes = votes.filterKeys { it != TileColor.EMPTY && it != TileColor.UNKNOWN }
        val bestEntry = if (chromaticVotes.isNotEmpty()) {
            chromaticVotes.maxByOrNull { it.value }!!
        } else {
            votes.maxByOrNull { it.value }!!
        }

        val ratio = bestEntry.value.toFloat() / totalSamples.toFloat()
        val avgSat = satSum / totalSamples
        val avgVal = valSum / totalSamples
        val confidence = if (bestEntry.key == TileColor.EMPTY || bestEntry.key == TileColor.UNKNOWN) {
            (ratio * 0.7f).coerceIn(0f, 1f)
        } else {
            (ratio * 1.15f).coerceIn(0f, 0.96f)
        }

        return ColorClassification(
            color = bestEntry.key,
            confidence = confidence,
            saturation = avgSat,
            brightness = avgVal
        )
    }

    fun classifyPatchSymbol(
        bitmap: Bitmap,
        rect: NormalizedRect,
        dominantColor: TileColor
    ): SymbolClassification {
        if (dominantColor == TileColor.EMPTY || dominantColor == TileColor.UNKNOWN) {
            return SymbolClassification(TileSymbol.NONE, 0.5f)
        }

        val left = (rect.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val right = (rect.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val top = (rect.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (rect.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)

        val w = right - left
        val h = bottom - top
        if (w < 8 || h < 8) return SymbolClassification(TileSymbol.UNKNOWN, 0.3f)

        // Sample an inner 12x12 grid to isolate any contrasting glyph/symbol on the tile face
        val grid = 12
        val mask = Array(grid) { BooleanArray(grid) }
        val hsv = FloatArray(3)
        var foregroundCount = 0

        for (gy in 0 until grid) {
            val py = top + ((gy + 0.5f) / grid * h).toInt().coerceIn(0, h - 1)
            for (gx in 0 until grid) {
                val px = left + ((gx + 0.5f) / grid * w).toInt().coerceIn(0, w - 1)
                Color.colorToHSV(bitmap.getPixel(px, py), hsv)
                // Contrasting symbol pixels are typically bright white/cream or very dark outlines
                val isSymbolPixel = (hsv[1] < 0.25f && hsv[2] > 0.72f) || (hsv[2] < 0.22f)
                mask[gy][gx] = isSymbolPixel
                if (isSymbolPixel) foregroundCount++
            }
        }

        val fillRatio = foregroundCount.toFloat() / (grid * grid)
        if (fillRatio < 0.06f || fillRatio > 0.78f) {
            return SymbolClassification(TileSymbol.NONE, 0.82f)
        }

        val centerHits = (4..7).sumOf { gy -> (4..7).count { gx -> mask[gy][gx] } }
        val cornerHits = listOf(
            mask[1][1], mask[1][10], mask[10][1], mask[10][10],
            mask[2][2], mask[2][9], mask[9][2], mask[9][9]
        ).count { it }
        val topHalf = (1..5).sumOf { gy -> (1..10).count { gx -> mask[gy][gx] } }
        val bottomHalf = (6..10).sumOf { gy -> (1..10).count { gx -> mask[gy][gx] } }
        val midCross = (1..10).count { i -> mask[5][i] || mask[6][i] } +
            (1..10).count { i -> mask[i][5] || mask[i][6] }

        val topBottomRatio = if (bottomHalf > 0) topHalf.toFloat() / bottomHalf else 2f

        return when {
            cornerHits == 0 && centerHits in 1..6 && fillRatio in 0.14f..0.42f ->
                SymbolClassification(TileSymbol.CIRCLE, 0.74f)
            abs(topBottomRatio - 1f) > 0.45f && fillRatio in 0.15f..0.45f ->
                SymbolClassification(TileSymbol.TRIANGLE, 0.70f)
            midCross >= 16 && cornerHits <= 2 ->
                SymbolClassification(TileSymbol.PLUS, 0.72f)
            cornerHits >= 4 && centerHits >= 8 ->
                SymbolClassification(TileSymbol.SQUARE, 0.73f)
            cornerHits <= 1 && centerHits >= 8 && abs(topBottomRatio - 1f) < 0.30f ->
                SymbolClassification(TileSymbol.DIAMOND, 0.68f)
            cornerHits in 2..4 && fillRatio in 0.22f..0.48f ->
                SymbolClassification(TileSymbol.STAR, 0.65f)
            else ->
                SymbolClassification(TileSymbol.UNKNOWN, 0.45f)
        }
    }

    fun isRedCurtainRegion(bitmap: Bitmap, rect: NormalizedRect): Boolean {
        val left = (rect.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val right = (rect.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val top = (rect.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (rect.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)

        val stepX = max(1, (right - left) / 14)
        val stepY = max(1, (bottom - top) / 10)
        val hsv = FloatArray(3)
        var redCurtainPixels = 0
        var total = 0
        val colBrightness = FloatArray(14)
        var colIdx = 0

        var x = left
        while (x < right && colIdx < colBrightness.size) {
            var y = top
            var colValSum = 0f
            var colCount = 0
            while (y < bottom) {
                Color.colorToHSV(bitmap.getPixel(x, y), hsv)
                val isCrimsonDrape = (hsv[0] <= 18f || hsv[0] >= 338f) &&
                    hsv[1] >= 0.45f &&
                    hsv[2] in 0.18f..0.82f
                if (isCrimsonDrape) redCurtainPixels++
                colValSum += hsv[2]
                colCount++
                total++
                y += stepY
            }
            if (colCount > 0) {
                colBrightness[colIdx] = colValSum / colCount
            }
            colIdx++
            x += stepX
        }

        if (total == 0) return false
        val redRatio = redCurtainPixels.toFloat() / total
        // Check horizontal drape fold modulation across columns
        var modulation = 0f
        for (i in 1 until colIdx) {
            modulation += abs(colBrightness[i] - colBrightness[i - 1])
        }
        return redRatio >= 0.56f && (modulation >= 0.08f || redRatio >= 0.72f)
    }

    fun computeFrameDelta(previous: Bitmap, current: Bitmap): Float {
        return computeRegionDelta(
            previous,
            current,
            NormalizedRect(0.05f, 0.10f, 0.95f, 0.90f)
        )
    }

    fun computeRegionDelta(previous: Bitmap, current: Bitmap, rect: NormalizedRect): Float {
        val sampleCols = 32
        val sampleRows = 48
        var diffSum = 0f
        var count = 0

        for (r in 0 until sampleRows) {
            val ny = rect.top + (r + 0.5f) / sampleRows * (rect.bottom - rect.top)
            val py1 = (ny * previous.height).toInt().coerceIn(0, previous.height - 1)
            val py2 = (ny * current.height).toInt().coerceIn(0, current.height - 1)

            for (c in 0 until sampleCols) {
                val nx = rect.left + (c + 0.5f) / sampleCols * (rect.right - rect.left)
                val px1 = (nx * previous.width).toInt().coerceIn(0, previous.width - 1)
                val px2 = (nx * current.width).toInt().coerceIn(0, current.width - 1)

                val c1 = previous.getPixel(px1, py1)
                val c2 = current.getPixel(px2, py2)
                val dr = abs(Color.red(c1) - Color.red(c2))
                val dg = abs(Color.green(c1) - Color.green(c2))
                val db = abs(Color.blue(c1) - Color.blue(c2))
                diffSum += (dr + dg + db) / (3f * 255f)
                count++
            }
        }
        return if (count == 0) 0f else diffSum / count
    }

    private fun mapHsvToTileColor(h: Float, s: Float, v: Float): TileColor {
        if (v < 0.18f || s < 0.22f) {
            return TileColor.EMPTY
        }
        return when {
            h < 16f || h >= 342f -> TileColor.RED
            h in 16f..40f -> TileColor.ORANGE
            h in 40f..68f -> TileColor.YELLOW
            h in 68f..162f -> TileColor.GREEN
            h in 162f..202f -> TileColor.CYAN
            h in 202f..258f -> TileColor.BLUE
            h in 258f..306f -> TileColor.PURPLE
            h in 306f..342f -> TileColor.PINK
            else -> TileColor.UNKNOWN
        }
    }

    fun isBrightVictoryBanner(bitmap: Bitmap): Boolean {
        val hsv = FloatArray(3)
        var goldOrBright = 0
        var darkOverlay = 0
        var total = 0

        val stepX = max(1, bitmap.width / 24)
        val stepY = max(1, bitmap.height / 36)

        var y = (bitmap.height * 0.20f).toInt()
        val yEnd = (bitmap.height * 0.80f).toInt()
        while (y < yEnd) {
            var x = (bitmap.width * 0.12f).toInt()
            val xEnd = (bitmap.width * 0.88f).toInt()
            while (x < xEnd) {
                Color.colorToHSV(bitmap.getPixel(x, y), hsv)
                val isGoldOrEmerald = (hsv[0] in 32f..62f || hsv[0] in 95f..150f) &&
                    hsv[1] > 0.45f && hsv[2] > 0.65f
                if (isGoldOrEmerald) goldOrBright++
                if (hsv[2] < 0.22f) darkOverlay++
                total++
                x += stepX
            }
            y += stepY
        }

        if (total == 0) return false
        val brightRatio = goldOrBright.toFloat() / total
        val darkRatio = darkOverlay.toFloat() / total
        return brightRatio > 0.14f && darkRatio > 0.28f
    }

    fun estimateChromaticDensity(bitmap: Bitmap, rect: NormalizedRect): Float {
        val left = (rect.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val right = (rect.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val top = (rect.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (rect.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)
        val stepX = max(1, (right - left) / 16)
        val stepY = max(1, (bottom - top) / 12)
        val hsv = FloatArray(3)
        var saturated = 0
        var total = 0
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                Color.colorToHSV(bitmap.getPixel(x, y), hsv)
                if (hsv[1] > 0.35f && hsv[2] > 0.25f) saturated++
                total++
                x += stepX
            }
            y += stepY
        }
        return if (total == 0) 0f else saturated.toFloat() / total
    }
}
