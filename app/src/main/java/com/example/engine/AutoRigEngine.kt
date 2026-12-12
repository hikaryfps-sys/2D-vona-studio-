package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PointF
import com.example.model.BoneNode
import com.example.model.BoneRole
import com.example.model.PuppetLayer
import com.example.model.PuppetProject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Automatic offline 2D character rig placer.
 * Analyzes character silhouette (both transparent PNG/PSD and solid/white backgrounds via
 * border flood-fill), skin-region face centroid, neck constriction, shoulder span, halo separation,
 * bent/raised arm extremities, and lower-body proportions so red/blue joints land automatically
 * where they belong on any character pose or framing.
 */
object AutoRigEngine {

    private const val ANALYSIS_MAX_DIM = 160

    fun detectAndBuildSkeleton(
        canvasWidth: Int,
        canvasHeight: Int,
        layers: List<PuppetLayer> = emptyList(),
        sourceImage: Bitmap? = null
    ): List<BoneNode> {
        val w = canvasWidth.coerceAtLeast(100)
        val h = canvasHeight.coerceAtLeast(100)
        val fallback = RigEngine.createDefaultSkeleton(w, h)

        val fgBitmap = buildCompositeForegroundBitmap(w, h, layers, sourceImage)
            ?: return fallback

        return try {
            val layerHints = extractLayerHints(w, h, layers)
            detectSkeletonFromBitmap(w, h, fgBitmap, layerHints, fallback)
        } finally {
            if (fgBitmap !== sourceImage && layers.none { it.bitmap === fgBitmap }) {
                fgBitmap.recycle()
            }
        }
    }

    /**
     * Merges a normalized [0..1000] joint coordinate map (e.g. from Gemini Vision) into a full 15-bone skeleton.
     */
    fun buildSkeletonFromNormalizedMap(
        canvasWidth: Int,
        canvasHeight: Int,
        normalizedCoords: Map<BoneRole, PointF>,
        fallback: List<BoneNode> = RigEngine.createDefaultSkeleton(canvasWidth, canvasHeight)
    ): List<BoneNode> {
        val w = canvasWidth.toFloat().coerceAtLeast(100f)
        val h = canvasHeight.toFloat().coerceAtLeast(100f)
        val fallbackMap = fallback.associateBy { it.role }
        return BoneRole.entries.map { role ->
            val fb = fallbackMap.getValue(role)
            val norm = normalizedCoords[role]
            if (norm != null) {
                fb.copy(
                    restX = (norm.x.coerceIn(0.02f, 0.98f) * w),
                    restY = (norm.y.coerceIn(0.02f, 0.98f) * h)
                )
            } else {
                fb
            }
        }
    }

    private fun buildCompositeForegroundBitmap(
        canvasWidth: Int,
        canvasHeight: Int,
        layers: List<PuppetLayer>,
        sourceImage: Bitmap?
    ): Bitmap? {
        val fgLayers = layers.filter { it.visible && !it.isBackground }
        if (fgLayers.size == 1 && fgLayers[0].x == 0f && fgLayers[0].y == 0f &&
            fgLayers[0].bitmap.width == canvasWidth && fgLayers[0].bitmap.height == canvasHeight
        ) {
            return fgLayers[0].bitmap
        }
        if (fgLayers.isNotEmpty()) {
            val out = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            for (l in fgLayers.sortedBy { it.zOrder }) {
                c.drawBitmap(l.bitmap, l.x, l.y, null)
            }
            return out
        }
        return sourceImage ?: layers.firstOrNull { it.visible }?.bitmap
    }

    private fun extractLayerHints(
        canvasWidth: Int,
        canvasHeight: Int,
        layers: List<PuppetLayer>
    ): Map<BoneRole, PointF> {
        if (layers.size <= 1) return emptyMap()
        val hints = mutableMapOf<BoneRole, MutableList<PointF>>()
        val w = canvasWidth.toFloat().coerceAtLeast(1f)
        val h = canvasHeight.toFloat().coerceAtLeast(1f)

        for (layer in layers) {
            if (!layer.visible || layer.isBackground) continue
            val role = RigEngine.inferBoneRoleForLayerName(layer.name)
            val c = computeOpaqueCentroid(layer.bitmap) ?: continue
            val nx = ((layer.x + c.x) / w).coerceIn(0.02f, 0.98f)
            val ny = ((layer.y + c.y) / h).coerceIn(0.02f, 0.98f)
            hints.getOrPut(role) { mutableListOf() }.add(PointF(nx, ny))
        }

        return hints.mapValues { (_, pts) ->
            PointF(
                pts.map { it.x }.average().toFloat(),
                pts.map { it.y }.average().toFloat()
            )
        }
    }

