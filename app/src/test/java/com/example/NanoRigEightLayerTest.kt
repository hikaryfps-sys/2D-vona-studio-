package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ai.GeminiApiPreferences
import com.example.engine.AutoRigEngine
import com.example.engine.RigEngine
import com.example.engine.SamplePuppetFactory
import com.example.io.ChromaKeyProcessor
import com.example.io.ExportEngine
import com.example.io.ProjectStorage
import com.example.io.PsdParser
import com.example.model.BoneRole
import com.example.model.InterpolationCurve
import com.example.model.Keyframe
import com.example.ui.StudioScreen
import com.example.ui.StudioViewModel
import com.example.ui.theme.NanoRigTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-land")
class NanoRigEightLayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `psd parser imports 8 layers preserving transparency position name and order`() {
        val layerNames = listOf(
            "Fond_Decor",
            "Cheveux_Arriere",
            "Bassin_Jambes",
            "Buste_Habille",
            "Bras_Gauche",
            "Bras_Droit",
            "Visage_Cou",
            "Halo_Lumineux"
        )
        val psdBytes = buildSyntheticPsd(width = 64, height = 64, layerNames = layerNames)
        val doc = PsdParser.parse(ByteArrayInputStream(psdBytes))

        assertEquals(64, doc.width)
        assertEquals(64, doc.height)
        assertEquals(8, doc.layers.size)
        layerNames.forEachIndexed { idx, expectedName ->
            val layer = doc.layers[idx]
            assertEquals(expectedName, layer.name)
            assertEquals(idx, layer.zOrder)
            assertEquals((idx * 2).toFloat(), layer.x, 0.01f)
            assertEquals((idx * 3).toFloat(), layer.y, 0.01f)
            // Corner pixel inside layer should have alpha == 0, center pixel alpha == 255
            assertEquals(0, Color.alpha(layer.bitmap.getPixel(0, 0)))
            assertEquals(255, Color.alpha(layer.bitmap.getPixel(4, 4)))
        }
    }

    @Test
    fun `chroma key removes green #00FF00 without cropping image`() {
        val w = 120
        val h = 90
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.rgb(0, 255, 0))
        // Draw solid crimson character block in center
        for (y in 30 until 60) {
            for (x in 40 until 80) {
                src.setPixel(x, y, Color.rgb(239, 68, 86))
            }
        }

        val clean = ChromaKeyProcessor.removeGreenScreenIfPresent(src)
        assertEquals(w, clean.width)
        assertEquals(h, clean.height)
        assertEquals(0, Color.alpha(clean.getPixel(0, 0)))
        assertEquals(0, Color.alpha(clean.getPixel(w - 1, h - 1)))
        assertEquals(255, Color.alpha(clean.getPixel(60, 45)))
    }

    @Test
    fun `eight layer skeleton fk preserves child bone distances and rotates blue arrows`() {
        val base = SamplePuppetFactory.createEightLayerTestProject(720, 720)
        assertEquals(8, base.layers.size)

        val chest = base.bones.first { it.role == BoneRole.CHEST }
        val head = base.bones.first { it.role == BoneRole.HEAD }
        val halo = base.bones.first { it.role == BoneRole.HALO_CENTER }
        val shoulderL = base.bones.first { it.role == BoneRole.SHOULDER_L }
        val elbowL = base.bones.first { it.role == BoneRole.ELBOW_L }

        val restChestToHead = hypot(head.restX - chest.restX, head.restY - chest.restY)
        val restHeadToHalo = hypot(halo.restX - head.restX, halo.restY - head.restY)

        // Apply rotation on CHEST and disable spring so measurement is exact
        val rotatedProj = base.copy(
            physics = base.physics.copy(springEnabled = false),
            keyframes = listOf(
                Keyframe(frame = 0, targetBoneId = chest.id, rotationDeg = 35f),
                Keyframe(frame = 0, targetBoneId = shoulderL.id, rotationDeg = -25f)
            )
        )
        val pose = RigEngine.evaluatePose(rotatedProj, frame = 0)
        val pChest = pose.boneStates.getValue(chest.id).worldPos
        val pHead = pose.boneStates.getValue(head.id).worldPos
        val pHalo = pose.boneStates.getValue(halo.id).worldPos
        val pShoulder = pose.boneStates.getValue(shoulderL.id).worldPos
        val pElbow = pose.boneStates.getValue(elbowL.id).worldPos

        assertEquals(restChestToHead, hypot(pHead.x - pChest.x, pHead.y - pChest.y), 0.5f)
        assertEquals(restHeadToHalo, hypot(pHalo.x - pHead.x, pHalo.y - pHead.y), 0.5f)

        val restShoulderToElbow = hypot(elbowL.restX - shoulderL.restX, elbowL.restY - shoulderL.restY)
        assertEquals(restShoulderToElbow, hypot(pElbow.x - pShoulder.x, pElbow.y - pShoulder.y), 0.5f)

        // Verify curve endpoints and spring overshoot
        assertEquals(0f, RigEngine.evaluateCurve(0f, InterpolationCurve.S_CURVE), 0.001f)
        assertEquals(1f, RigEngine.evaluateCurve(1f, InterpolationCurve.S_CURVE), 0.001f)
        assertTrue(RigEngine.evaluateCurve(0.28f, InterpolationCurve.SPRING) > 1.0f)
    }

    @Test
    fun `save reload and png gif exports succeed with 8 layers`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val project = SamplePuppetFactory.createEightLayerTestProject(256, 256)

        // 1. Project ZIP save & reload
        val zipOut = ByteArrayOutputStream()
        ProjectStorage.saveToStream(project, zipOut)
        val reloaded = ProjectStorage.loadFromStream(ByteArrayInputStream(zipOut.toByteArray()))
        assertEquals(8, reloaded.layers.size)
        assertEquals(project.bones.size, reloaded.bones.size)
        assertEquals(project.keyframes.size, reloaded.keyframes.size)

        // 2. PNG export
        val pngOut = ByteArrayOutputStream()
        val pngRes = ExportEngine.exportCurrentFramePng(reloaded, frame = 24, transparentBackground = true, outputStream = pngOut)
        assertTrue(pngRes.isSuccess)
        val pngBytes = pngOut.toByteArray()
        assertTrue(pngBytes.size > 100)
        assertEquals(0x89.toByte(), pngBytes[0])
        assertEquals('P'.code.toByte(), pngBytes[1])

        // 3. GIF export via shaksternano/gif.kt
        val gifOut = ByteArrayOutputStream()
        val shortProj = reloaded.copy(totalFrames = 8)
        val gifRes = ExportEngine.exportGif(context, shortProj, gifOut) {}
        assertTrue(gifRes.isSuccess)
        val gifBytes = gifOut.toByteArray()
        assertTrue(gifBytes.size > 100)
        val header = String(gifBytes, 0, 6, Charsets.US_ASCII)
        assertTrue(header == "GIF89a" || header == "GIF87a")

        // 4. Animated SVG vector export
        val svgOut = ByteArrayOutputStream()
        val svgRes = ExportEngine.exportAnimatedSvg(shortProj, svgOut)
        assertTrue(svgRes.isSuccess)
        val svgText = svgOut.toString(Charsets.UTF_8.name())
        assertTrue(svgText.contains("<svg"))
        assertTrue(svgText.contains("<animateTransform"))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w760dp-h360dp-land")
    fun `studio ui matches image 2 layout loads 8 layers validates rig and saves api config`() {
        val vm = StudioViewModel()
        composeTestRule.setContent {
            NanoRigTheme {
                StudioScreen(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()

        // Verify canvas keeps substantial height on phone landscape even with expanded timeline
        val canvasBounds = composeTestRule.onNodeWithTag("puppet_canvas").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Canvas height must be >= 130px on phone landscape with expanded timeline, got ${canvasBounds.height}",
            canvasBounds.height >= 130f
        )

        // Verify Image-2 top bar & simultaneously visible 2-column dock + expanded timeline
        composeTestRule.onNodeWithText("AUTO-DECOMPOSE PARTS").assertIsDisplayed()
        composeTestRule.onNodeWithText("GENERATE RIG").assertIsDisplayed()
        composeTestRule.onNodeWithText("APPLY SPRING PHYSICS").assertIsDisplayed()
        composeTestRule.onNodeWithText("PLAY PREVIEW").assertIsDisplayed()

        composeTestRule.onNodeWithTag("layers_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("LAYERS / PUPPET PARTS").assertIsDisplayed()
        composeTestRule.onNodeWithTag("presets_physics_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("ANIMATION PRESETS / PHYSICS").assertIsDisplayed()
        composeTestRule.onNodeWithTag("part_preview_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("PART DECOMPOSITION PREVIEW").assertIsDisplayed()

        composeTestRule.onNodeWithTag("timeline_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("TIMELINE - ANIMATION SEQUENCE").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pistes d'os").assertIsDisplayed()
        composeTestRule.onNodeWithText("Courbe").assertIsDisplayed()
        composeTestRule.onNodeWithText("Framerate: 60 FPS").assertIsDisplayed()

        // Verify Image-2 preset options exist and can be tapped
        composeTestRule.onNodeWithText("NanoRig Spring").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fluid S-Curve").assertIsDisplayed()
        composeTestRule.onNodeWithTag("head_nod_preset_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(vm.uiState.value.project.keyframes.any { kf ->
            vm.uiState.value.project.bones.find { it.id == kf.targetBoneId }?.role == BoneRole.HEAD &&
                kf.rotationDeg == 14f
        })

        // Load 8-layer sample puppet
        composeTestRule.onNodeWithTag("load_sample_puppet_button").performClick()
        composeTestRule.waitForIdle()

        // Verify Layer 01 and AI Recalque enhance button are displayed alongside the canvas
        composeTestRule.onNodeWithTag("layer_item_Layer 01 Halo_Ring_Rot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("enhance_layer_ai_button").assertIsDisplayed()

        // Collapse and re-expand timeline on compact phone
        composeTestRule.onNodeWithTag("timeline_collapse_button").performClick()
        composeTestRule.waitForIdle()
        val collapsedCanvasBounds = composeTestRule.onNodeWithTag("puppet_canvas").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Canvas height when timeline collapsed must grow >= 200px, got ${collapsedCanvasBounds.height}",
            collapsedCanvasBounds.height >= 200f
        )
        composeTestRule.onNodeWithTag("timeline_collapse_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pistes d'os").assertIsDisplayed()

        // Validate Rig -> transitions to Animate
        composeTestRule.onNodeWithTag("validate_rig_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(vm.uiState.value.project.isRigValidated)

        // Add keyframe and test Undo/Redo
        composeTestRule.onNodeWithTag("add_keyframe_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("undo_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("redo_button").performClick()
        composeTestRule.waitForIdle()

        // Open Gemini API & Models config dialog, enter key, pick a model, and save
        composeTestRule.onNodeWithTag("api_config_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gemini_api_key_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fetch_gemini_models_button").assertIsDisplayed()
        vm.updateApiKeyInput("AIzaTestKey123")
        composeTestRule.onNodeWithTag("gemini_model_item_gemini-2.5-flash-image").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("save_gemini_api_button").performClick()
        composeTestRule.waitForIdle()

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("AIzaTestKey123", GeminiApiPreferences.loadApiKey(ctx))
        assertEquals("gemini-2.5-flash-image", GeminiApiPreferences.loadSelectedModel(ctx))

        // Verify Auto-Rig & Auto-Rig IA pills appear when layers are loaded
        composeTestRule.onNodeWithTag("auto_rig_offline_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auto_rig_ai_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auto_rig_offline_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(15, vm.uiState.value.project.bones.size)
    }

    @Test
    fun `auto rig detects off center white background character and raised arm pose`() {
        val w = 320
        val h = 400
        val pixels = IntArray(w * h) { Color.WHITE }

        fun fillRect(x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
            for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(h)) {
                for (x in x0.coerceAtLeast(0) until x1.coerceAtMost(w)) {
                    pixels[y * w + x] = color
                }
            }
        }

        fun fillOval(cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
            for (y in (cy - ry).toInt().coerceAtLeast(0)..(cy + ry).toInt().coerceAtMost(h - 1)) {
                for (x in (cx - rx).toInt().coerceAtLeast(0)..(cx + rx).toInt().coerceAtMost(w - 1)) {
                    val nx = (x - cx) / rx
                    val ny = (y - cy) / ry
                    if (nx * nx + ny * ny <= 1f) {
                        pixels[y * w + x] = color
                    }
                }
            }
        }

        fun drawThickLine(x0: Float, y0: Float, x1: Float, y1: Float, radius: Float, color: Int) {
            val steps = (hypot(x1 - x0, y1 - y0) * 1.5f).toInt().coerceAtLeast(1)
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                fillOval(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, radius, radius, color)
            }
        }

        val darkCloth = Color.rgb(34, 38, 46)
        val skinColor = Color.rgb(245, 214, 198)
        val haloColor = Color.rgb(220, 48, 62)
        val armColor = Color.rgb(42, 46, 56)

        // Off-center character shifted LEFT around x = 100 (0.31 * w), halo above/right at x = 138
        fillOval(138f, 32f, 28f, 10f, haloColor)
        fillOval(138f, 32f, 20f, 5f, Color.WHITE)
        // Hair & Head centered around x = 100, y = 96
        fillOval(100f, 96f, 32f, 36f, darkCloth)
        fillOval(100f, 98f, 22f, 24f, skinColor)
        // Neck at x = 100, y = 136
        fillRect(92, 120, 108, 146, skinColor)
        // Torso & skirt cropped at bottom around x = 100
        fillRect(66, 146, 134, 255, darkCloth)
        fillRect(56, 250, 144, 385, darkCloth)

        // Left arm hanging down around x = 44
        drawThickLine(66f, 158f, 46f, 210f, 9f, armColor)
        drawThickLine(46f, 210f, 42f, 265f, 9f, armColor)

        // Right arm raised upward above shoulder (like waving/salute) to (185, 85)
        drawThickLine(134f, 158f, 174f, 145f, 9f, armColor)
        drawThickLine(174f, 145f, 185f, 85f, 9f, armColor)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)

        val bones = AutoRigEngine.detectAndBuildSkeleton(w, h, sourceImage = bmp)
        val byRole = bones.associateBy { it.role }

        val head = byRole.getValue(BoneRole.HEAD)
        val chest = byRole.getValue(BoneRole.CHEST)
        val pelvis = byRole.getValue(BoneRole.PELVIS)
        val halo = byRole.getValue(BoneRole.HALO_CENTER)
        val shoulderR = byRole.getValue(BoneRole.SHOULDER_R)
        val wristR = byRole.getValue(BoneRole.WRIST_R)
        val wristL = byRole.getValue(BoneRole.WRIST_L)

        // Head & chest must follow the character shifted LEFT (< 130px instead of 160px center)
        assertTrue("Expected HEAD shifted left (<130), got ${head.restX}", head.restX < 130f)
        assertTrue("Expected CHEST shifted left (<130), got ${chest.restX}", chest.restX < 130f)
        assertTrue("Expected PELVIS below CHEST", pelvis.restY > chest.restY)
        // Halo should be detected above head & shifted toward the right halo ring
        assertTrue("Expected HALO above HEAD", halo.restY < head.restY)
        assertTrue("Expected HALO right of HEAD (${halo.restX} > ${head.restX})", halo.restX > head.restX)
        // Raised right wrist should be above right shoulder, while lowered left wrist stays lower
        assertTrue("Expected raised WRIST_R above SHOULDER_R (${wristR.restY} < ${shoulderR.restY})", wristR.restY < shoulderR.restY)
        assertTrue("Expected WRIST_L lower than WRIST_R (${wristL.restY} > ${wristR.restY})", wristL.restY > wristR.restY)
    }

    /**
     * Generates a valid 8-bit RGB+Alpha PSD byte stream with N distinct layers (RAW channel encoding + 'luni' Unicode names).
     */
    private fun buildSyntheticPsd(width: Int, height: Int, layerNames: List<String>): ByteArray {
        val layerData = ByteArrayOutputStream()
        val ldos = DataOutputStream(layerData)

        ldos.writeShort(layerNames.size) // layer count
        val layerW = 12
        val layerH = 12
        val channelSize = 2 + layerW * layerH // 2-byte compression + raw pixels

        // Write layer records
        layerNames.forEachIndexed { idx, name ->
            val left = idx * 2
            val top = idx * 3
            ldos.writeInt(top)
            ldos.writeInt(left)
            ldos.writeInt(top + layerH)
            ldos.writeInt(left + layerW)
            ldos.writeShort(4) // 4 channels: -1, 0, 1, 2
            for (chId in listOf(-1, 0, 1, 2)) {
                ldos.writeShort(chId)
                ldos.writeInt(channelSize)
            }
            ldos.writeBytes("8BIM")
            ldos.writeBytes("norm")
            ldos.writeByte(255) // opacity
            ldos.writeByte(0) // clipping
            ldos.writeByte(0) // visible (bit 1 == 0)
            ldos.writeByte(0) // filler

            val extraBuf = ByteArrayOutputStream()
            val edos = DataOutputStream(extraBuf)
            edos.writeInt(0) // mask len
            edos.writeInt(0) // blending ranges len
            // Pascal string
            val ascii = name.toByteArray(Charsets.ISO_8859_1)
            edos.writeByte(ascii.size)
            edos.write(ascii)
            val pad = (4 - ((1 + ascii.size) % 4)) % 4
            repeat(pad) { edos.writeByte(0) }
            // 'luni' Unicode name block
            edos.writeBytes("8BIM")
            edos.writeBytes("luni")
            val luniLen = 4 + name.length * 2
            edos.writeInt(luniLen)
            edos.writeInt(name.length)
            name.forEach { ch -> edos.writeShort(ch.code) }
            if (luniLen % 2 != 0) edos.writeByte(0)

            val extraBytes = extraBuf.toByteArray()
            ldos.writeInt(extraBytes.size)
            ldos.write(extraBytes)
        }

        // Write channel pixel data for each layer
        layerNames.forEachIndexed { idx, _ ->
            // Alpha (-1): 0 at corners, 255 in center
            ldos.writeShort(0) // raw
            for (y in 0 until layerH) {
                for (x in 0 until layerW) {
                    val alpha = if (x in 2..9 && y in 2..9) 255 else 0
                    ldos.writeByte(alpha)
                }
            }
            // R, G, B
            for (c in 0..2) {
                ldos.writeShort(0) // raw
                repeat(layerW * layerH) {
                    ldos.writeByte(((idx + 1) * 25 + c * 40) and 0xFF)
                }
            }
        }
        ldos.flush()
        val layerInfoBytes = layerData.toByteArray()

        val root = ByteArrayOutputStream()
        val dos = DataOutputStream(root)
        // Header (26 bytes)
        dos.writeBytes("8BPS")
        dos.writeShort(1)
        repeat(6) { dos.writeByte(0) }
        dos.writeShort(4) // channels
        dos.writeInt(height)
        dos.writeInt(width)
        dos.writeShort(8) // 8-bit
        dos.writeShort(3) // RGB
        dos.writeInt(0) // Color mode data
        dos.writeInt(0) // Image resources
        // Layer and mask section
        dos.writeInt(4 + layerInfoBytes.size)
        dos.writeInt(layerInfoBytes.size)
        dos.write(layerInfoBytes)
        dos.flush()
        return root.toByteArray()
    }
}
