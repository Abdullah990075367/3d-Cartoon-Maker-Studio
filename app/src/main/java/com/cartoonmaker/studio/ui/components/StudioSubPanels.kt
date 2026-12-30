package com.cartoonmaker.studio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartoonmaker.studio.model.*
import com.cartoonmaker.studio.ui.theme.*
import com.cartoonmaker.studio.viewmodel.StudioUiState
import com.cartoonmaker.studio.viewmodel.StudioViewModel

@Composable
fun CameraControlPanel(ui: StudioUiState, vm: StudioViewModel) {
    val proj = ui.activeProject
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Camera Pad & Framing", fontWeight = FontWeight.Bold, color = StudioPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { vm.orbitCamera(-12f, 0f) }) { Text("Orbit L") }
            Button(onClick = { vm.orbitCamera(12f, 0f) }) { Text("Orbit R") }
            Button(onClick = { vm.orbitCamera(0f, 8f) }) { Text("Angle +") }
            Button(onClick = { vm.orbitCamera(0f, -8f) }) { Text("Angle -") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { vm.panCamera(-1f, 0f, 0f) }) { Text("Pan L") }
            OutlinedButton(onClick = { vm.panCamera(1f, 0f, 0f) }) { Text("Pan R") }
            OutlinedButton(onClick = { vm.zoomCamera(-1.2f) }) { Text("Zoom +") }
            OutlinedButton(onClick = { vm.zoomCamera(1.2f) }) { Text("Zoom -") }
        }
        Text("Camera FOV: ${proj.cameraFovDeg.toInt()}° (22°–70°)", fontSize = 12.sp)
        Slider(value = proj.cameraFovDeg, onValueChange = { vm.setCameraFov(it) }, valueRange = 22f..70f)

        Text("Camera Gap: ${"%.2f".format(ui.camGap)}", fontSize = 12.sp)
        Slider(value = ui.camGap, onValueChange = { vm.setCamGap(it) }, valueRange = 0.05f..6.0f)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = proj.followSelectedObject, onClick = { vm.toggleFollowSelected() }, label = { Text("Follow Selected") })
            OutlinedButton(onClick = { vm.frameSelectedObject() }) { Text("Frame Active") }
            Button(onClick = { vm.addCameraKeyframe() }) { Text("+ Cam KF") }
        }
    }
}

@Composable
fun PhysicsPanel(ui: StudioUiState, vm: StudioViewModel) {
    val obj = ui.activeProject.objects.firstOrNull { it.id == ui.selectedObjectId }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Native 3D Physics Engine (30fps Deterministic Baker)", fontWeight = FontWeight.Bold, color = StudioPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { vm.addPhysicsBall() }) { Text("+ Dynamic Ball") }
            Button(onClick = { vm.addLiquidZone() }) { Text("+ Liquid Pit") }
        }
        if (obj != null) {
            Text("Object: ${obj.name}", fontSize = 12.sp, color = Color.White)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PhysicsMode.entries) { mode ->
                    FilterChip(
                        selected = obj.physics.mode == mode,
                        onClick = { vm.updateSelectedObject { it.copy(physics = it.physics.copy(mode = mode)) } },
                        label = { Text(mode.name, fontSize = 11.sp) }
                    )
                }
            }
            Text("Mass: ${"%.1f".format(obj.physics.mass)} | Bounce: ${"%.2f".format(obj.physics.bounce)} | Friction: ${"%.2f".format(obj.physics.friction)}", fontSize = 11.sp)
            Slider(value = obj.physics.mass, onValueChange = { v -> vm.updateSelectedObject { it.copy(physics = it.physics.copy(mass = v)) } }, valueRange = 0.2f..10f)
            Slider(value = obj.physics.bounce, onValueChange = { v -> vm.updateSelectedObject { it.copy(physics = it.physics.copy(bounce = v)) } }, valueRange = 0f..1f)
            Slider(value = obj.physics.friction, onValueChange = { v -> vm.updateSelectedObject { it.copy(physics = it.physics.copy(friction = v)) } }, valueRange = 0f..1f)

            if (obj.physics.mode == PhysicsMode.LIQUID) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidMode.entries.forEach { lm ->
                        FilterChip(
                            selected = obj.physics.liquidMode == lm,
                            onClick = { vm.updateSelectedObject { it.copy(physics = it.physics.copy(liquidMode = lm)) } },
                            label = { Text(lm.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.bakePhysics() }, modifier = Modifier.weight(1f)) { Text("Bake 30fps Physics") }
            OutlinedButton(onClick = { vm.clearBakedPhysics() }, modifier = Modifier.weight(1f)) { Text("Clear Bake") }
        }
    }
}