    private fun computeOpaqueCentroid(bmp: Bitmap): PointF? {
        val step = max(1, max(bmp.width, bmp.height) / 48)
        var sumX = 0.0
        var sumY = 0.0
        var count = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                if (Color.alpha(bmp.getPixel(x, y)) > 36) {
                    sumX += x
                    sumY += y
                    count++
                }
                x += step
            }
            y += step
        }
        if (count < 4) return null
        return PointF((sumX / count).toFloat(), (sumY / count).toFloat())
    }

    private fun detectSkeletonFromBitmap(
        canvasWidth: Int,
        canvasHeight: Int,
        bitmap: Bitmap,
        layerHints: Map<BoneRole, PointF>,
        fallback: List<BoneNode>
    ): List<BoneNode> {
        val srcW = bitmap.width.coerceAtLeast(1)
        val srcH = bitmap.height.coerceAtLeast(1)
        val scale = min(1f, ANALYSIS_MAX_DIM.toFloat() / max(srcW, srcH).toFloat())
        val aw = (srcW * scale).toInt().coerceIn(24, ANALYSIS_MAX_DIM)
        val ah = (srcH * scale).toInt().coerceIn(24, ANALYSIS_MAX_DIM)

        val small = if (aw == srcW && ah == srcH) bitmap else Bitmap.createScaledBitmap(bitmap, aw, ah, true)
        val pixels = IntArray(aw * ah)
        small.getPixels(pixels, 0, aw, 0, 0, aw, ah)
        if (small !== bitmap) small.recycle()

        val fgMask = segmentForeground(pixels, aw, ah)

        var minX = aw
        var maxX = -1
        var minY = ah
        var maxY = -1
        var fgCount = 0
        for (y in 0 until ah) {
            for (x in 0 until aw) {
                if (fgMask[y * aw + x]) {
                    fgCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (fgCount < (aw * ah * 0.015f) || maxX <= minX + 3 || maxY <= minY + 5) {
            return buildSkeletonFromNormalizedMap(canvasWidth, canvasHeight, layerHints, fallback)
        }

        val charW = (maxX - minX + 1).toFloat()
        val charH = (maxY - minY + 1).toFloat()

        // 1. Detect face skin centroid first in upper 38% (densest face cluster, ignoring far raised hands)
        val rawFaceLimitY = (minY + charH * 0.38f).toInt().coerceIn(minY + 2, maxY)
        val skinFace = detectFaceSkinCentroid(pixels, fgMask, aw, minX, maxX, minY, rawFaceLimitY)

        // 2. Find head crown Y (separating disconnected or narrow/tilted halo region above the head)
        var headTopY = minY
        val scanHaloLimit = (minY + charH * 0.22f).toInt().coerceIn(minY, maxY)
        var sawTopBlob = false
        var sawGapAfterTop = false
        for (y in minY..scanHaloLimit) {
            val widest = widestContiguousRun(fgMask, aw, y, minX, maxX)
            if (!sawTopBlob && widest.width >= max(2, (charW * 0.05f).toInt())) {
                sawTopBlob = true
            } else if (sawTopBlob && !sawGapAfterTop && widest.width <= max(2, (charW * 0.05f).toInt())) {
                sawGapAfterTop = true
            } else if (sawGapAfterTop && widest.width >= max(4, (charW * 0.14f).toInt())) {
                headTopY = y
                break
            }
        }

        // Handle tilted halo slightly touching hair top row: look for narrow/ring-like top band above wide solid head
        if (headTopY == minY) {
            for (y in minY..scanHaloLimit) {
                val widest = widestContiguousRun(fgMask, aw, y, minX, maxX)
                if (widest.width >= max(4, (charW * 0.18f).toInt())) {
                    headTopY = y
                    break
                }
            }
            if (headTopY - minY < 2) headTopY = minY
        }

        // Halo center detection: if a halo band exists above headTopY, or search top sparse pixels above face
        val haloPoint = if (headTopY > minY + 1) {
            centroidInRegion(fgMask, aw, minX, maxX, minY, headTopY - 1)
        } else if (skinFace != null && skinFace.y - minY > charH * 0.14f) {
            // Check top strip above hair crown (top 9% of char height) for offset ring/halo centroid
            val haloBandBot = (minY + charH * 0.09f).toInt().coerceIn(minY + 1, maxY)
            val topBandCenter = centroidInRegion(fgMask, aw, minX, maxX, minY, haloBandBot)
            if (topBandCenter != null && abs(topBandCenter.x - skinFace.x) > charW * 0.06f) {
                topBandCenter
            } else null
        } else null

        // Find head widest row near face and neck constriction row
        val neckSearchStart = (headTopY + charH * 0.07f).toInt().coerceIn(headTopY + 1, maxY)
        val neckSearchEnd = (headTopY + charH * 0.40f).toInt().coerceIn(neckSearchStart + 1, maxY)
        var headPeakY = neckSearchStart
        var headPeakWidth = 0
        for (y in neckSearchStart..((headTopY + charH * 0.25f).toInt().coerceIn(neckSearchStart, neckSearchEnd))) {
            val run = runNearX(fgMask, aw, y, minX, maxX, skinFace?.x ?: ((minX + maxX) / 2f))
            if (run.width > headPeakWidth) {
                headPeakWidth = run.width
                headPeakY = y
            }
        }

        val anchorHeadX = skinFace?.x ?: runNearX(fgMask, aw, headPeakY, minX, maxX, (minX + maxX) / 2f).centerX
        val headY = skinFace?.y ?: (headTopY + (neckSearchEnd - headTopY) * 0.40f)

        var neckY = ((headY + charH * 0.11f).toInt()).coerceIn(headPeakY + 1, neckSearchEnd)
        var minNeckWidth = Int.MAX_VALUE
        val neckMinStart = (headY + charH * 0.04f).toInt().coerceIn(headPeakY + 1, neckSearchEnd)
        for (y in neckMinStart..neckSearchEnd) {
            val run = runNearX(fgMask, aw, y, minX, maxX, anchorHeadX)
            if (run.width in 2 until minNeckWidth) {
                minNeckWidth = run.width
                neckY = y
            }
        }
        val neckRun = runNearX(fgMask, aw, neckY, minX, maxX, anchorHeadX)
        val neckX = if (neckRun.width > 0) (anchorHeadX * 0.55f + neckRun.centerX * 0.45f) else anchorHeadX

        // 3. Shoulders & Chest & Pelvis
        val shoulderSearchEnd = (neckY + charH * 0.16f).toInt().coerceIn(neckY + 1, maxY)
        var shoulderY = (neckY + charH * 0.06f).toInt().coerceIn(neckY + 1, shoulderSearchEnd)
        var bestShoulderW = 0
        var torsoLeft = (neckX - charW * 0.18f).toInt()
        var torsoRight = (neckX + charW * 0.18f).toInt()
        val shoulderBandLimit = (charW * 0.42f)

        for (y in (neckY + 1)..shoulderSearchEnd) {
            val run = runNearX(fgMask, aw, y, minX, maxX, neckX)
            if (run.width > bestShoulderW && run.width <= (charW * 0.78f)) {
                bestShoulderW = run.width
                shoulderY = y
                val halfClamp = shoulderBandLimit.toInt().coerceAtLeast(4)
                torsoLeft = max(run.start, (neckX - halfClamp).toInt())
                torsoRight = min(run.end, (neckX + halfClamp).toInt())
            }
        }

        val chestY = (shoulderY + charH * 0.10f).coerceIn(shoulderY.toFloat(), maxY - charH * 0.25f)
        val chestRun = runNearX(fgMask, aw, chestY.toInt().coerceIn(0, ah - 1), minX, maxX, neckX)
        val chestX = if (chestRun.width > 0) (neckX * 0.35f + chestRun.centerX * 0.65f) else neckX

        val halfShoulderSpan = ((torsoRight - torsoLeft) * 0.36f).coerceIn(charW * 0.10f, charW * 0.28f)
        val shoulderLX = (chestX - halfShoulderSpan).coerceIn(minX.toFloat(), maxX.toFloat())
        val shoulderRX = (chestX + halfShoulderSpan).coerceIn(minX.toFloat(), maxX.toFloat())
        val shoulderJointY = (shoulderY + charH * 0.02f).coerceAtMost(chestY)

        // Pelvis / waist centroid
        val pelvisMinY = (chestY + charH * 0.14f).toInt().coerceIn(shoulderY + 2, maxY)
        val pelvisMaxY = (chestY + charH * 0.36f).toInt().coerceIn(pelvisMinY + 1, maxY)
        val pelvisCentroid = centroidInRegion(
            fgMask, aw,
            (chestX - charW * 0.24f).toInt().coerceIn(minX, maxX),
            (chestX + charW * 0.24f).toInt().coerceIn(minX, maxX),
            pelvisMinY,
            pelvisMaxY
        )
        val pelvisX = pelvisCentroid?.x ?: chestX
        val pelvisY = pelvisCentroid?.y ?: (chestY + charH * 0.22f).coerceAtMost(maxY - charH * 0.14f)

        // 4. Left and Right Arms (adapts to raised arms, bent salutes, or lowered hands while ignoring skirt/head core)
        val armTopBound = (headTopY + charH * 0.02f).toInt().coerceIn(minY, maxY)
        val armBotBound = (pelvisY + charH * 0.05f).toInt().coerceIn(armTopBound + 2, maxY)

        val (elbowL, wristL) = detectArmJoints(
            fgMask = fgMask,
            aw = aw,
            shoulder = PointF(shoulderLX, shoulderJointY),
            chestX = chestX,
            headX = anchorHeadX,
            halfShoulderSpan = halfShoulderSpan,
            torsoEdgeX = shoulderLX - charW * 0.03f,
            isLeftSide = true,
            minX = minX,
            maxX = maxX,
            minY = armTopBound,
            maxY = armBotBound,
            charW = charW,
            charH = charH
        )

        val (elbowR, wristR) = detectArmJoints(
            fgMask = fgMask,
            aw = aw,
            shoulder = PointF(shoulderRX, shoulderJointY),
            chestX = chestX,
            headX = anchorHeadX,
            halfShoulderSpan = halfShoulderSpan,
            torsoEdgeX = shoulderRX + charW * 0.03f,
            isLeftSide = false,
            minX = minX,
            maxX = maxX,
            minY = armTopBound,
            maxY = armBotBound,
            charW = charW,
            charH = charH
        )

        // 5. Hips and Knees (adapts to 3/4 portrait vs full-body framing)
        val hipY = (pelvisY + charH * 0.05f).coerceAtMost(maxY - charH * 0.08f)
        val hipSpread = (halfShoulderSpan * 0.62f).coerceIn(charW * 0.05f, charW * 0.18f)
        val hipL = PointF((pelvisX - hipSpread).coerceIn(minX.toFloat(), maxX.toFloat()), hipY)
        val hipR = PointF((pelvisX + hipSpread).coerceIn(minX.toFloat(), maxX.toFloat()), hipY)

        val remainingLower = (maxY - hipY).coerceAtLeast(charH * 0.06f)
        val kneeBandTop = (hipY + remainingLower * 0.30f).toInt().coerceIn(0, maxY)
        val kneeBandBot = (hipY + remainingLower * 0.72f).toInt().coerceIn(kneeBandTop, maxY)
        val kneeLCentroid = centroidInRegion(
            fgMask, aw,
            (pelvisX - charW * 0.25f).toInt().coerceIn(minX, maxX),
            pelvisX.toInt().coerceIn(minX, maxX),
            kneeBandTop,
            kneeBandBot
        )
        val kneeRCentroid = centroidInRegion(
            fgMask, aw,
            pelvisX.toInt().coerceIn(minX, maxX),
            (pelvisX + charW * 0.25f).toInt().coerceIn(minX, maxX),
            kneeBandTop,
            kneeBandBot
        )
        val defaultKneeY = (hipY + remainingLower * 0.50f).coerceAtMost(maxY - charH * 0.03f)
        val kneeL = PointF(kneeLCentroid?.x ?: (hipL.x - charW * 0.01f), kneeLCentroid?.y ?: defaultKneeY)
        val kneeR = PointF(kneeRCentroid?.x ?: (hipR.x + charW * 0.01f), kneeRCentroid?.y ?: defaultKneeY)

        // Halo fallback if connected directly to head silhouette
        val haloFinal = haloPoint ?: PointF(
            anchorHeadX,
            (headTopY - charH * 0.05f).coerceAtLeast(max(1f, minY.toFloat()))
        )

        // Map analysis coords [0..aw, 0..ah] -> normalized [0..1] and blend with multi-layer hints if present
        fun toNorm(pt: PointF): PointF = PointF(
            (pt.x / aw.toFloat()).coerceIn(0.02f, 0.98f),
            (pt.y / ah.toFloat()).coerceIn(0.02f, 0.98f)
        )

        val detectedNorm = mutableMapOf(
            BoneRole.HALO_CENTER to toNorm(haloFinal),
            BoneRole.HEAD to toNorm(PointF(anchorHeadX, headY)),
            BoneRole.NECK to toNorm(PointF(neckX, neckY.toFloat())),
            BoneRole.CHEST to toNorm(PointF(chestX, chestY)),
            BoneRole.PELVIS to toNorm(PointF(pelvisX, pelvisY)),
            BoneRole.SHOULDER_L to toNorm(PointF(shoulderLX, shoulderJointY)),
            BoneRole.ELBOW_L to toNorm(elbowL),
            BoneRole.WRIST_L to toNorm(wristL),
            BoneRole.SHOULDER_R to toNorm(PointF(shoulderRX, shoulderJointY)),
            BoneRole.ELBOW_R to toNorm(elbowR),
            BoneRole.WRIST_R to toNorm(wristR),
            BoneRole.HIP_L to toNorm(hipL),
            BoneRole.KNEE_L to toNorm(kneeL),
            BoneRole.HIP_R to toNorm(hipR),
            BoneRole.KNEE_R to toNorm(kneeR)
        )

        // Refine using explicit named layer centroids if multi-layer PSD/AI layers exist
        layerHints[BoneRole.HALO_CENTER]?.let { detectedNorm[BoneRole.HALO_CENTER] = it }
        layerHints[BoneRole.HEAD]?.let { hint ->
            val cur = detectedNorm.getValue(BoneRole.HEAD)
            detectedNorm[BoneRole.HEAD] = PointF(cur.x * 0.35f + hint.x * 0.65f, cur.y * 0.35f + hint.y * 0.65f)
        }
        layerHints[BoneRole.CHEST]?.let { hint ->
            val cur = detectedNorm.getValue(BoneRole.CHEST)
            detectedNorm[BoneRole.CHEST] = PointF(cur.x * 0.35f + hint.x * 0.65f, cur.y * 0.35f + hint.y * 0.65f)
        }
        layerHints[BoneRole.PELVIS]?.let { hint ->
            val cur = detectedNorm.getValue(BoneRole.PELVIS)
            detectedNorm[BoneRole.PELVIS] = PointF(cur.x * 0.35f + hint.x * 0.65f, cur.y * 0.35f + hint.y * 0.65f)
        }

        return buildSkeletonFromNormalizedMap(canvasWidth, canvasHeight, detectedNorm, fallback)
    }

    /**
     * Segments character foreground from either alpha-transparent background OR solid/white/gradient
     * outer background via fast 4-edge BFS flood-fill.
     */
    private fun segmentForeground(pixels: IntArray, w: Int, h: Int): BooleanArray {
        val total = w * h
        var transparentCount = 0
        for (p in pixels) {
            if (Color.alpha(p) <= 32) transparentCount++
        }
        if (transparentCount >= total * 0.12f) {
            return BooleanArray(total) { i -> Color.alpha(pixels[i]) > 32 }
        }

        // Solid/opaque background (e.g. white JPG or studio backdrop): sample 4 corners
        val cornerIndices = listOf(0, w - 1, (h - 1) * w, (h - 1) * w + (w - 1))
        var bgR = 0
        var bgG = 0
        var bgB = 0
        for (ci in cornerIndices) {
            val c = pixels[ci]
            bgR += Color.red(c)
            bgG += Color.green(c)
            bgB += Color.blue(c)
        }
        bgR /= 4
        bgG /= 4
        bgB /= 4

        val visitedBg = BooleanArray(total)
        val queue = IntArray(total)
        var qHead = 0
        var qTail = 0

        fun isCornerBg(idx: Int): Boolean {
            val c = pixels[idx]
            val dr = Color.red(c) - bgR
            val dg = Color.green(c) - bgG
            val db = Color.blue(c) - bgB
            return (dr * dr + dg * dg + db * db) <= 44 * 44
        }

        fun tryEnqueue(idx: Int) {
            if (!visitedBg[idx] && isCornerBg(idx)) {
                visitedBg[idx] = true
                queue[qTail++] = idx
            }
        }

        for (x in 0 until w) {
            tryEnqueue(x)
            tryEnqueue((h - 1) * w + x)
        }
        for (y in 0 until h) {
            tryEnqueue(y * w)
            tryEnqueue(y * w + (w - 1))
        }

        while (qHead < qTail) {
            val cur = queue[qHead++]
            val cx = cur % w
            val cy = cur / w
            if (cx > 0) tryEnqueue(cur - 1)
            if (cx + 1 < w) tryEnqueue(cur + 1)
            if (cy > 0) tryEnqueue(cur - w)
            if (cy + 1 < h) tryEnqueue(cur + w)
        }

        val fg = BooleanArray(total) { i -> !visitedBg[i] }
        val fgCount = fg.count { it }
        if (fgCount in (total * 0.02f).toInt()..(total * 0.96f).toInt()) {
            return fg
        }
        // Threshold fallback
        return BooleanArray(total) { i -> !isCornerBg(i) }
    }

    private data class SpanRun(val start: Int, val end: Int, val width: Int) {
        val centerX: Float get() = (start + end) * 0.5f
    }

    private fun widestContiguousRun(mask: BooleanArray, w: Int, y: Int, minX: Int, maxX: Int): SpanRun {
        var bestStart = minX
        var bestEnd = minX - 1
        var bestW = 0
        var curStart = -1
        val rowOff = y * w
        for (x in minX..maxX) {
            if (mask[rowOff + x]) {
                if (curStart == -1) curStart = x
            } else if (curStart != -1) {
                val cw = x - curStart
                if (cw > bestW) {
                    bestW = cw
                    bestStart = curStart
                    bestEnd = x - 1
                }
                curStart = -1
            }
        }
        if (curStart != -1) {
            val cw = (maxX + 1) - curStart
            if (cw > bestW) {
                bestW = cw
                bestStart = curStart
                bestEnd = maxX
            }
        }
        return SpanRun(bestStart, bestEnd, bestW)
    }

    private fun runNearX(mask: BooleanArray, w: Int, y: Int, minX: Int, maxX: Int, targetX: Float): SpanRun {
        var best: SpanRun? = null
        var bestScore = Float.NEGATIVE_INFINITY
        var curStart = -1
        val rowOff = y * w
        for (x in minX..maxX) {
            if (mask[rowOff + x]) {
                if (curStart == -1) curStart = x
            } else if (curStart != -1) {
                val cw = x - curStart
                val cx = (curStart + x - 1) * 0.5f
                val score = cw - abs(cx - targetX) * 0.9f
                if (score > bestScore) {
                    bestScore = score
                    best = SpanRun(curStart, x - 1, cw)
                }
                curStart = -1
            }
        }
        if (curStart != -1) {
            val cw = (maxX + 1) - curStart
            val cx = (curStart + maxX) * 0.5f
            val score = cw - abs(cx - targetX) * 0.9f
            if (score > bestScore) {
                best = SpanRun(curStart, maxX, cw)
            }
        }
        return best ?: SpanRun(targetX.toInt(), targetX.toInt(), 0)
    }

    private fun detectFaceSkinCentroid(
        pixels: IntArray,
        fgMask: BooleanArray,
        w: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int
    ): PointF? {
        if (maxX < minX || maxY < minY) return null
        val rw = maxX - minX + 1
        val rh = maxY - minY + 1
        val skinMask = BooleanArray(rw * rh)
        var totalSkin = 0

        for (y in minY..maxY) {
            val rowOff = y * w
            val localOff = (y - minY) * rw
            for (x in minX..maxX) {
                val idx = rowOff + x
                if (!fgMask[idx]) continue
                val c = pixels[idx]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                // Anime/illustration skin tone heuristic (warm peach/fair/tan, low blue saturation)
                val isWarmSkin = r >= 155 && g >= 110 && b >= 85 &&
                    (r - b) in 8..105 && r >= g - 4 && g >= b - 12 &&
                    !(r > 246 && g > 246 && b > 246)
                if (isWarmSkin) {
                    skinMask[localOff + (x - minX)] = true
                    totalSkin++
                }
            }
        }
        if (totalSkin < 8) return null

        val visited = BooleanArray(rw * rh)
        val queue = IntArray(rw * rh)
        var bestClusterScore = -1f
        var bestCx = 0f
        var bestCy = 0f

        for (i in skinMask.indices) {
            if (!skinMask[i] || visited[i]) continue
            var head = 0
            var tail = 0
            visited[i] = true
            queue[tail++] = i

            var sumX = 0.0
            var sumY = 0.0
            var count = 0
            while (head < tail) {
                val cur = queue[head++]
                val lx = cur % rw
                val ly = cur / rw
                sumX += (minX + lx)
                sumY += (minY + ly)
                count++

                if (lx > 0 && skinMask[cur - 1] && !visited[cur - 1]) {
                    visited[cur - 1] = true; queue[tail++] = cur - 1
                }
                if (lx + 1 < rw && skinMask[cur + 1] && !visited[cur + 1]) {
                    visited[cur + 1] = true; queue[tail++] = cur + 1
                }
                if (ly > 0 && skinMask[cur - rw] && !visited[cur - rw]) {
                    visited[cur - rw] = true; queue[tail++] = cur - rw
                }
                if (ly + 1 < rh && skinMask[cur + rw] && !visited[cur + rw]) {
                    visited[cur + rw] = true; queue[tail++] = cur + rw
                }
            }

            if (count >= 6) {
                val cy = (sumY / count).toFloat()
                // Favor large clusters in the upper 70% of the search band (the face rather than a hand)
                val upperBias = 1.25f - ((cy - minY) / rh.toFloat().coerceAtLeast(1f)) * 0.45f
                val score = count * upperBias
                if (score > bestClusterScore) {
                    bestClusterScore = score
                    bestCx = (sumX / count).toFloat()
                    bestCy = cy
                }
            }
        }

        return if (bestClusterScore > 0f) PointF(bestCx, bestCy) else null
    }

    private fun centroidInRegion(
        fgMask: BooleanArray,
        w: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int
    ): PointF? {
        if (maxX < minX || maxY < minY) return null
        var sumX = 0.0
        var sumY = 0.0
        var count = 0
        for (y in minY..maxY) {
            val off = y * w
            for (x in minX..maxX) {
                if (fgMask[off + x]) {
                    sumX += x
                    sumY += y
                    count++
                }
            }
        }
        if (count < 3) return null
        return PointF((sumX / count).toFloat(), (sumY / count).toFloat())
    }

    private fun detectArmJoints(
        fgMask: BooleanArray,
        aw: Int,
        shoulder: PointF,
        chestX: Float,
        headX: Float,
        halfShoulderSpan: Float,
        torsoEdgeX: Float,
        isLeftSide: Boolean,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int,
        charW: Float,
        charH: Float
    ): Pair<PointF, PointF> {
        val reachCandidates = mutableListOf<PointF>()
        val xStart = if (isLeftSide) minX else torsoEdgeX.toInt().coerceIn(minX, maxX)
        val xEnd = if (isLeftSide) torsoEdgeX.toInt().coerceIn(minX, maxX) else maxX

        var bestWrist = PointF(
            if (isLeftSide) shoulder.x - charW * 0.14f else shoulder.x + charW * 0.14f,
            shoulder.y + charH * 0.22f
        )
        var bestScore = 0f

        for (y in minY..maxY) {
            val off = y * aw
            val coreCenter = if (y < shoulder.y) headX else chestX
            val coreRun = runNearX(fgMask, aw, y, minX, maxX, coreCenter)
            val isUpperArmZone = y <= shoulder.y + charH * 0.14f

            for (x in xStart..xEnd) {
                if (!fgMask[off + x]) continue
                val inCoreRun = x in coreRun.start..coreRun.end
                val distFromCoreCenter = abs(x - coreCenter)

                // Above shoulder: skip the head/hair crown run itself so only raised arms are considered
                if (y < shoulder.y && (inCoreRun || distFromCoreCenter < charW * 0.16f)) continue
                // Below upper chest: skip skirt/torso core unless detached or clearly outside shoulder span
                if (!isUpperArmZone && inCoreRun && distFromCoreCenter < halfShoulderSpan * 1.45f) continue

                val dx = x - shoulder.x
                val dy = y - shoulder.y
                val dist = hypot(dx, dy)
                if (dist < charH * 0.05f) continue

                val lateralGain = abs(x - torsoEdgeX) * 0.70f
                val detachedBonus = if (!inCoreRun) charW * 0.14f else 0f
                val score = dist + lateralGain + detachedBonus
                if (score > bestScore) {
                    bestScore = score
                    bestWrist = PointF(x.toFloat(), y.toFloat())
                }
                reachCandidates.add(PointF(x.toFloat(), y.toFloat()))
            }
        }

        if (bestScore < charH * 0.07f || reachCandidates.size < 4) {
            val dir = if (isLeftSide) -1f else 1f
            val elbowFallback = PointF(
                (shoulder.x + dir * charW * 0.08f).coerceIn(minX.toFloat(), maxX.toFloat()),
                (shoulder.y + charH * 0.11f).coerceAtMost(maxY.toFloat())
            )
            val wristFallback = PointF(
                (shoulder.x + dir * charW * 0.12f).coerceIn(minX.toFloat(), maxX.toFloat()),
                (shoulder.y + charH * 0.21f).coerceAtMost(maxY.toFloat())
            )
            return elbowFallback to wristFallback
        }

        // Pull wrist 12% inward from fingertip extremity so the red joint sits on the wrist/hand center
        val wrist = PointF(
            shoulder.x + (bestWrist.x - shoulder.x) * 0.88f,
            shoulder.y + (bestWrist.y - shoulder.y) * 0.88f
        )

        // Find elbow bend point (greatest perpendicular offset around the middle third of shoulder->wrist)
        val segDx = wrist.x - shoulder.x
        val segDy = wrist.y - shoulder.y
        val segLen = hypot(segDx, segDy).coerceAtLeast(1f)
        val midX = (shoulder.x + wrist.x) * 0.5f
        val midY = (shoulder.y + wrist.y) * 0.5f

        var bestElbow = PointF(midX, midY)
        var maxBendScore = 0f
        for (pt in reachCandidates) {
            val proj = ((pt.x - shoulder.x) * segDx + (pt.y - shoulder.y) * segDy) / (segLen * segLen)
            if (proj !in 0.22f..0.78f) continue
            val perp = abs((pt.x - shoulder.x) * segDy - (pt.y - shoulder.y) * segDx) / segLen
            val outwardBonus = if (isLeftSide) (shoulder.x - pt.x) * 0.25f else (pt.x - shoulder.x) * 0.25f
            val bendScore = perp + outwardBonus
            if (bendScore > maxBendScore && perp <= segLen * 0.85f) {
                maxBendScore = bendScore
                bestElbow = pt
            }
        }

        // Blend candidate elbow slightly toward mid-joint to keep anatomical smoothness
        val elbow = PointF(
            bestElbow.x * 0.65f + midX * 0.35f,
            bestElbow.y * 0.65f + midY * 0.35f
        )
        return elbow to wrist
    }
}
