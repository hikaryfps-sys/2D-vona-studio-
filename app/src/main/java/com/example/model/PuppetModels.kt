package com.example.model

import android.graphics.Bitmap
import java.util.UUID

enum class StudioSection(val label: String) {
    FILE("File"),
    IMPORT("Import Image"),
    DECOMPOSE("Cut-out & Decompose"),
    RIG("Rig Puppet"),
    ANIMATE("Animate"),
    PHYSICS("Physics & Springs"),
    EXPORT("Export GIF/PNG/MP4")
}

enum class RightPanelTab(val label: String) {
    LAYERS("Layers"),
    PRESETS_PHYSICS("Presets & Physics"),
    PART_PREVIEW("Part Preview")
}

enum class InterpolationCurve(val label: String) {
    LINEAR("Linéaire"),
    EASE("Ease"),
    S_CURVE("Courbe en S"),
    SPRING("Ressort")
}

enum class BoneRole(
    val displayName: String,
    val defaultParentRole: BoneRole?
) {
    PELVIS("Bassin", null),
    CHEST("Poitrine", PELVIS),
    NECK("Cou", CHEST),
    HEAD("Tête", NECK),
    HALO_CENTER("Centre du halo", HEAD),
    SHOULDER_L("Épaule G", CHEST),
    ELBOW_L("Coude G", SHOULDER_L),
    WRIST_L("Poignet G", ELBOW_L),
    SHOULDER_R("Épaule D", CHEST),
    ELBOW_R("Coude D", SHOULDER_R),
    WRIST_R("Poignet D", ELBOW_R),
    HIP_L("Hanche G", PELVIS),
    KNEE_L("Genou G", HIP_L),
    HIP_R("Hanche D", PELVIS),
    KNEE_R("Genou D", HIP_R)
}

enum class DecomposePartSpec(
    val partName: String,
    val isBackground: Boolean = false,
    val isHairOrAccessory: Boolean = false,
    val isHalo: Boolean = false,
    val defaultBoneRole: BoneRole,
    val defaultZOrder: Int
) {
    BACKGROUND(
        partName = "fond sans le personnage",
        isBackground = true,
        defaultBoneRole = BoneRole.PELVIS,
        defaultZOrder = 0
    ),
    HAIR_BACK(
        partName = "cheveux arrière",
        isHairOrAccessory = true,
        defaultBoneRole = BoneRole.HEAD,
        defaultZOrder = 1
    ),
    PELVIS_LEGS(
        partName = "bassin et jambes habillés",
        defaultBoneRole = BoneRole.PELVIS,
        defaultZOrder = 2
    ),
    TORSO_CLOTHED(
        partName = "buste habillé",
        defaultBoneRole = BoneRole.CHEST,
        defaultZOrder = 3
    ),
    ARM_LEFT(
        partName = "bras gauche",
        defaultBoneRole = BoneRole.SHOULDER_L,
        defaultZOrder = 4
    ),
    ARM_RIGHT(
        partName = "bras droit",
        defaultBoneRole = BoneRole.SHOULDER_R,
        defaultZOrder = 5
    ),
    EARS(
        partName = "oreilles",
        defaultBoneRole = BoneRole.HEAD,
        defaultZOrder = 6
    ),
    FACE_NECK(
        partName = "visage et cou",
        defaultBoneRole = BoneRole.HEAD,
        defaultZOrder = 7
    ),
    HAIR_SIDE(
        partName = "mèches latérales",
        isHairOrAccessory = true,
        defaultBoneRole = BoneRole.HEAD,
        defaultZOrder = 8
    ),
    HAIR_FRONT(
        partName = "cheveux avant",
        isHairOrAccessory = true,
        defaultBoneRole = BoneRole.HEAD,
        defaultZOrder = 9
    ),
    ACCESSORIES(
        partName = "accessoires",
        isHairOrAccessory = true,
        defaultBoneRole = BoneRole.CHEST,
        defaultZOrder = 10
    ),
    HALO(
        partName = "halo",
        isHalo = true,
        defaultBoneRole = BoneRole.HALO_CENTER,
        defaultZOrder = 11
    );

    fun buildPrompt(): String {
        return if (isBackground) {
            "Reconstitue uniquement le décor / fond complet sans le personnage. " +
                "Même taille d'image, même position, même échelle, même style. " +
                "Complète les zones précédemment cachées par le personnage. " +
                "Sans personnage et sans fond vert uni #00FF00."
        } else {
            "Produis uniquement la pièce $partName. " +
                "Même taille d'image, même position, même échelle, même style. " +
                "Complète les zones cachées et prolonge de 15 à 20 px sous les pièces voisines. " +
                "Articulations arrondies, pointes de cheveux fines. " +
                "Le personnage reste habillé. Fond vert uni #00FF00, sans texte ni décor."
        }
    }
}

data class BoneNode(
    val id: String,
    val name: String,
    val role: BoneRole,
    val parentId: String?,
    val restX: Float,
    val restY: Float
)

data class PuppetLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val bitmap: Bitmap,
    val x: Float = 0f,
    val y: Float = 0f,
    val pivotX: Float = bitmap.width / 2f,
    val pivotY: Float = bitmap.height / 2f,
    val parentBoneId: String? = null,
    val zOrder: Int = 0,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val isBackground: Boolean = false,
    val isHairOrAccessory: Boolean = false,
    val isHalo: Boolean = false
)

data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val frame: Int,
    val targetBoneId: String,
    val rotationDeg: Float = 0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val curve: InterpolationCurve = InterpolationCurve.S_CURVE
)

data class PhysicsConfig(
    val springEnabled: Boolean = true,
    val hairSpringStrength: Float = 0.65f,
    val breathingAmplitude: Float = 0.5f,
    val haloRotationSpeed: Float = 36f,
    val windVelocity: Float = 0.35f,
    val damping: Float = 0.78f
)

data class PuppetProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Sans titre",
    val canvasWidth: Int = 1024,
    val canvasHeight: Int = 1024,
    val fps: Int = 60,
    val totalFrames: Int = 120,
    val layers: List<PuppetLayer> = emptyList(),
    val bones: List<BoneNode> = emptyList(),
    val keyframes: List<Keyframe> = emptyList(),
    val physics: PhysicsConfig = PhysicsConfig(),
    val isRigValidated: Boolean = false,
    val sourceImage: Bitmap? = null
)

data class DecomposeCandidate(
    val spec: DecomposePartSpec,
    val rawBitmap: Bitmap,
    val processedBitmap: Bitmap,
    val validated: Boolean = false,
    val skipped: Boolean = false
)
