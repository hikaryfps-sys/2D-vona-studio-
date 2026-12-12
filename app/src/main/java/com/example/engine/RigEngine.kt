package com.example.engine

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import com.example.model.BoneNode
import com.example.model.BoneRole
import com.example.model.InterpolationCurve
import com.example.model.Keyframe
import com.example.model.PhysicsConfig
import com.example.model.PuppetLayer
import com.example.model.PuppetProject
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

data class BoneTransformState(
    val bone: BoneNode,
    val worldMatrix: Matrix,
    val worldPos: PointF,
    val worldRotationDeg: Float,
    val localOffsetX: Float,
    val localOffsetY: Float,
    val localRotationDeg: Float
)

data class LayerRenderState(
    val layer: PuppetLayer,
    val worldMatrix: Matrix,
    val worldPivot: PointF,
    val worldDirectionTip: PointF
)

data class EvaluatedPose(
    val frame: Int,
    val boneStates: Map<String, BoneTransformState>,
    val layerStates: List<LayerRenderState>
)

/**
 * Forward-kinematics skeleton solver, keyframe curve interpolator,
 * and deterministic frame-coherent spring/breathing/halo/wind physics engine.
 */
object RigEngine {

    fun createDefaultSkeleton(canvasWidth: Int, canvasHeight: Int): List<BoneNode> {
        val w = canvasWidth.toFloat().coerceAtLeast(100f)
        val h = canvasHeight.toFloat().coerceAtLeast(100f)
        val idByRole = BoneRole.entries.associateWith { "bone_${it.name.lowercase()}" }

        val coords = mapOf(
            BoneRole.PELVIS to (0.50f * w to 0.56f * h),
            BoneRole.CHEST to (0.50f * w to 0.40f * h),
            BoneRole.NECK to (0.50f * w to 0.29f * h),
            BoneRole.HEAD to (0.50f * w to 0.20f * h),
            BoneRole.HALO_CENTER to (0.50f * w to 0.08f * h),
            BoneRole.SHOULDER_L to (0.39f * w to 0.34f * h),
            BoneRole.ELBOW_L to (0.29f * w to 0.45f * h),
            BoneRole.WRIST_L to (0.24f * w to 0.56f * h),
            BoneRole.SHOULDER_R to (0.61f * w to 0.34f * h),
            BoneRole.ELBOW_R to (0.71f * w to 0.45f * h),
            BoneRole.WRIST_R to (0.76f * w to 0.56f * h),
            BoneRole.HIP_L to (0.43f * w to 0.59f * h),
            BoneRole.KNEE_L to (0.42f * w to 0.77f * h),
            BoneRole.HIP_R to (0.57f * w to 0.59f * h),
            BoneRole.KNEE_R to (0.58f * w to 0.77f * h)
        )

        return BoneRole.entries.map { role ->
            val (rx, ry) = coords[role] ?: (0.5f * w to 0.5f * h)
            BoneNode(
                id = idByRole.getValue(role),
                name = role.displayName,
                role = role,
                parentId = role.defaultParentRole?.let { idByRole[it] },
                restX = rx,
                restY = ry
            )
        }
    }

    fun inferBoneRoleForLayerName(name: String): BoneRole {
        val n = name.lowercase()
        return when {
            "halo" in n -> BoneRole.HALO_CENTER
            "cheveu" in n || "hair" in n || "mèche" in n || "meche" in n ||
                "visage" in n || "face" in n || "head" in n || "tête" in n || "tete" in n ||
                "oreille" in n || "ear" in n -> BoneRole.HEAD
            "bras gauche" in n || "arm_left" in n || "arm left" in n || "gauche" in n && "bras" in n -> BoneRole.SHOULDER_L
            "avant-bras g" in n || "coude g" in n -> BoneRole.ELBOW_L
            "main g" in n || "poignet g" in n -> BoneRole.WRIST_L
            "bras droit" in n || "arm_right" in n || "arm right" in n || "droit" in n && "bras" in n -> BoneRole.SHOULDER_R
            "avant-bras d" in n || "coude d" in n -> BoneRole.ELBOW_R
            "main d" in n || "poignet d" in n -> BoneRole.WRIST_R
            "jambe g" in n -> BoneRole.HIP_L
            "jambe d" in n -> BoneRole.HIP_R
            "bassin" in n || "pelvis" in n || "jupe" in n || "jambes" in n || "legs" in n -> BoneRole.PELVIS
            "buste" in n || "torso" in n || "poitrine" in n || "chest" in n || "corps" in n -> BoneRole.CHEST
            else -> BoneRole.CHEST
        }
    }