@Composable
fun KeyframesPanel(ui: StudioUiState, vm: StudioViewModel) {
    var filterTag by remember { mutableStateOf("all") }
    Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { vm.shiftKeyframesAhead(1f) }) { Text("+1s Shift") }
            OutlinedButton(onClick = { vm.shiftKeyframesAhead(-1f) }) { Text("-1s Shift") }
            OutlinedButton(onClick = { vm.pasteKeyframeToSelected() }, enabled = ui.copiedKeyframe != null) { Text("Paste KF") }
            OutlinedButton(onClick = { vm.clearAllKeyframes() }) { Text("Clear All", color = StudioDanger) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("all", "move", "color", "anim", "fx").forEach { tag ->
                FilterChip(selected = filterTag == tag, onClick = { filterTag = tag }, label = { Text(tag.uppercase(), fontSize = 10.sp) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ui.activeProject.objects.filter { it.keyframes.isNotEmpty() }, key = { it.id }) { obj ->
                val list = obj.keyframes.filter { filterTag == "all" || it.keyframeTag == filterTag }
                if (list.isNotEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = StudioCard)) {
                        Column(Modifier.padding(8.dp)) {
                            Text("${obj.name} (${list.size} KFs)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StudioPrimary)
                            list.forEach { kf ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "${"%.2f".format(kf.timeSec)}s [${kf.keyframeTag}] ${kf.easing.name}",
                                        fontSize = 11.sp,
                                        modifier = Modifier.weight(1f).clickable { vm.setCurrentTime(kf.timeSec) }
                                    )
                                    IconButton(onClick = { vm.copyKeyframe(kf) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { vm.deleteObjectKeyframe(obj.id, kf.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Del", tint = StudioDanger, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AudioStudioPanel(ui: StudioUiState, vm: StudioViewModel, onPickAudioFile: () -> Unit) {
    var activeTrack by remember { mutableIntStateOf(1) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onPickAudioFile) { Text("+ Import Audio/ZIP") }
            OutlinedButton(onClick = { vm.exportWavMix() }) { Text("Export WAV") }
            Text("Peak: ${(ui.masterPeakLevel * 100).toInt()}%", fontSize = 11.sp, color = StudioSuccess)
        }

        // 3-Track Mixer Strip (TRK 1/2/3 with Mute/Solo/Lock)
        ui.activeProject.audioTracks.forEach { tr ->
            val clips = ui.activeProject.audioClips.filter { it.trackIndex == tr.trackIndex }
            Card(colors = CardDefaults.cardColors(containerColor = if (activeTrack == tr.trackIndex) StudioCard else StudioSurface)) {
                Column(Modifier.padding(8.dp).clickable { activeTrack = tr.trackIndex }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("TRK ${tr.trackIndex}", fontWeight = FontWeight.Bold, color = StudioPrimary, modifier = Modifier.weight(1f))
                        FilterChip(selected = tr.muted, onClick = { vm.toggleTrackFlag(tr.trackIndex, "mute") }, label = { Text("M", fontSize = 10.sp) })
                        FilterChip(selected = tr.solo, onClick = { vm.toggleTrackFlag(tr.trackIndex, "solo") }, label = { Text("S", fontSize = 10.sp) })
                        FilterChip(selected = tr.locked, onClick = { vm.toggleTrackFlag(tr.trackIndex, "lock") }, label = { Text("L", fontSize = 10.sp) })
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(clips, key = { it.id }) { clip ->
                            Surface(
                                color = if (clip.id == ui.selectedAudioClipId) StudioAccent else StudioPrimary.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.clickable { vm.selectAudioClip(clip.id) }
                            ) {
                                Text("${clip.label} @${"%.1f".format(clip.startSec)}s", fontSize = 11.sp, modifier = Modifier.padding(6.dp))
                            }
                        }
                    }
                }
            }
        }

        // Tap-to-Drop Built-in SFX Pads
        Text("Tap-to-Drop SFX Pads (Drops on TRK $activeTrack at Playhead)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BuiltInSfxType.entries.filter { it != BuiltInSfxType.NONE }) { sfx ->
                Button(onClick = { vm.dropBuiltInSfxOnTimeline(sfx, activeTrack) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Text(sfx.key, fontSize = 11.sp)
                }
            }
        }

        // Selected Clip Inspector
        val selClip = ui.activeProject.audioClips.firstOrNull { it.id == ui.selectedAudioClipId }
        if (selClip != null) {
            Card(colors = CardDefaults.cardColors(containerColor = StudioCard)) {
                Column(Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Clip: ${selClip.label}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.deleteAudioClip(selClip.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StudioDanger)
                        }
                    }
                    Text("Vol: ${(selClip.volume * 100).toInt()}% | Pitch: ${"%.2f".format(selClip.pitch)}x | Pan: ${"%.2f".format(selClip.pan)}", fontSize = 11.sp)
                    Slider(value = selClip.volume, onValueChange = { v -> vm.updateAudioClip(selClip.id) { it.copy(volume = v) } }, valueRange = 0f..1.5f)
                    Slider(value = selClip.pitch, onValueChange = { p -> vm.updateAudioClip(selClip.id) { it.copy(pitch = p) } }, valueRange = 0.5f..2.0f)
                }
            }
        }
    }
}

@Composable
fun ObjectManagerDialog(ui: StudioUiState, vm: StudioViewModel) {
    AlertDialog(
        onDismissRequest = { vm.setShowObjectManager(false) },
        title = { Text("Scene Object Manager") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { vm.addDemoCar() }) { Text("+ Car") }
                    Button(onClick = { vm.addPhysicsBall() }) { Text("+ Ball") }
                    Button(onClick = { vm.addLiquidZone() }) { Text("+ Liquid") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ui.activeProject.objects, key = { it.id }) { obj ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(obj.name, modifier = Modifier.weight(1f), fontSize = 13.sp)
                            IconButton(onClick = { vm.reorderObject(obj.id, true) }) { Icon(Icons.Default.ArrowUpward, null) }
                            IconButton(onClick = { vm.reorderObject(obj.id, false) }) { Icon(Icons.Default.ArrowDownward, null) }
                            IconButton(onClick = { vm.cloneObject(obj.id) }) { Icon(Icons.Default.ContentCopy, null) }
                            IconButton(onClick = { vm.removeObject(obj.id) }) { Icon(Icons.Default.Delete, null, tint = StudioDanger) }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { vm.setShowObjectManager(false) }) { Text("Done") } }
    )
}

@Composable
fun ButterExportDialog(ui: StudioUiState, vm: StudioViewModel, onShareFile: (java.io.File) -> Unit) {
    val s = ui.exportSettings
    AlertDialog(
        onDismissRequest = { if (ui.exportProgress == null) vm.setShowExportModal(false) },
        title = { Text("Butter Export (Hardware H.264 MP4)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ui.exportProgress != null) {
                    val p = ui.exportProgress
                    Text("${p.statusText} (${p.percent}%) — ETA ${p.etaSeconds}s", fontSize = 12.sp)
                    LinearProgressIndicator(progress = { p.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.videoExporter.stopAndSave() }) { Text("Stop & Save") }
                        OutlinedButton(onClick = { vm.videoExporter.cancel() }) { Text("Cancel", color = StudioDanger) }
                    }
                } else {
                    Text("Aspect Ratio", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AspectRatioMode.entries.forEach { r ->
                            FilterChip(selected = s.ratio == r, onClick = { vm.updateExportSettings { it.copy(ratio = r) } }, label = { Text(r.label, fontSize = 11.sp) })
                        }
                    }
                    Text("Quality", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ExportQuality.entries) { q ->
                            FilterChip(selected = s.quality == q, onClick = { vm.updateExportSettings { it.copy(quality = q) } }, label = { Text(q.label, fontSize = 11.sp) })
                        }
                    }
                    Text("FPS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30, 40, 50, 60).forEach { fps ->
                            FilterChip(selected = s.fps == fps, onClick = { vm.updateExportSettings { it.copy(fps = fps) } }, label = { Text("${fps}fps") })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = s.includeAudio, onCheckedChange = { c -> vm.updateExportSettings { it.copy(includeAudio = c) } })
                        Text("Include Companion WAV Audio Mix", fontSize = 12.sp)
                    }
                    if (ui.lastExportedFile != null) {
                        OutlinedButton(onClick = { onShareFile(ui.lastExportedFile) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Share Last Export (${ui.lastExportedFile.name})")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (ui.exportProgress == null) {
                Button(onClick = { vm.startButterExport() }) { Text("Start MP4 Export") }
            }
        },
        dismissButton = {
            if (ui.exportProgress == null) {
                TextButton(onClick = { vm.setShowExportModal(false) }) { Text("Close") }
            }
        }
    )
}
