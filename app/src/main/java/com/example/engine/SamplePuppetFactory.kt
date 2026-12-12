package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.model.BoneRole
import com.example.model.InterpolationCurve
import com.example.model.Keyframe
import com.example.model.PhysicsConfig
import com.example.model.PuppetLayer
import com.example.model.PuppetProject

/**
 * Builds an explicit 8-layer sample puppet with skeleton and keyframes
 * when the user triggers "Créer pantin test (8 calques)" or during unit/Robolectric verification.
 */
object SamplePuppetFactory {

    fun createEightLayerTestProject(width: Int = 720, height: Int = 720): PuppetProject {
        val bones = RigEngine.createDefaultSkeleton(width, height)
        val boneByRole = bones.associateBy { it.role }

        fun makePartBitmap(drawBlock: (Canvas, Float, Float) -> Unit): Bitmap {
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            drawBlock(c, width.toFloat(), height.toFloat())
            return bmp
        }

        val bgBmp = makePartBitmap { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(28, 34, 46) }
            c.drawRect(0f, 0f, w, h, p)
            p.color = Color.rgb(45, 55, 72)
            c.drawCircle(w * 0.5f, h * 0.42f, w * 0.32f, p)
        }

        val hairBackBmp = makePartBitmap { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 38, 50) }
            val path = Path().apply {
                moveTo(w * 0.36f, h * 0.16f)
                quadTo(w * 0.28f, h * 0.45f, w * 0.31f, h * 0.62f)
                lineTo(w * 0.69f, h * 0.62f)
                quadTo(w * 0.72f, h * 0.45f, w * 0.64f, h * 0.16f)
                close()
            }
            c.drawPath(path, p)
        }

        val torsoBmp = makePartBitmap { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(48, 54, 68) }
            c.drawRoundRect(
                RectF(w * 0.40f, h * 0.32f, w * 0.60f, h * 0.64f),
                32f,
                32f,
                p
            )
        }

        val armLeftBmp = makePartBitmap { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(58, 66, 82)
                strokeWidth = w * 0.065f
                strokeCap = Paint.Cap.ROUND
                style = Paint.Style.STROKE
            }
            c.drawLine(w * 0.39f, h * 0.34f, w * 0.29f, h * 0.45f, p)
            c.drawLine(w * 0.29f, h * 0.45f, w * 0.24f, h * 0.56f, p)
        }

        val armRightBmp = makePartBitmap { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(58, 66, 82)
                strokeWidth = w * 0.065f
                strokeCap = Paint.Cap.ROUND
                style = Paint.Style.STROKE
            }
            c.drawLine(w * 0.61f, h * 0.34f, w * 0.71f, h * 0.45f, p)
            c.drawLine(w * 0.71f, h * 0.45f, w * 0.76f, h * 0.56f, p)
        }

        val faceBmp = makePartBitmap { c, w, h ->
            val skin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 224, 212) }
            c.drawRoundRect(RectF(w * 0.47f, h * 0.26f, w * 0.53f, h * 0.34f), 14f, 14f, skin)
            c.drawOval(RectF(w * 0.41f, h * 0.12f, w * 0.59f, h * 0.29f), skin)
            val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 68, 86) }
            c.drawCircle(w * 0.46f, h * 0.21f, w * 0.012f, eye)
            c.drawCircle(w * 0.54f, h * 0.21f, w * 0.012f, eye)
        }

        val hairFrontBmp = makePartBitmap { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(25, 28, 38) }
            c.drawArc(RectF(w * 0.39f, h * 0.10f, w * 0.61f, h * 0.24f), 180f, 180f, true, p)
            val strand = Path().apply {
                moveTo(w * 0.41f, h * 0.17f)
                quadTo(w * 0.37f, h * 0.30f, w * 0.40f, h * 0.39f)
                lineTo(w * 0.43f, h * 0.23f)
                close()
            }
            c.drawPath(strand, p)
        }

        val haloBmp = makePartBitmap { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(239, 68, 86)
                style = Paint.Style.STROKE
                strokeWidth = w * 0.012f
            }
            c.drawOval(RectF(w * 0.39f, h * 0.055f, w * 0.61f, h * 0.105f), p)
        }

        fun mkLayer(
            name: String,
            bmp: Bitmap,
            role: BoneRole,
            zOrder: Int,
            isBackground: Boolean = false,
            isHair: Boolean = false,
            isHalo: Boolean = false
        ): PuppetLayer {
            val bone = boneByRole[role]
            return PuppetLayer(
                name = name,
                bitmap = bmp,
                x = 0f,
                y = 0f,
                pivotX = bone?.restX ?: (width / 2f),
                pivotY = bone?.restY ?: (height / 2f),
                parentBoneId = if (isBackground) null else bone?.id,
                zOrder = zOrder,
                isBackground = isBackground,
                isHairOrAccessory = isHair,
                isHalo = isHalo
            )
        }

        val layers = listOf(
            mkLayer("Layer 08 Background_Halftone", bgBmp, BoneRole.PELVIS, 0, isBackground = true),
            mkLayer("Layer 07 Hair_Back_Flowing", hairBackBmp, BoneRole.HEAD, 1, isHair = true),
            mkLayer("Layer 06 Torso_Body_Upper", torsoBmp, BoneRole.CHEST, 2),
            mkLayer("Layer 05 Arm_Right_Raised", armRightBmp, BoneRole.SHOULDER_R, 3),
            mkLayer("Layer 04 Arm_Left_Salute", armLeftBmp, BoneRole.SHOULDER_L, 4),
            mkLayer("Layer 03 Face_Head_Expression", faceBmp, BoneRole.HEAD, 5),
            mkLayer("Layer 02 Hair_Front_Strands", hairFrontBmp, BoneRole.HEAD, 6, isHair = true),
            mkLayer("Layer 01 Halo_Ring_Rot", haloBmp, BoneRole.HALO_CENTER, 7, isHalo = true)
        )

        val headId = boneByRole.getValue(BoneRole.HEAD).id
        val armLId = boneByRole.getValue(BoneRole.SHOULDER_L).id
        val armRId = boneByRole.getValue(BoneRole.SHOULDER_R).id
        val chestId = boneByRole.getValue(BoneRole.CHEST).id

        val keyframes = listOf(
            Keyframe(frame = 0, targetBoneId = headId, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE),
            Keyframe(frame = 30, targetBoneId = headId, rotationDeg = 6f, curve = InterpolationCurve.S_CURVE),
            Keyframe(frame = 60, targetBoneId = headId, rotationDeg = -5f, curve = InterpolationCurve.EASE),
            Keyframe(frame = 120, targetBoneId = headId, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE),

            Keyframe(frame = 0, targetBoneId = armLId, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE),
            Keyframe(frame = 40, targetBoneId = armLId, rotationDeg = -18f, curve = InterpolationCurve.SPRING),
            Keyframe(frame = 90, targetBoneId = armLId, rotationDeg = 8f, curve = InterpolationCurve.EASE),
            Keyframe(frame = 120, targetBoneId = armLId, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE),

            Keyframe(frame = 0, targetBoneId = armRId, rotationDeg = 0f, curve = InterpolationCurve.LINEAR),
            Keyframe(frame = 45, targetBoneId = armRId, rotationDeg = 14f, curve = InterpolationCurve.S_CURVE),
            Keyframe(frame = 120, targetBoneId = armRId, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE),

            Keyframe(frame = 0, targetBoneId = chestId, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE),
            Keyframe(frame = 60, targetBoneId = chestId, rotationDeg = 3f, curve = InterpolationCurve.S_CURVE),
            Keyframe(frame = 120, targetBoneId = chestId, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE)
        )

        return PuppetProject(
            name = "Pantin_Test_8_Calques",
            canvasWidth = width,
            canvasHeight = height,
            fps = 60,
            totalFrames = 120,
            layers = layers,
            bones = bones,
            keyframes = keyframes,
            physics = PhysicsConfig(),
            isRigValidated = true
        )
    }
}