    fun autoBindLayersToBones(
        layers: List<PuppetLayer>,
        bones: List<BoneNode>
    ): List<PuppetLayer> {
        if (bones.isEmpty()) return layers
        val boneByRole = bones.associateBy { it.role }
        val rootBone = boneByRole[BoneRole.PELVIS] ?: bones.first()
        return layers.map { layer ->
            if (layer.isBackground) {
                layer.copy(parentBoneId = null)
            } else {
                val existing = bones.find { it.id == layer.parentBoneId }
                val targetBone = existing ?: boneByRole[inferBoneRoleForLayerName(layer.name)] ?: rootBone
                layer.copy(
                    parentBoneId = targetBone.id,
                    pivotX = targetBone.restX,
                    pivotY = targetBone.restY
                )
            }
        }
    }

    fun evaluateCurve(t: Float, curve: InterpolationCurve): Float {
        val x = t.coerceIn(0f, 1f)
        return when (curve) {
            InterpolationCurve.LINEAR -> x
            InterpolationCurve.EASE -> {
                if (x < 0.5f) 4f * x * x * x
                else 1f - (-2f * x + 2f).pow(3) / 2f
            }
            InterpolationCurve.S_CURVE -> {
                x * x * x * (x * (x * 6f - 15f) + 10f)
            }
            InterpolationCurve.SPRING -> {
                if (x <= 0f) 0f
                else if (x >= 1f) 1f
                else {
                    val decay = exp(-5.5f * x)
                    val osc = cos(11f * x)
                    val endVal = 1f - exp(-5.5f) * cos(11f)
                    ((1f - decay * osc) / endVal)
                }
            }
        }
    }

    /**
     * Computes deterministic spring oscillation (angle in degrees) for hair/accessories at a given frame,
     * integrating head motion + wind velocity + damping over frames 0..frame.
     */
    private fun computeHairSpringAngle(
        frame: Int,
        fps: Int,
        keyframes: List<Keyframe>,
        headBoneId: String?,
        physics: PhysicsConfig
    ): Float {
        if (!physics.springEnabled) return 0f
        val dt = 1f / fps.coerceAtLeast(1)
        val stiffness = (physics.hairSpringStrength * 45f).coerceAtLeast(4f)
        val dampingCoeff = ((1f - physics.damping * 0.85f) * 14f).coerceIn(1.2f, 14f)

        var angle = 0f
        var velocity = 0f
        var prevHeadX = 0f
        var prevHeadRot = 0f

        for (f in 0..frame) {
            val tSec = f * dt
            val headPose = if (headBoneId != null) {
                sampleBoneKeyframes(headBoneId, f, keyframes)
            } else {
                SampledBoneValues(0f, 0f, 0f, 1f, 1f)
            }
            val headDx = if (f == 0) 0f else (headPose.offsetX - prevHeadX)
            val headDrot = if (f == 0) 0f else (headPose.rotationDeg - prevHeadRot)
            prevHeadX = headPose.offsetX
            prevHeadRot = headPose.rotationDeg

            val windForce = physics.windVelocity * (
                sin(tSec * 2.8f) * 12f +
                    cos(tSec * 4.7f) * 5f +
                    6f
                )
            val inertiaForce = (-headDx * 1.4f - headDrot * 1.8f) * physics.hairSpringStrength
            val targetAngle = windForce * physics.hairSpringStrength

            val accel = stiffness * (targetAngle - angle) - dampingCoeff * velocity + inertiaForce * 12f
            velocity += accel * dt
            angle += velocity * dt
        }
        return angle.coerceIn(-28f, 28f)
    }

    private data class SampledBoneValues(
        val offsetX: Float,
        val offsetY: Float,
        val rotationDeg: Float,
        val scaleX: Float,
        val scaleY: Float
    )

