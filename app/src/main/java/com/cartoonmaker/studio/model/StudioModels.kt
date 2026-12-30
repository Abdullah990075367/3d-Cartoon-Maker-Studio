package com.cartoonmaker.studio.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
)

@Serializable
enum class EasingType(val label: String) {
    SMOOTH("Smooth (Ease In-Out)"),
    LINEAR("Linear"),
    BOUNCE("Bounce (Sky Landing!)")
}

@Serializable
enum class ProceduralAnimType(val label: String) {
    NONE("None (Static)"),
    WALK_BOUNCE("Walk Bounce"),
    HAPPY_JUMP("Happy Jump"),
    DANCE_WIGGLE("Dance Wiggle"),
    SPIN_360("Spin 360°"),
    IDLE_BREATHE("Idle Breathe")
}

@Serializable
enum class FxType(val label: String) {
    NONE("None"),
    SMOKE("Smoke / Poof"),
    SPARKLES("Magic Sparkles / Stars"),
    CONFETTI("Confetti Celebration"),
    DUST("Dust Trail (Running)")
}

@Serializable
enum class BuiltInSfxType(val key: String, val label: String) {
    NONE("none", "None (No Sound)"),
    WHOOSH("whoosh", "whoosh (Intro / Sweep)"),
    DROP_THUD("drop_thud", "drop_thud (Drop / Bounce)"),
    POP("pop", "pop (Bubble Pop)"),
    SHUTTER_UP("shutter_up", "shutter_up (Garage Slide)"),
    CUBE_SMASH("cube_smash", "cube_smash (Ball Clatter)"),
    PAINT_SPLASH("paint_splash", "paint_splash (Liquid Splash)"),
    BOING("boing", "boing (Cartoon Spring)"),
    BONK("bonk", "bonk (Soft Bump)"),
    TIRE_ROLL("tire_roll", "tire_roll (Loop Rumble)"),
    EGG_SHAKE("egg_shake", "egg_shake (Rattle)"),
    EGG_CRACK("egg_crack", "egg_crack (Snap Open)"),
    SPARKLE_CHIME("sparkle_chime", "sparkle_chime (Magic Chime)"),
    KEY_TURN("key_turn", "key_turn (Lock Click)"),
    DOOR_OPEN("door_open", "door_open (Creak + Thump)"),
    CONFETTI_YAY("confetti_yay", "confetti_yay (Fanfare)"),
    CAR_ZOOM("car_zoom", "car_zoom (Bonus Zoom)"),
    HORN_BEEP("horn_beep", "horn_beep (Bonus Beep-Beep)"),
    SIREN_SHORT("siren_short", "siren_short (Bonus Siren)")
}

@Serializable
enum class PhysicsMode(val label: String) {
    NONE("None"),
    STATIC("Static Collider (Track/Deck/Garage)"),
    KINEMATIC("Kinematic Vehicle (Keyframes Safe)"),
    DYNAMIC_BALLS("Dynamic Balls (Chain-Reaction)"),
    LIQUID("Liquid Zone (Paint Pit Water)")
}

@Serializable
enum class LiquidMode(val label: String) {
    FLOAT("Float (Buoyancy + Water Drag)"),
    SINK("Sink (Heavy Water Drag)")
}

@Serializable
enum class SpinAxis(val label: String) {
    X("X Axis (Wheel/Roll)"),
    Y("Y Axis (Top Rotor)"),
    Z("Z Axis (Front Prop)")
}

@Serializable
enum class AssetCategory(val label: String) {
    VEHICLE("Vehicle"),
    MODEL("Model"),
    WORLD("World"),
    AUDIO("Audio")
}

@Serializable
enum class AssetScaleMode(val label: String) {
    AUTO_FIT_2_8U("Auto-Fit (2.8u)"),
    REAL_1_TO_1("1:1 Real Scale")
}

@Serializable
enum class SoundCategory(val key: String, val label: String) {
    IMPACT("impact", "Impact"),
    VEHICLE("vehicle", "Vehicle"),
    SPLASH("splash", "Splash"),
    MAGIC("magic", "Magic"),
    VOICE("voice", "Voice"),
    MUSIC("music", "Music"),
    AMBIENCE("ambience", "Ambience"),
    UI("ui", "UI / Misc")
}

@Serializable
enum class AspectRatioMode(val label: String, val widthRatio: Int, val heightRatio: Int) {
    LANDSCAPE_16_9("Landscape 16:9", 16, 9),
    VERTICAL_9_16("Vertical 9:16", 9, 16)
}

@Serializable
enum class ExportQuality(val label: String, val shortEdge: Int) {
    SD_360P("360p (SD)", 360),
    SD_480P("480p (SD+)", 480),
    HD_720P("720p (HD)", 720),
    FHD_1080P("1080p (Full HD)", 1080)
}

