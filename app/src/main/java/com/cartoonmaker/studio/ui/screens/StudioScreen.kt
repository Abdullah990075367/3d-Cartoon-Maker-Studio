package com.cartoonmaker.studio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.cartoonmaker.studio.engine.StudioGLSurfaceView
import com.cartoonmaker.studio.model.AspectRatioMode
import com.cartoonmaker.studio.model.AssetCategory
import com.cartoonmaker.studio.ui.components.*
import com.cartoonmaker.studio.ui.theme.*
import com.cartoonmaker.studio.viewmodel.StudioDockTab
import com.cartoonmaker.studio.viewmodel.StudioUiState
import com.cartoonmaker.studio.viewmodel.StudioViewModel
import java.io.File

@Composable
fun StudioScreen(
    ui: StudioUiState,
    vm: StudioViewModel,
    onPick3dAsset: (AssetCategory) -> Unit,
    onPickAudioFile: () -> Unit,
    onShareFile: (File) -> Unit
) {
    val proj = ui.activeProject
    Column(modifier = Modifier.fillMaxSize().background(StudioBg)) {
        // 1. Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().background(StudioSurface).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = { vm.goHome() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Home, contentDescription = "Home", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(proj.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                Text(
                    text = (if (ui.isSaved) "● Saved" else "● Unsaved") + " • ${ui.fps} FPS" + (if (proj.liteMode) " • LITE" else ""),
                    fontSize = 10.sp,
                    color = if (ui.isSaved) StudioSuccess else StudioWarn
                )
            }
            IconButton(onClick = { vm.undo() }, enabled = ui.canUndo, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Undo, contentDescription = "Undo")
            }
            IconButton(onClick = { vm.redo() }, enabled = ui.canRedo, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Redo, contentDescription = "Redo")
            }
            FilterChip(
                selected = proj.aspectRatio == AspectRatioMode.VERTICAL_9_16,
                onClick = { vm.toggleAspectRatio() },
                label = { Text(if (proj.aspectRatio == AspectRatioMode.LANDSCAPE_16_9) "16:9" else "9:16", fontSize = 10.sp) }
            )
            FilterChip(
                selected = proj.liteMode,
                onClick = { vm.toggleLiteMode() },
                label = { Text("Lite", fontSize = 10.sp) }
            )
            Button(
                onClick = { vm.setShowExportModal(true) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Export", fontSize = 11.sp)
            }
        }

        // 2. OpenGL ES 3.0 3D Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.46f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val aspect = if (proj.aspectRatio == AspectRatioMode.LANDSCAPE_16_9) 16f / 9f else 9f / 16f
            AndroidView(
                factory = { ctx ->
                    StudioGLSurfaceView(
                        context = ctx,
                        studioRenderer = vm.renderer,
                        onOrbitDelta = { dx, dy -> vm.orbitCamera(dx, dy) },
                        onZoomDelta = { dz -> vm.zoomCamera(dz) }
                    )
                },
                modifier = Modifier.fillMaxHeight().aspectRatio(aspect, matchHeightConstraintsFirst = true)
            )

            // Floating Zoom +/- controls
            Column(
                modifier = Modifier.align(Alignment.CenterEnd).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallFloatingActionButton(onClick = { vm.zoomCamera(-1.2f) }, containerColor = StudioSurface) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = Color.White)
                }
                SmallFloatingActionButton(onClick = { vm.zoomCamera(1.2f) }, containerColor = StudioSurface) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = Color.White)
                }
            }

            if (ui.statusBanner != null) {
                Surface(
                    color = StudioSurface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                ) {
                    Text(ui.statusBanner, fontSize = 11.sp, color = StudioPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }

        // 3. Timeline Bar + Keyframe Dots (Blue = Object, Yellow = Camera)
        Column(modifier = Modifier.fillMaxWidth().background(StudioSurface).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = { vm.togglePlay() }, modifier = Modifier.size(34.dp)) {
                    Icon(if (ui.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play", tint = StudioPrimary)
                }
                IconButton(onClick = { vm.stopPlayback(resetToZero = true) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White)
                }
                FilterChip(selected = ui.loopEnabled, onClick = { vm.toggleLoop() }, label = { Text("Loop", fontSize = 10.sp) })
                Text("${"%.2f".format(ui.currentTimeSec)}s / ${proj.durationSec.toInt()}s", fontSize = 11.sp, color = Color.White, modifier = Modifier.weight(1f))
                Button(
                    onClick = { vm.addMasterKeyframe() },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccent),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("+ Keyframe", fontSize = 11.sp, color = Color.White)
                }
            }

            // Scrubber + Keyframe Marker Strip
            val winStart = proj.windowStartSec
            val winEnd = (winStart + 30f).coerceAtMost(proj.durationSec.coerceAtLeast(2f))
            Slider(
                value = ui.currentTimeSec.coerceIn(winStart, winEnd),
                onValueChange = { vm.setCurrentTime(it) },
                valueRange = winStart..winEnd,
                modifier = Modifier.height(26.dp)
            )
            Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
                val span = (winEnd - winStart).coerceAtLeast(0.1f)
                // Blue Object Keyframe Dots
                proj.objects.flatMap { it.keyframes }.forEach { kf ->
                    if (kf.timeSec in winStart..winEnd) {
                        val x = ((kf.timeSec - winStart) / span) * size.width
                        drawCircle(color = StudioPrimary, radius = 4.dp.toPx(), center = Offset(x, size.height * 0.5f))
                    }
                }
                // Yellow Camera Keyframe Dots
                proj.cameraKeyframes.forEach { ck ->
                    if (ck.timeSec in winStart..winEnd) {
                        val x = ((ck.timeSec - winStart) / span) * size.width
                        drawCircle(color = StudioWarn, radius = 4.dp.toPx(), center = Offset(x, size.height * 0.5f))
                    }
                }
            }
        }

        // 4. Bottom Dock Tabs + Active Panel
        ScrollableTabRow(selectedTabIndex = ui.activeDockTab.ordinal, containerColor = StudioCard, edgePadding = 4.dp) {
            StudioDockTab.entries.forEach { tab ->
                Tab(
                    selected = ui.activeDockTab == tab,
                    onClick = { vm.setDockTab(tab) },
                    text = { Text(tab.name, fontSize = 11.sp) }
                )
            }
        }

        Box(modifier = Modifier.fillMaxWidth().weight(0.54f)) {
            when (ui.activeDockTab) {
                StudioDockTab.OBJECTS -> ObjectInspectorPanel(ui, vm)
                StudioDockTab.CAMERA -> CameraControlPanel(ui, vm)
                StudioDockTab.KEYFRAMES -> KeyframesPanel(ui, vm)
                StudioDockTab.PHYSICS -> PhysicsPanel(ui, vm)
                StudioDockTab.AUDIO -> AudioStudioPanel(ui, vm, onPickAudioFile)
                StudioDockTab.LIBRARY -> {
                    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { onPick3dAsset(AssetCategory.VEHICLE) }) { Text("+ Vehicle .GLB") }
                            Button(onClick = { onPick3dAsset(AssetCategory.MODEL) }) { Text("+ Model .GLB") }
                            Button(onClick = { onPick3dAsset(AssetCategory.WORLD) }) { Text("+ World .GLB/.ZIP") }
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ui.libraryAssets, key = { it.id }) { asset ->
                                Card(colors = CardDefaults.cardColors(containerColor = StudioSurface)) {
                                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${asset.name} (${asset.category.label})", modifier = Modifier.weight(1f), fontSize = 12.sp)
                                        Button(onClick = { vm.addLibraryAssetToScene(asset) }) { Text("Add") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (ui.showObjectManager) ObjectManagerDialog(ui, vm)
    if (ui.showExportModal) ButterExportDialog(ui, vm, onShareFile)
}
