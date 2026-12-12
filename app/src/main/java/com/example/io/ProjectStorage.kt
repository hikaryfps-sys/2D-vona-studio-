package com.example.io

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.BoneNode
import com.example.model.BoneRole
import com.example.model.InterpolationCurve
import com.example.model.Keyframe
import com.example.model.PhysicsConfig
import com.example.model.PuppetLayer
import com.example.model.PuppetProject
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class SavedProjectSummary(
    val id: String,
    val name: String,
    val file: File,
    val modifiedAtMs: Long,
    val layerCount: Int
)

/**
 * Persists and loads complete NanoRig projects (.nanorig.zip) on device storage or via SAF streams.
 */
object ProjectStorage {

    private const val PROJECTS_DIR = "nanorig_projects"
    private const val MANIFEST_FILE = "project.json"
    private const val SOURCE_IMAGE_FILE = "source.png"

    fun listLocalProjects(context: Context): List<SavedProjectSummary> {
        val dir = File(context.filesDir, PROJECTS_DIR)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".nanorig.zip") }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                runCatching {
                    ZipInputStream(BufferedInputStream(file.inputStream())).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (entry.name == MANIFEST_FILE) {
                                val json = JSONObject(zis.readBytes().toString(Charsets.UTF_8))
                                return@mapNotNull SavedProjectSummary(
                                    id = json.optString("id", file.nameWithoutExtension),
                                    name = json.optString("name", file.nameWithoutExtension),
                                    file = file,
                                    modifiedAtMs = file.lastModified(),
                                    layerCount = json.optJSONArray("layers")?.length() ?: 0
                                )
                            }
                            entry = zis.nextEntry
                        }
                    }
                    null
                }.getOrNull()
            }.orEmpty()
    }

    fun saveToLocal(context: Context, project: PuppetProject): File {
        val dir = File(context.filesDir, PROJECTS_DIR).apply { mkdirs() }
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "projet" }
        val target = File(dir, "${safeName}_${project.id.take(8)}.nanorig.zip")
        target.outputStream().use { saveToStream(project, it) }
        return target
    }

    fun saveToStream(project: PuppetProject, outputStream: OutputStream) {
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            val root = JSONObject().apply {
                put("id", project.id)
                put("name", project.name)
                put("canvasWidth", project.canvasWidth)
                put("canvasHeight", project.canvasHeight)
                put("fps", project.fps)
                put("totalFrames", project.totalFrames)
                put("isRigValidated", project.isRigValidated)
                put("hasSourceImage", project.sourceImage != null)

                put("physics", JSONObject().apply {
                    put("springEnabled", project.physics.springEnabled)
                    put("hairSpringStrength", project.physics.hairSpringStrength.toDouble())
                    put("breathingAmplitude", project.physics.breathingAmplitude.toDouble())
                    put("haloRotationSpeed", project.physics.haloRotationSpeed.toDouble())
                    put("windVelocity", project.physics.windVelocity.toDouble())
                    put("damping", project.physics.damping.toDouble())
                })

                val bonesArr = JSONArray()
                project.bones.forEach { b ->
                    bonesArr.put(JSONObject().apply {
                        put("id", b.id)
                        put("name", b.name)
                        put("role", b.role.name)
                        put("parentId", b.parentId ?: JSONObject.NULL)
                        put("restX", b.restX.toDouble())
                        put("restY", b.restY.toDouble())
                    })
                }
                put("bones", bonesArr)

                val layersArr = JSONArray()
                project.layers.forEach { l ->
                    val imgEntry = "layers/${l.id}.png"
                    layersArr.put(JSONObject().apply {
                        put("id", l.id)
                        put("name", l.name)
                        put("x", l.x.toDouble())
                        put("y", l.y.toDouble())
                        put("pivotX", l.pivotX.toDouble())
                        put("pivotY", l.pivotY.toDouble())
                        put("parentBoneId", l.parentBoneId ?: JSONObject.NULL)
                        put("zOrder", l.zOrder)
                        put("visible", l.visible)
                        put("locked", l.locked)
                        put("opacity", l.opacity.toDouble())
                        put("isBackground", l.isBackground)
                        put("isHairOrAccessory", l.isHairOrAccessory)
                        put("isHalo", l.isHalo)
                        put("imageFile", imgEntry)
                    })
                }
                put("layers", layersArr)

                val kfArr = JSONArray()
                project.keyframes.forEach { k ->
                    kfArr.put(JSONObject().apply {
                        put("id", k.id)
                        put("frame", k.frame)
                        put("targetBoneId", k.targetBoneId)
                        put("rotationDeg", k.rotationDeg.toDouble())
                        put("offsetX", k.offsetX.toDouble())
                        put("offsetY", k.offsetY.toDouble())
                        put("scaleX", k.scaleX.toDouble())
                        put("scaleY", k.scaleY.toDouble())
                        put("curve", k.curve.name)
                    })
                }
                put("keyframes", kfArr)
            }

            zos.putNextEntry(ZipEntry(MANIFEST_FILE))
            zos.write(root.toString(2).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            project.sourceImage?.let { src ->
                zos.putNextEntry(ZipEntry(SOURCE_IMAGE_FILE))
                src.compress(Bitmap.CompressFormat.PNG, 100, zos)
                zos.closeEntry()
            }

            project.layers.forEach { layer ->
                zos.putNextEntry(ZipEntry("layers/${layer.id}.png"))
                val baos = ByteArrayOutputStream()
                layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                zos.write(baos.toByteArray())
                zos.closeEntry()
            }
        }
    }

    fun loadFromStream(inputStream: InputStream): PuppetProject {
        var manifestJson: JSONObject? = null
        val imageMap = HashMap<String, Bitmap>()

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val bytes = zis.readBytes()
                if (entry.name == MANIFEST_FILE) {
                    manifestJson = JSONObject(bytes.toString(Charsets.UTF_8))
                } else if (entry.name.endsWith(".png")) {
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        imageMap[entry.name] = ChromaKeyProcessor.ensureArgb8888(bmp)
                    }
                }
                entry = zis.nextEntry
            }
        }

        val json = requireNotNull(manifestJson) { "Archive projet invalide (project.json manquant)" }

        val physObj = json.optJSONObject("physics")
        val physics = if (physObj != null) {
            PhysicsConfig(
                springEnabled = physObj.optBoolean("springEnabled", true),
                hairSpringStrength = physObj.optDouble("hairSpringStrength", 0.65).toFloat(),
                breathingAmplitude = physObj.optDouble("breathingAmplitude", 0.5).toFloat(),
                haloRotationSpeed = physObj.optDouble("haloRotationSpeed", 36.0).toFloat(),
                windVelocity = physObj.optDouble("windVelocity", 0.35).toFloat(),
                damping = physObj.optDouble("damping", 0.78).toFloat()
            )
        } else PhysicsConfig()

        val bones = mutableListOf<BoneNode>()
        val bonesArr = json.optJSONArray("bones") ?: JSONArray()
        for (i in 0 until bonesArr.length()) {
            val b = bonesArr.getJSONObject(i)
            val role = runCatching { BoneRole.valueOf(b.getString("role")) }.getOrDefault(BoneRole.PELVIS)
            bones.add(
                BoneNode(
                    id = b.getString("id"),
                    name = b.getString("name"),
                    role = role,
                    parentId = if (b.isNull("parentId")) null else b.getString("parentId"),
                    restX = b.getDouble("restX").toFloat(),
                    restY = b.getDouble("restY").toFloat()
                )
            )
        }

        val layers = mutableListOf<PuppetLayer>()
        val layersArr = json.optJSONArray("layers") ?: JSONArray()
        for (i in 0 until layersArr.length()) {
            val l = layersArr.getJSONObject(i)
            val imageFile = l.getString("imageFile")
            val bmp = imageMap[imageFile] ?: continue
            layers.add(
                PuppetLayer(
                    id = l.getString("id"),
                    name = l.getString("name"),
                    bitmap = bmp,
                    x = l.getDouble("x").toFloat(),
                    y = l.getDouble("y").toFloat(),
                    pivotX = l.getDouble("pivotX").toFloat(),
                    pivotY = l.getDouble("pivotY").toFloat(),
                    parentBoneId = if (l.isNull("parentBoneId")) null else l.getString("parentBoneId"),
                    zOrder = l.optInt("zOrder", i),
                    visible = l.optBoolean("visible", true),
                    locked = l.optBoolean("locked", false),
                    opacity = l.optDouble("opacity", 1.0).toFloat(),
                    isBackground = l.optBoolean("isBackground", false),
                    isHairOrAccessory = l.optBoolean("isHairOrAccessory", false),
                    isHalo = l.optBoolean("isHalo", false)
                )
            )
        }

        val keyframes = mutableListOf<Keyframe>()
        val kfArr = json.optJSONArray("keyframes") ?: JSONArray()
        for (i in 0 until kfArr.length()) {
            val k = kfArr.getJSONObject(i)
            val curve = runCatching {
                InterpolationCurve.valueOf(k.optString("curve", InterpolationCurve.S_CURVE.name))
            }.getOrDefault(InterpolationCurve.S_CURVE)
            keyframes.add(
                Keyframe(
                    id = k.getString("id"),
                    frame = k.getInt("frame"),
                    targetBoneId = k.getString("targetBoneId"),
                    rotationDeg = k.optDouble("rotationDeg", 0.0).toFloat(),
                    offsetX = k.optDouble("offsetX", 0.0).toFloat(),
                    offsetY = k.optDouble("offsetY", 0.0).toFloat(),
                    scaleX = k.optDouble("scaleX", 1.0).toFloat(),
                    scaleY = k.optDouble("scaleY", 1.0).toFloat(),
                    curve = curve
                )
            )
        }

        return PuppetProject(
            id = json.getString("id"),
            name = json.getString("name"),
            canvasWidth = json.getInt("canvasWidth"),
            canvasHeight = json.getInt("canvasHeight"),
            fps = json.optInt("fps", 60),
            totalFrames = json.optInt("totalFrames", 120),
            layers = layers,
            bones = bones,
            keyframes = keyframes,
            physics = physics,
            isRigValidated = json.optBoolean("isRigValidated", false),
            sourceImage = imageMap[SOURCE_IMAGE_FILE]
        )
    }
}
