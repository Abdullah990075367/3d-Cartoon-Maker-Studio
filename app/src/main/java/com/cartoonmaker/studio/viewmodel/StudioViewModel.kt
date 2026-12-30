package com.cartoonmaker.studio.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cartoonmaker.studio.audio.AudioMixerEngine
import com.cartoonmaker.studio.engine.GlbGltfLoader
import com.cartoonmaker.studio.engine.KeyframeEvaluator
import com.cartoonmaker.studio.engine.PhysicsEngine3D
import com.cartoonmaker.studio.engine.StudioRenderer
import com.cartoonmaker.studio.export.ButterVideoExporter
import com.cartoonmaker.studio.export.ExportProgress
import com.cartoonmaker.studio.model.*
import com.cartoonmaker.studio.storage.PermanentStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class StudioScreenMode { HOME, STUDIO }
enum class StudioDockTab { OBJECTS, CAMERA, KEYFRAMES, PHYSICS, AUDIO, LIBRARY }
enum class ObjectSubTab { MOVE, SIZE, ANIM, PARTS, COLOR_FX }

data class StudioUiState(
    val screenMode: StudioScreenMode = StudioScreenMode.HOME,
    val projects: List<StudioProject> = emptyList(),
    val libraryAssets: List<LibraryAsset> = emptyList(),
    val soundBank: List<SoundBankItem> = emptyList(),
    val activeProject: StudioProject = StudioPresets.createDefaultDemoProject(),
    val selectedObjectId: String? = null,
    val selectedAudioClipId: String? = null,
    val activeDockTab: StudioDockTab = StudioDockTab.OBJECTS,
    val activeObjectSubTab: ObjectSubTab = ObjectSubTab.MOVE,
    val currentTimeSec: Float = 0f,
    val isPlaying: Boolean = false,
    val loopEnabled: Boolean = true,
    val fps: Int = 60,
    val isSaved: Boolean = true,
    val moveGap: Float = 0.5f,
    val camGap: Float = 0.8f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val copiedKeyframe: ObjectKeyframe? = null,
    val statusBanner: String? = null,
    val showObjectManager: Boolean = false,
    val showExportModal: Boolean = false,
    val exportSettings: ExportSettings = ExportSettings(),
    val exportProgress: ExportProgress? = null,
    val lastExportedFile: File? = null,
    val masterPeakLevel: Float = 0f
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    val storage = PermanentStorageManager(application)
    val audioMixer = AudioMixerEngine(storage)
    val videoExporter = ButterVideoExporter(storage, audioMixer)

    private val _ui = MutableStateFlow(StudioUiState())
    val ui: StateFlow<StudioUiState> = _ui.asStateFlow()

    val renderer = StudioRenderer(storage) { fpsVal ->
        _ui.update { it.copy(fps = fpsVal) }
    }

    private val undoStack = ArrayDeque<StudioProject>()
    private val redoStack = ArrayDeque<StudioProject>()
    private var playbackJob: Job? = null
    private var dirtyFlag = false

    init {
        refreshAllStorage()
        startAutoSaveLoop()
    }

    fun refreshAllStorage() {
        val projs = storage.listProjects()
        val lib = storage.listLibraryAssets()
        val sounds = storage.listSoundBank()
        _ui.update { it.copy(projects = projs, libraryAssets = lib, soundBank = sounds) }
    }

    private fun startAutoSaveLoop() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(2500L)
                if (dirtyFlag && _ui.value.screenMode == StudioScreenMode.STUDIO) {
                    val saved = storage.saveProject(_ui.value.activeProject)
                    dirtyFlag = false
                    _ui.update {
                        it.copy(
                            activeProject = saved,
                            isSaved = true,
                            projects = storage.listProjects()
                        )
                    }
                }
            }
        }
    }

    private fun mutateProject(recordUndo: Boolean = true, transform: (StudioProject) -> StudioProject) {
        val cur = _ui.value.activeProject
        if (recordUndo) {
            undoStack.addLast(cur)
            if (undoStack.size > 40) undoStack.removeFirst()
            redoStack.clear()
        }
        val next = transform(cur)
        dirtyFlag = true
        renderer.currentProject = next
        _ui.update {
            it.copy(
                activeProject = next,
                isSaved = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStack.addLast(_ui.value.activeProject)
        dirtyFlag = true
        renderer.currentProject = prev
        _ui.update {
            it.copy(
                activeProject = prev,
                isSaved = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_ui.value.activeProject)
        dirtyFlag = true
        renderer.currentProject = next
        _ui.update {
            it.copy(
                activeProject = next,
                isSaved = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    // --- PROJECT MANAGEMENT ---
    fun createNewProject(name: String) {
        val proj = storage.saveProject(StudioPresets.createDefaultDemoProject(name.ifBlank { "Cartoon Episode" }))
        openProject(proj)
    }

    fun openProject(project: StudioProject) {
        stopPlayback()
        undoStack.clear(); redoStack.clear()
        val firstObj = project.objects.firstOrNull { !it.isBuiltInDemoRoad }?.id ?: project.objects.firstOrNull()?.id
        renderer.currentProject = project
        renderer.currentTimeSec = 0f
        renderer.selectedObjectId = firstObj
        _ui.update {
            it.copy(
                screenMode = StudioScreenMode.STUDIO,
                activeProject = project,
                selectedObjectId = firstObj,
                currentTimeSec = 0f,
                isSaved = true,
                canUndo = false,
                canRedo = false,
                exportSettings = it.exportSettings.copy(endSec = project.durationSec, ratio = project.aspectRatio),
                projects = storage.listProjects()
            )
        }
    }

    fun goHome() {
        stopPlayback()
        if (dirtyFlag) {
            storage.saveProject(_ui.value.activeProject)
            dirtyFlag = false
        }
        refreshAllStorage()
        _ui.update { it.copy(screenMode = StudioScreenMode.HOME, isSaved = true) }
    }

    fun renameProject(id: String, newName: String) {
        storage.renameProject(id, newName)
        refreshAllStorage()
    }

    fun duplicateProject(id: String) {
        storage.duplicateProject(id)
        refreshAllStorage()
    }

    fun deleteProject(id: String) {
        storage.deleteProject(id)
        refreshAllStorage()
    }

    fun importProjectJson(uri: Uri) {
        val imported = storage.importProjectFromUri(uri)
        if (imported != null) {
            refreshAllStorage()
            showBanner("Imported project: ${imported.name}")
        } else {
            showBanner("Could not parse project JSON")
        }
    }

    fun exportCurrentProjectJson(): File {
        val file = storage.exportProjectJsonFile(_ui.value.activeProject)
        showBanner("Saved JSON to Android/data/.../exports/${file.name}")
        return file
    }

    // --- PLAYBACK & TIMELINE ---
    fun togglePlay() {
        if (_ui.value.isPlaying) stopPlayback() else startPlayback()
    }

    private fun startPlayback() {
        playbackJob?.cancel()
        _ui.update { it.copy(isPlaying = true) }
        renderer.isPlaying = true
        playbackJob = viewModelScope.launch {
            var lastNs = System.nanoTime()
            while (isActive && _ui.value.isPlaying) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = now
                val dur = _ui.value.activeProject.durationSec.coerceAtLeast(2f)
                var nextT = _ui.value.currentTimeSec + dt
                if (nextT >= dur) {
                    if (_ui.value.loopEnabled) nextT = 0f
                    else {
                        nextT = dur
                        stopPlayback()
                    }
                }
                setCurrentTime(nextT)
            }
        }
    }

    fun stopPlayback(resetToZero: Boolean = false) {
        playbackJob?.cancel()
        renderer.isPlaying = false
        _ui.update { it.copy(isPlaying = false) }
        if (resetToZero) setCurrentTime(0f)
    }

    fun toggleLoop() = _ui.update { it.copy(loopEnabled = !it.loopEnabled) }

    fun setCurrentTime(tSec: Float) {
        val clamped = tSec.coerceIn(0f, _ui.value.activeProject.durationSec.coerceAtLeast(2f))
        renderer.currentTimeSec = clamped
        _ui.update { it.copy(currentTimeSec = clamped) }
    }

    fun setProjectDuration(durSec: Float) {
        mutateProject { it.copy(durationSec = durSec.coerceIn(2f, 3600f)) }
    }

    fun setWindowStart(startSec: Float) {
        mutateProject(recordUndo = false) { it.copy(windowStartSec = startSec.coerceIn(0f, (it.durationSec - 30f).coerceAtLeast(0f))) }
    }

    fun toggleAspectRatio() {
        mutateProject {
            val next = if (it.aspectRatio == AspectRatioMode.LANDSCAPE_16_9) AspectRatioMode.VERTICAL_9_16 else AspectRatioMode.LANDSCAPE_16_9
            it.copy(aspectRatio = next)
        }
    }

    fun toggleLiteMode() {
        mutateProject(recordUndo = false) { it.copy(liteMode = !it.liteMode) }
    }

    // --- 1-CLICK MASTER KEYFRAME (Camera + All Objects) ---
    fun addMasterKeyframe() {
        val t = _ui.value.currentTimeSec
        mutateProject { proj ->
            val camEval = KeyframeEvaluator.evaluateCamera(proj, t)
            val newCamKf = CameraKeyframe(
                timeSec = t,
                target = camEval.target,
                yawDeg = camEval.yawDeg,
                pitchDeg = camEval.pitchDeg,
                distance = camEval.distance,
                fovDeg = camEval.fovDeg
            )
            val updatedCamKfs = (proj.cameraKeyframes.filterNot { kotlin.math.abs(it.timeSec - t) < 0.05f } + newCamKf)
                .sortedBy { it.timeSec }

            val updatedObjs = proj.objects.map { obj ->
                if (obj.isBuiltInDemoRoad) obj
                else {
                    val eval = KeyframeEvaluator.evaluateObject(obj, t)
                    val kf = ObjectKeyframe(
                        timeSec = t,
                        pos = eval.pos,
                        rotDeg = eval.rotDeg,
                        scale = eval.scale,
                        visible = eval.visible,
                        eyesOpen = obj.eyesOpen,
                        blinkEnabled = obj.blinkEnabled,
                        lightsOn = obj.lightsOn,
                        doorsOpen = obj.doorsOpen,
                        colorHex = obj.colorHex,
                        colorBlend = obj.colorBlend,
                        wheelSpeed = obj.wheelSpeed,
                        autoSyncWheels = obj.autoSyncWheels,
                        animType = obj.activeAnim
                    )
                    val merged = (obj.keyframes.filterNot { kotlin.math.abs(it.timeSec - t) < 0.05f } + kf)
                        .sortedBy { it.timeSec }
                    obj.copy(keyframes = merged)
                }
            }
            proj.copy(objects = updatedObjs, cameraKeyframes = updatedCamKfs)
        }
        showBanner("Master Keyframe added at ${String.format("%.2f", t)}s")
    }

    // --- OBJECT SELECTION & MUTATION ---
    fun selectObject(id: String) {
        renderer.selectedObjectId = id
        _ui.update { it.copy(selectedObjectId = id) }
    }

    fun updateSelectedObject(transform: (SceneObject) -> SceneObject) {
        val selId = _ui.value.selectedObjectId ?: return
        mutateProject { proj ->
            proj.copy(objects = proj.objects.map { if (it.id == selId) transform(it) else it })
        }
    }

    fun nudgeSelectedPosition(dx: Float, dy: Float, dz: Float) {
        val gap = _ui.value.moveGap
        updateSelectedObject { obj ->
            val newY = if (obj.snapLockRoad && dy == 0f) 0f else (obj.pos.y + dy * gap)
            val nextPos = Vec3(obj.pos.x + dx * gap, newY, obj.pos.z + dz * gap)
            obj.copy(pos = nextPos)
        }
    }

    fun nudgeSelectedRotation(drx: Float, dry: Float, drz: Float) {
        updateSelectedObject { obj ->
            obj.copy(rotDeg = Vec3(obj.rotDeg.x + drx, obj.rotDeg.y + dry, obj.rotDeg.z + drz))
        }
    }

    fun addSelectedObjectKeyframe(tag: String = "move", fxType: FxType = FxType.NONE, sfxType: BuiltInSfxType = BuiltInSfxType.NONE, sfxVol: Float = 0.85f, easing: EasingType = EasingType.SMOOTH) {
        val t = _ui.value.currentTimeSec
        updateSelectedObject { obj ->
            val kf = ObjectKeyframe(
                timeSec = t,
                pos = obj.pos,
                rotDeg = obj.rotDeg,
                scale = obj.scale,
                easing = easing,
                wheelSpeed = obj.wheelSpeed,
                autoSyncWheels = obj.autoSyncWheels,
                visible = obj.visible,
                eyesOpen = obj.eyesOpen,
                blinkEnabled = obj.blinkEnabled,
                lightsOn = obj.lightsOn,
                doorsOpen = obj.doorsOpen,
                colorHex = obj.colorHex,
                colorBlend = obj.colorBlend,
                animType = obj.activeAnim,
                glbClipName = obj.glbClipName,
                fxType = fxType,
                sfxType = sfxType,
                sfxVolume = sfxVol,
                keyframeTag = tag
            )
            val merged = (obj.keyframes.filterNot { kotlin.math.abs(it.timeSec - t) < 0.05f && it.keyframeTag == tag } + kf)
                .sortedBy { it.timeSec }
            obj.copy(keyframes = merged)
        }
        showBanner("Saved $tag keyframe at ${String.format("%.2f", t)}s")
    }

    fun deleteObjectKeyframe(objectId: String, kfId: String) {
        mutateProject { proj ->
            proj.copy(objects = proj.objects.map { obj ->
                if (obj.id == objectId) obj.copy(keyframes = obj.keyframes.filterNot { it.id == kfId }) else obj
            })
        }
    }

    fun copyKeyframe(kf: ObjectKeyframe) {
        _ui.update { it.copy(copiedKeyframe = kf) }
        showBanner("Keyframe copied")
    }

    fun pasteKeyframeToSelected() {
        val copied = _ui.value.copiedKeyframe ?: return
        val t = _ui.value.currentTimeSec
        updateSelectedObject { obj ->
            val pasted = copied.copy(id = UUID.randomUUID().toString(), timeSec = t)
            obj.copy(keyframes = (obj.keyframes + pasted).sortedBy { it.timeSec })
        }
        showBanner("Keyframe pasted at ${String.format("%.2f", t)}s")
    }

    fun shiftKeyframesAhead(deltaSec: Float) {
        val t = _ui.value.currentTimeSec
        mutateProject { proj ->
            proj.copy(
                objects = proj.objects.map { obj ->
                    obj.copy(keyframes = obj.keyframes.map { kf ->
                        if (kf.timeSec >= t) kf.copy(timeSec = (kf.timeSec + deltaSec).coerceAtLeast(0f)) else kf
                    }.sortedBy { it.timeSec })
                },
                cameraKeyframes = proj.cameraKeyframes.map { ck ->
                    if (ck.timeSec >= t) ck.copy(timeSec = (ck.timeSec + deltaSec).coerceAtLeast(0f)) else ck
                }.sortedBy { it.timeSec }
            )
        }
        showBanner("Shifted keyframes ahead by ${deltaSec}s")
    }

    fun clearAllKeyframes() {
        mutateProject { proj ->
            proj.copy(
                objects = proj.objects.map { it.copy(keyframes = emptyList()) },
                cameraKeyframes = emptyList()
            )
        }
        showBanner("Cleared all keyframes")
    }

    // --- OBJECT MANAGER ACTIONS ---
    fun addDemoCar() {
        val car = SceneObject(
            name = "Cartoon Car ${_ui.value.activeProject.objects.size + 1}",
            category = AssetCategory.VEHICLE,
            isBuiltInDemoCar = true,
            pos = Vec3(2.2f, 0f, 0f),
            colorHex = StudioPresets.COLOR_SWATCHES.random(),
            physics = PhysicsConfig(mode = PhysicsMode.KINEMATIC)
        )
        mutateProject { it.copy(objects = it.objects + car) }
        selectObject(car.id)
    }

    fun addPhysicsBall() {
        val ball = SceneObject(
            name = "Dynamic Ball ${_ui.value.activeProject.objects.size + 1}",
            category = AssetCategory.MODEL,
            pos = Vec3(0f, 2.5f, 2f),
            colorHex = "#FACC15",
            physics = PhysicsConfig(mode = PhysicsMode.DYNAMIC_BALLS)
        )
        mutateProject { it.copy(objects = it.objects + ball) }
        selectObject(ball.id)
    }

    fun addLiquidZone() {
        val pit = SceneObject(
            name = "Paint Pit Liquid",
            category = AssetCategory.WORLD,
            pos = Vec3(0f, 0f, 4f),
            colorHex = "#2563EB",
            physics = PhysicsConfig(mode = PhysicsMode.LIQUID, liquidMode = LiquidMode.FLOAT)
        )
        mutateProject { it.copy(objects = it.objects + pit) }
        selectObject(pit.id)
    }

    fun cloneObject(id: String) {
        val orig = _ui.value.activeProject.objects.firstOrNull { it.id == id } ?: return
        val copy = orig.copy(
            id = UUID.randomUUID().toString(),
            name = "${orig.name} (Clone)",
            pos = orig.pos.copy(x = orig.pos.x + 2.2f)
        )
        mutateProject { it.copy(objects = it.objects + copy) }
        selectObject(copy.id)
    }

    fun removeObject(id: String) {
        mutateProject { it.copy(objects = it.objects.filterNot { o -> o.id == id }) }
        val fallback = _ui.value.activeProject.objects.firstOrNull()?.id
        renderer.selectedObjectId = fallback
        _ui.update { it.copy(selectedObjectId = fallback) }
    }

    fun reorderObject(id: String, moveUp: Boolean) {
        mutateProject { proj ->
            val list = proj.objects.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@mutateProject proj
            val target = if (moveUp) idx - 1 else idx + 1
            if (target in list.indices) {
                val item = list.removeAt(idx)
                list.add(target, item)
            }
            proj.copy(objects = list)
        }
    }

    // --- CAMERA CONTROLS ---
    fun orbitCamera(dYaw: Float, dPitch: Float) {
        mutateProject(recordUndo = false) {
            it.copy(
                cameraYawDeg = (it.cameraYawDeg + dYaw) % 360f,
                cameraPitchDeg = (it.cameraPitchDeg + dPitch).coerceIn(-75f, 85f)
            )
        }
    }

    fun panCamera(dx: Float, dy: Float, dz: Float) {
        val g = _ui.value.camGap
        mutateProject(recordUndo = false) {
            it.copy(cameraTarget = Vec3(it.cameraTarget.x + dx * g, it.cameraTarget.y + dy * g, it.cameraTarget.z + dz * g))
        }
    }

    fun zoomCamera(deltaDist: Float) {
        mutateProject(recordUndo = false) {
            it.copy(cameraDistance = (it.cameraDistance + deltaDist).coerceIn(2.0f, 60f))
        }
    }

    fun setCameraFov(fov: Float) {
        mutateProject(recordUndo = false) { it.copy(cameraFovDeg = fov.coerceIn(22f, 70f)) }
    }

    fun toggleFollowSelected() {
        mutateProject(recordUndo = false) { it.copy(followSelectedObject = !it.followSelectedObject) }
    }

    fun frameSelectedObject() {
        val sel = _ui.value.activeProject.objects.firstOrNull { it.id == _ui.value.selectedObjectId } ?: return
        val eval = KeyframeEvaluator.evaluateObject(sel, _ui.value.currentTimeSec)
        mutateProject(recordUndo = false) {
            it.copy(cameraTarget = Vec3(eval.pos.x, eval.pos.y + 0.9f, eval.pos.z), cameraDistance = 7.5f)
        }
    }

    fun addCameraKeyframe(easing: EasingType = EasingType.SMOOTH) {
        val t = _ui.value.currentTimeSec
        mutateProject { proj ->
            val ck = CameraKeyframe(
                timeSec = t,
                target = proj.cameraTarget,
                yawDeg = proj.cameraYawDeg,
                pitchDeg = proj.cameraPitchDeg,
                distance = proj.cameraDistance,
                fovDeg = proj.cameraFovDeg,
                easing = easing
            )
            val merged = (proj.cameraKeyframes.filterNot { kotlin.math.abs(it.timeSec - t) < 0.05f } + ck).sortedBy { it.timeSec }
            proj.copy(cameraKeyframes = merged)
        }
        showBanner("Camera keyframe saved at ${String.format("%.2f", t)}s")
    }

    // --- PHYSICS BAKE ---
    fun bakePhysics() {
        viewModelScope.launch(Dispatchers.Default) {
            val baked = PhysicsEngine3D.bakeProjectPhysics(_ui.value.activeProject, fps = 30)
            mutateProject { baked }
            showBanner("30fps Physics Baked!")
        }
    }

    fun clearBakedPhysics() {
        mutateProject { PhysicsEngine3D.clearBakedPhysics(it) }
        showBanner("Baked physics cleared")
    }

    // --- 3D LIBRARY (.GLB / .GLTF / .ZIP) ---
    fun import3dAsset(uri: Uri, category: AssetCategory, addToSceneImmediately: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = storage.importAssetToLibrary(uri, category)
            res.onSuccess { asset ->
                refreshAllStorage()
                if (addToSceneImmediately && _ui.value.screenMode == StudioScreenMode.STUDIO) {
                    addLibraryAssetToScene(asset)
                } else {
                    showBanner("Saved ${asset.name} permanently in Android/data/")
                }
            }.onFailure { err ->
                showBanner("Import failed: ${err.message}")
            }
        }
    }

    fun addLibraryAssetToScene(asset: LibraryAsset) {
        val file = storage.resolvePermanentFile(asset.relativePath)
        val loaded = GlbGltfLoader.loadFromFile(file, AssetScaleMode.AUTO_FIT_2_8U).getOrNull()
        val obj = SceneObject(
            name = asset.name,
            category = asset.category,
            assetRelativePath = asset.relativePath,
            parts = loaded?.detectedPartNames?.map { PartControlState(it) } ?: emptyList(),
            availableGlbClips = loaded?.animationClipNames ?: emptyList(),
            morphTargets = loaded?.morphTargetNames?.associateWith { 0f } ?: emptyMap(),
            physics = PhysicsConfig(mode = if (asset.category == AssetCategory.WORLD) PhysicsMode.STATIC else PhysicsMode.KINEMATIC)
        )
        mutateProject { it.copy(objects = it.objects + obj) }
        selectObject(obj.id)
        showBanner("Added ${asset.name} to 3D Scene")
    }

    // --- SOUND BANK & 3-TRACK AUDIO TIMELINE ---
    fun importSoundBankFile(uri: Uri, category: SoundCategory) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = storage.importAudioToSoundBank(uri, category)
            res.onSuccess { list ->
                refreshAllStorage()
                showBanner("Added ${list.size} sound(s) to permanent Sound Bank")
            }.onFailure { err ->
                showBanner("Audio import error: ${err.message}")
            }
        }
    }

    fun dropBuiltInSfxOnTimeline(sfx: BuiltInSfxType, trackIdx: Int = 1) {
        if (sfx == BuiltInSfxType.NONE) return
        val t = _ui.value.currentTimeSec
        val clip = AudioClipEvent(
            trackIndex = trackIdx.coerceIn(1, 3),
            builtInSfx = sfx,
            label = sfx.key,
            startSec = t,
            durationSec = 0.8f
        )
        mutateProject { it.copy(audioClips = it.audioClips + clip) }
        audioMixer.playBuiltInSfxAsync(sfx)
        _ui.update { it.copy(selectedAudioClipId = clip.id) }
    }

    fun dropSoundBankItemOnTimeline(item: SoundBankItem, trackIdx: Int = 1) {
        val clip = AudioClipEvent(
            trackIndex = trackIdx.coerceIn(1, 3),
            soundId = item.id,
            label = item.name,
            startSec = _ui.value.currentTimeSec,
            durationSec = item.durationSec
        )
        mutateProject { it.copy(audioClips = it.audioClips + clip) }
        _ui.update { it.copy(selectedAudioClipId = clip.id) }
    }

    fun toggleTrackFlag(trackIdx: Int, flag: String) {
        mutateProject { proj ->
            proj.copy(audioTracks = proj.audioTracks.map { tr ->
                if (tr.trackIndex != trackIdx) tr else when (flag) {
                    "mute" -> tr.copy(muted = !tr.muted)
                    "solo" -> tr.copy(solo = !tr.solo)
                    "lock" -> tr.copy(locked = !tr.locked)
                    else -> tr
                }
            })
        }
    }

    fun updateAudioClip(clipId: String, transform: (AudioClipEvent) -> AudioClipEvent) {
        mutateProject { proj ->
            proj.copy(audioClips = proj.audioClips.map { if (it.id == clipId) transform(it) else it })
        }
    }

    fun deleteAudioClip(clipId: String) {
        mutateProject { proj -> proj.copy(audioClips = proj.audioClips.filterNot { it.id == clipId }) }
        if (_ui.value.selectedAudioClipId == clipId) _ui.update { it.copy(selectedAudioClipId = null) }
    }

    fun exportWavMix() {
        viewModelScope.launch(Dispatchers.IO) {
            val proj = _ui.value.activeProject
            val (_, peak) = audioMixer.mixProjectToStereoPcm(proj, 0f, proj.durationSec)
            val file = audioMixer.exportProjectWav(proj, 0f, proj.durationSec)
            _ui.update { it.copy(masterPeakLevel = peak, lastExportedFile = file) }
            showBanner("Exported WAV permanently: ${file.name}")
        }
    }

    // --- BUTTER VIDEO EXPORT ---
    fun startButterExport() {
        val proj = _ui.value.activeProject
        val settings = _ui.value.exportSettings
        stopPlayback()
        viewModelScope.launch(Dispatchers.Default) {
            val res = videoExporter.exportMp4(proj, settings) { prog ->
                _ui.update { it.copy(exportProgress = prog) }
            }
            res.onSuccess { file ->
                _ui.update { it.copy(lastExportedFile = file, exportProgress = null) }
                showBanner("MP4 saved permanently: Android/data/.../exports/${file.name}")
            }.onFailure { err ->
                _ui.update { it.copy(exportProgress = null) }
                showBanner("Export stopped: ${err.message}")
            }
        }
    }

    // --- UI NAVIGATION HELPERS ---
    fun setDockTab(tab: StudioDockTab) = _ui.update { it.copy(activeDockTab = tab) }
    fun setObjectSubTab(tab: ObjectSubTab) = _ui.update { it.copy(activeObjectSubTab = tab) }
    fun setMoveGap(g: Float) = _ui.update { it.copy(moveGap = g.coerceIn(0.02f, 6.0f)) }
    fun setCamGap(g: Float) = _ui.update { it.copy(camGap = g.coerceIn(0.05f, 6.0f)) }
    fun setShowObjectManager(show: Boolean) = _ui.update { it.copy(showObjectManager = show) }
    fun setShowExportModal(show: Boolean) = _ui.update { it.copy(showExportModal = show) }
    fun updateExportSettings(fn: (ExportSettings) -> ExportSettings) = _ui.update { it.copy(exportSettings = fn(it.exportSettings)) }
    fun selectAudioClip(id: String?) = _ui.update { it.copy(selectedAudioClipId = id) }

    fun testParticleFx(type: FxType, colorHex: String) {
        val sel = _ui.value.activeProject.objects.firstOrNull { it.id == _ui.value.selectedObjectId }
        val origin = sel?.pos?.copy(y = sel.pos.y + 1.2f) ?: Vec3(0f, 1.2f, 0f)
        renderer.triggerTestFx(type, origin, colorHex, 1.2f, 1.2f, 1.4f)
    }

    fun showBanner(msg: String) {
        _ui.update { it.copy(statusBanner = msg) }
        viewModelScope.launch {
            delay(3500L)
            if (_ui.value.statusBanner == msg) _ui.update { it.copy(statusBanner = null) }
        }
    }
}