    private fun sampleBoneKeyframes(
        boneId: String,
        frame: Int,
        keyframes: List<Keyframe>
    ): SampledBoneValues {
        val list = keyframes.filter { it.targetBoneId == boneId }.sortedBy { it.frame }
        if (list.isEmpty()) return SampledBoneValues(0f, 0f, 0f, 1f, 1f)
        if (frame <= list.first().frame) {
            val k = list.first()
            return SampledBoneValues(k.offsetX, k.offsetY, k.rotationDeg, k.scaleX, k.scaleY)
        }
        if (frame >= list.last().frame) {
            val k = list.last()
            return SampledBoneValues(k.offsetX, k.offsetY, k.rotationDeg, k.scaleX, k.scaleY)
        }

        val prev = list.last { it.frame <= frame }
        val next = list.first { it.frame >= frame }
        if (prev.frame == next.frame) {
            return SampledBoneValues(prev.offsetX, prev.offsetY, prev.rotationDeg, prev.scaleX, prev.scaleY)
        }
        val rawT = (frame - prev.frame).toFloat() / (next.frame - prev.frame).toFloat()
        val t = evaluateCurve(rawT, next.curve)

        return SampledBoneValues(
            offsetX = lerp(prev.offsetX, next.offsetX, t),
            offsetY = lerp(prev.offsetY, next.offsetY, t),
            rotationDeg = lerp(prev.rotationDeg, next.rotationDeg, t),
            scaleX = lerp(prev.scaleX, next.scaleX, t),
            scaleY = lerp(prev.scaleY, next.scaleY, t)
        )
    }

    fun evaluatePose(project: PuppetProject, frame: Int): EvaluatedPose {
        val clampedFrame = frame.coerceIn(0, project.totalFrames)
        val tSec = clampedFrame.toFloat() / project.fps.coerceAtLeast(1).toFloat()
        val phys = project.physics

        val headBone = project.bones.find { it.role == BoneRole.HEAD }
        val hairSpringDeg = computeHairSpringAngle(
            frame = clampedFrame,
            fps = project.fps,
            keyframes = project.keyframes,
            headBoneId = headBone?.id,
            physics = phys
        )

        val breathCycle = sin(tSec * 2.2f * PI.toFloat())
        val breathAmp = if (phys.springEnabled) phys.breathingAmplitude else 0f

        // Topological sort (parents before children)
        val orderedBones = topologicalSortBones(project.bones)
        val boneStates = LinkedHashMap<String, BoneTransformState>(orderedBones.size)

        for (bone in orderedBones) {
            val sampled = sampleBoneKeyframes(bone.id, clampedFrame, project.keyframes)

            var extraX = 0f
            var extraY = 0f
            var extraRot = 0f

            if (phys.springEnabled) {
                when (bone.role) {
                    BoneRole.CHEST -> {
                        extraY -= breathCycle * 4.5f * breathAmp
                    }
                    BoneRole.SHOULDER_L -> {
                        extraY -= breathCycle * 3.0f * breathAmp
                        extraRot += breathCycle * 1.4f * breathAmp
                    }
                    BoneRole.SHOULDER_R -> {
                        extraY -= breathCycle * 3.0f * breathAmp
                        extraRot -= breathCycle * 1.4f * breathAmp
                    }
                    BoneRole.HEAD -> {
                        extraRot += breathCycle * 1.1f * breathAmp
                    }
                    BoneRole.HALO_CENTER -> {
                        extraY += sin(tSec * 2.5f) * 3.5f
                        extraRot += tSec * phys.haloRotationSpeed
                    }
                    else -> Unit
                }
            }

            val totalOx = sampled.offsetX + extraX
            val totalOy = sampled.offsetY + extraY
            val totalRot = sampled.rotationDeg + extraRot

            val localMat = Matrix().apply {
                postTranslate(-bone.restX, -bone.restY)
                postScale(sampled.scaleX, sampled.scaleY)
                postRotate(totalRot)
                postTranslate(bone.restX + totalOx, bone.restY + totalOy)
            }

            val worldMat = Matrix()
            val parentState = bone.parentId?.let { boneStates[it] }
            if (parentState != null) {
                worldMat.set(parentState.worldMatrix)
                worldMat.preConcat(localMat)
            } else {
                worldMat.set(localMat)
            }

            val pts = floatArrayOf(bone.restX, bone.restY)
            worldMat.mapPoints(pts)

            val totalWorldRot = (parentState?.worldRotationDeg ?: 0f) + totalRot

            boneStates[bone.id] = BoneTransformState(
                bone = bone,
                worldMatrix = worldMat,
                worldPos = PointF(pts[0], pts[1]),
                worldRotationDeg = totalWorldRot,
                localOffsetX = totalOx,
                localOffsetY = totalOy,
                localRotationDeg = totalRot
            )
        }

        val sortedLayers = project.layers.sortedBy { it.zOrder }
        val layerStates = sortedLayers.mapIndexed { idx, layer ->
            if (layer.isBackground || layer.parentBoneId == null) {
                val mat = Matrix().apply { postTranslate(layer.x, layer.y) }
                val pivot = PointF(layer.pivotX, layer.pivotY)
                val tip = PointF(layer.pivotX, layer.pivotY - 40f)
                LayerRenderState(layer, mat, pivot, tip)
            } else {
                val boneState = boneStates[layer.parentBoneId]
                val mat = Matrix()
                if (boneState != null) {
                    mat.set(boneState.worldMatrix)
                }

                // Hair/accessory secondary spring lag + halo extra spin if bound to non-halo bone
                var extraLayerRot = 0f
                if (phys.springEnabled) {
                    if (layer.isHairOrAccessory) {
                        val phaseOffset = (idx % 3) * 0.18f
                        extraLayerRot += hairSpringDeg * (0.85f + phaseOffset)
                    } else if (layer.isHalo && boneState?.bone?.role != BoneRole.HALO_CENTER) {
                        extraLayerRot += tSec * phys.haloRotationSpeed
                    }
                }

                if (extraLayerRot != 0f) {
                    val localSpring = Matrix().apply {
                        postTranslate(-layer.pivotX, -layer.pivotY)
                        postRotate(extraLayerRot)
                        postTranslate(layer.pivotX, layer.pivotY)
                    }
                    mat.preConcat(localSpring)
                }

                val pivotPts = floatArrayOf(layer.pivotX, layer.pivotY)
                mat.mapPoints(pivotPts)

                // Direction guide point 48px "up" from pivot in layer local space, so blue arrows follow the piece
                val dirPts = floatArrayOf(layer.pivotX, layer.pivotY - 48f)
                mat.mapPoints(dirPts)

                // Finally prepend layer's image placement translation (layer.x, layer.y)
                mat.preTranslate(layer.x, layer.y)

                LayerRenderState(
                    layer = layer,
                    worldMatrix = mat,
                    worldPivot = PointF(pivotPts[0], pivotPts[1]),
                    worldDirectionTip = PointF(dirPts[0], dirPts[1])
                )
            }
        }

        return EvaluatedPose(
            frame = clampedFrame,
            boneStates = boneStates,
            layerStates = layerStates
        )
    }

