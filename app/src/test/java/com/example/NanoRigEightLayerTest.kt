package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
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
    }

    @Test
    @Config(sdk = [36], qualifiers = "w760dp-h360dp-land")
    fun `studio ui loads 8 layers validates rig and switches tabs without crash`() {
        val vm = StudioViewModel()
        composeTestRule.setContent {
            NanoRigTheme {
                StudioScreen(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()

        // Verify canvas is visibly rendered on phone landscape (>= 45% of screen height)
        val canvasBounds = composeTestRule.onNodeWithTag("puppet_canvas").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Canvas height must be >= 150px on phone landscape, got ${canvasBounds.height}",
            canvasBounds.height >= 150f
        )
        composeTestRule.onNodeWithTag("timeline_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("TIMELINE").assertIsDisplayed()
        composeTestRule.onNodeWithText("60 FPS").assertIsDisplayed()

        // Load 8-layer sample puppet
        composeTestRule.onNodeWithTag("load_sample_puppet_button").performClick()
        composeTestRule.waitForIdle()

        // Verify Layer 01 is displayed alongside the canvas
        composeTestRule.onNodeWithTag("layer_item_Layer 01 Halo_Ring_Rot").assertIsDisplayed()

        // Expand timeline on compact phone and verify canvas remains substantial and "Pistes d'os" is displayed
        composeTestRule.onNodeWithTag("timeline_collapse_button").performClick()
        composeTestRule.waitForIdle()
        val expandedCanvasBounds = composeTestRule.onNodeWithTag("puppet_canvas").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Canvas height when timeline is expanded must stay >= 100px, got ${expandedCanvasBounds.height}",
            expandedCanvasBounds.height >= 100f
        )
        composeTestRule.onNodeWithText("Pistes d'os").assertIsDisplayed()
        composeTestRule.onNodeWithText("Courbe").assertIsDisplayed()

        // Collapse timeline back before switching tabs
        composeTestRule.onNodeWithTag("timeline_collapse_button").performClick()
        composeTestRule.waitForIdle()

        // Validate Rig -> transitions to Animate
        composeTestRule.onNodeWithTag("validate_rig_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(vm.uiState.value.project.isRigValidated)

        // Switch to Presets & Physics tab
        composeTestRule.onNodeWithTag("right_tab_presets_physics").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Ressort cheveux").assertIsDisplayed()

        // Switch to Part Preview tab
        composeTestRule.onNodeWithTag("right_tab_part_preview").performClick()
        composeTestRule.waitForIdle()

        // Add keyframe and test Undo/Redo
        composeTestRule.onNodeWithTag("add_keyframe_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("undo_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("redo_button").performClick()
        composeTestRule.waitForIdle()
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