@Serializable
data class PartControlState(
    val partName: String,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val autoSpin: Boolean = false,
    val spinAxis: SpinAxis = SpinAxis.Y,
    val spinSpeed: Float = 180f
)

@Serializable
data class PhysicsConfig(
    val mode: PhysicsMode = PhysicsMode.NONE,
    val mass: Float = 1.5f,
    val bounce: Float = 0.65f,
    val friction: Float = 0.35f,
    val liquidMode: LiquidMode = LiquidMode.FLOAT,
    val ballCount: Int = 8
)

@Serializable
data class BakedPhysicsFrame(
    val timeSec: Float,
    val pos: Vec3,
    val rotDeg: Vec3
)

@Serializable
data class ObjectKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeSec: Float = 0f,
    val pos: Vec3 = Vec3(),
    val rotDeg: Vec3 = Vec3(),
    val scale: Vec3 = Vec3(1f, 1f, 1f),
    val easing: EasingType = EasingType.SMOOTH,
    val wheelSpeed: Float = 0f,
    val autoSyncWheels: Boolean = true,
    val visible: Boolean = true,
    val eyesOpen: Boolean = true,
    val blinkEnabled: Boolean = true,
    val lightsOn: Boolean = false,
    val doorsOpen: Boolean = false,
    val colorHex: String = "#EF4444",
    val colorBlend: Boolean = true,
    val animType: ProceduralAnimType = ProceduralAnimType.NONE,
    val glbClipName: String? = null,
    val animSpeed: Float = 1f,
    val animDuration: Float = 2f,
    val fxType: FxType = FxType.NONE,
    val fxColorHex: String = "#FACC15",
    val fxDuration: Float = 1.2f,
    val fxPower: Float = 1.0f,
    val fxSize: Float = 1.0f,
    val fxOffset: Vec3 = Vec3(0f, 1.2f, 0f),
    val sfxType: BuiltInSfxType = BuiltInSfxType.NONE,
    val sfxVolume: Float = 0.85f,
    val keyframeTag: String = "move" // move, color, anim, fx
)

@Serializable
data class CameraKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeSec: Float = 0f,
    val target: Vec3 = Vec3(0f, 0.8f, 0f),
    val yawDeg: Float = 38f,
    val pitchDeg: Float = 24f,
    val distance: Float = 9.5f,
    val fovDeg: Float = 45f,
    val easing: EasingType = EasingType.SMOOTH
)

@Serializable
data class SceneObject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: AssetCategory = AssetCategory.VEHICLE,
    val isBuiltInDemoCar: Boolean = false,
    val isBuiltInDemoRoad: Boolean = false,
    val assetRelativePath: String? = null, // stored permanently inside Android/data/.../files/library/
    val scaleMode: AssetScaleMode = AssetScaleMode.AUTO_FIT_2_8U,
    val frontAlignPlus90: Boolean = false,
    val pos: Vec3 = Vec3(),
    val rotDeg: Vec3 = Vec3(),
    val scale: Vec3 = Vec3(1f, 1f, 1f),
    val scaleLocked: Boolean = true,
    val colorHex: String = "#EF4444",
    val colorBlend: Boolean = true,
    val visible: Boolean = true,
    val eyesOpen: Boolean = true,
    val blinkEnabled: Boolean = true,
    val lightsOn: Boolean = false,
    val doorsOpen: Boolean = false,
    val wheelSpeed: Float = 0f,
    val autoSyncWheels: Boolean = true,
    val snapLockRoad: Boolean = false,
    val activeAnim: ProceduralAnimType = ProceduralAnimType.NONE,
    val glbClipName: String? = null,
    val availableGlbClips: List<String> = emptyList(),
    val parts: List<PartControlState> = emptyList(),
    val morphTargets: Map<String, Float> = emptyMap(),
    val physics: PhysicsConfig = PhysicsConfig(),
    val bakedPhysics: List<BakedPhysicsFrame> = emptyList(),
    val keyframes: List<ObjectKeyframe> = emptyList()
)

@Serializable
data class SoundBankItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: SoundCategory = SoundCategory.IMPACT,
    val relativePath: String, // inside Android/data/.../files/soundbank/
    val durationSec: Float = 1.0f,
    val sha256: String = "",
    val waveformPeaks: List<Float> = emptyList()
)