    /**
     * Renders a single frame of the puppet project into a Bitmap of size (targetW x targetH)
     * for PNG / GIF / MP4 export.
     */
    fun renderFrameToBitmap(
        project: PuppetProject,
        frame: Int,
        targetWidth: Int = project.canvasWidth,
        targetHeight: Int = project.canvasHeight,
        transparentBackground: Boolean = true,
        backgroundColor: Int = 0xFF181B21.toInt()
    ): android.graphics.Bitmap {
        val out = android.graphics.Bitmap.createBitmap(
            targetWidth.coerceAtLeast(1),
            targetHeight.coerceAtLeast(1),
            android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(out)
        if (!transparentBackground) {
            canvas.drawColor(backgroundColor)
        }
        val scaleX = targetWidth.toFloat() / project.canvasWidth.coerceAtLeast(1).toFloat()
        val scaleY = targetHeight.toFloat() / project.canvasHeight.coerceAtLeast(1).toFloat()
        canvas.scale(scaleX, scaleY)

        val pose = evaluatePose(project, frame)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        for (ls in pose.layerStates) {
            if (!ls.layer.visible) continue
            paint.alpha = (ls.layer.opacity * 255f).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.concat(ls.worldMatrix)
            canvas.drawBitmap(ls.layer.bitmap, 0f, 0f, paint)
            canvas.restore()
        }
        return out
    }

    private fun topologicalSortBones(bones: List<BoneNode>): List<BoneNode> {
        val byId = bones.associateBy { it.id }
        val visited = HashSet<String>()
        val result = ArrayList<BoneNode>(bones.size)

        fun visit(b: BoneNode, stack: MutableSet<String>) {
            if (b.id in visited || b.id in stack) return
            stack.add(b.id)
            b.parentId?.let { pid ->
                byId[pid]?.let { visit(it, stack) }
            }
            stack.remove(b.id)
            if (visited.add(b.id)) {
                result.add(b)
            }
        }

        bones.forEach { visit(it, mutableSetOf()) }
        return result
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun newId(): String = UUID.randomUUID().toString()
}