@Serializable
data class AudioClipEvent(
    val id: String = UUID.randomUUID().toString(),
    val trackIndex: Int = 1, // 1, 2, 3
    val soundId: String? = null,
    val builtInSfx: BuiltInSfxType? = null,
    val label: String = "SFX Clip",
    val startSec: Float = 0f,
    val durationSec: Float = 1.2f,
    val volume: Float = 0.9f,
    val pitch: Float = 1.0f,
    val pan: Float = 0f, // -1f..1f
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0.05f,
    val loop: Boolean = false
)

@Serializable
data class AudioTrackState(
    val trackIndex: Int,
    val name: String,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val locked: Boolean = false
)

@Serializable
data class LibraryAsset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: AssetCategory,
    val relativePath: String,
    val fileSizeBytes: Long = 0L,
    val sha256: String = "",
    val addedAtEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class ExportSettings(
    val ratio: AspectRatioMode = AspectRatioMode.LANDSCAPE_16_9,
    val quality: ExportQuality = ExportQuality.HD_720P,
    val fps: Int = 30,
    val startSec: Float = 0f,
    val endSec: Float = 15f,
    val includeAudio: Boolean = true
)

@Serializable
data class StudioProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "New Cartoon Episode",
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val durationSec: Float = 15f,
    val windowStartSec: Float = 0f,
    val aspectRatio: AspectRatioMode = AspectRatioMode.LANDSCAPE_16_9,
    val liteMode: Boolean = false,
    val followSelectedObject: Boolean = false,
    val cameraTarget: Vec3 = Vec3(0f, 0.8f, 0f),
    val cameraYawDeg: Float = 38f,
    val cameraPitchDeg: Float = 24f,
    val cameraDistance: Float = 9.5f,
    val cameraFovDeg: Float = 45f,
    val objects: List<SceneObject> = emptyList(),
    val cameraKeyframes: List<CameraKeyframe> = emptyList(),
    val audioTracks: List<AudioTrackState> = listOf(
        AudioTrackState(1, "Track 1 (SFX)"),
        AudioTrackState(2, "Track 2 (Voice/Foley)"),
        AudioTrackState(3, "Track 3 (Music/Ambience)")
    ),
    val audioClips: List<AudioClipEvent> = emptyList(),
    val masterVolume: Float = 1.0f,
    val limiterEnabled: Boolean = true,
    val snapAudioToKeyframes: Boolean = true,
    val thumbnailRelativePath: String? = null
)

object StudioPresets {
    val COLOR_SWATCHES = listOf(
        "#EF4444", // Red
        "#22C55E", // Green
        "#2563EB", // Blue
        "#FACC15", // Yellow
        "#A855F7", // Purple
        "#FFFFFF", // White
        "#1E293B"  // Dark Slate
    )

    fun createDefaultDemoProject(name: String = "Demo Road Episode"): StudioProject {
        val road = SceneObject(
            name = "Demo Modular Road",
            category = AssetCategory.WORLD,
            isBuiltInDemoRoad = true,
            colorHex = "#334155",
            physics = PhysicsConfig(mode = PhysicsMode.STATIC)
        )
        val demoCar = SceneObject(
            name = "Hero Cartoon Car",
            category = AssetCategory.VEHICLE,
            isBuiltInDemoCar = true,
            pos = Vec3(0f, 0f, 0f),
            colorHex = "#EF4444",
            eyesOpen = true,
            blinkEnabled = true,
            lightsOn = true,
            doorsOpen = false,
            autoSyncWheels = true,
            snapLockRoad = true,
            parts = listOf(
                PartControlState("Left Door"),
                PartControlState("Right Door"),
                PartControlState("Roof Beacon"),
                PartControlState("Front Wheels", spinAxis = SpinAxis.X),
                PartControlState("Rear Wheels", spinAxis = SpinAxis.X)
            ),
            physics = PhysicsConfig(mode = PhysicsMode.KINEMATIC),
            keyframes = listOf(
                ObjectKeyframe(
                    timeSec = 0f,
                    pos = Vec3(0f, 0f, -6f),
                    colorHex = "#EF4444",
                    lightsOn = true
                ),
                ObjectKeyframe(
                    timeSec = 4f,
                    pos = Vec3(0f, 0f, 4f),
                    colorHex = "#EF4444",
                    lightsOn = true,
                    fxType = FxType.DUST
                )
            )
        )
        return StudioProject(
            name = name,
            durationSec = 15f,
            objects = listOf(road, demoCar),
            cameraKeyframes = listOf(
                CameraKeyframe(timeSec = 0f, target = Vec3(0f, 0.8f, -4f), yawDeg = 38f, pitchDeg = 22f, distance = 9.5f),
                CameraKeyframe(timeSec = 4f, target = Vec3(0f, 0.8f, 3f), yawDeg = 28f, pitchDeg = 18f, distance = 8.5f)
            )
        )
    }
}
