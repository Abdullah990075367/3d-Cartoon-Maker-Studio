package com.cartoonmaker.studio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartoonmaker.studio.model.*
import com.cartoonmaker.studio.ui.theme.*
import com.cartoonmaker.studio.viewmodel.ObjectSubTab
import com.cartoonmaker.studio.viewmodel.StudioUiState
import com.cartoonmaker.studio.viewmodel.StudioViewModel

@Composable
fun ObjectInspectorPanel(ui: StudioUiState, vm: StudioViewModel) {
    val obj = ui.activeProject.objects.firstOrNull { it.id == ui.selectedObjectId }
    var selectedEasing by remember { mutableStateOf(EasingType.SMOOTH) }
    var selectedFx by remember { mutableStateOf(FxType.SMOKE) }
    var selectedSfx by remember { mutableStateOf(BuiltInSfxType.WHOOSH) }
    var sfxVol by remember { mutableFloatStateOf(0.85f) }

    Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
        // Object selector bar + Manager button
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { vm.setShowObjectManager(true) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Text("Objects (${ui.activeProject.objects.size})", fontSize = 12.sp)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                items(ui.activeProject.objects, key = { it.id }) { item ->
                    FilterChip(
                        selected = item.id == ui.selectedObjectId,
                        onClick = { vm.selectObject(item.id) },
                        label = { Text(item.name, fontSize = 11.sp) }
                    )
                }
            }
        }

        if (obj == null) {
            Text("Select or add an object to edit.", color = Color.LightGray, modifier = Modifier.padding(12.dp))
            return
        }

        // 5 Sub-Tabs: Move, Size, Anim, Parts, Color & FX
        ScrollableTabRow(selectedTabIndex = ui.activeObjectSubTab.ordinal, containerColor = StudioSurface, edgePadding = 4.dp) {
            ObjectSubTab.entries.forEach { tab ->
                Tab(
                    selected = ui.activeObjectSubTab == tab,
                    onClick = { vm.setObjectSubTab(tab) },
                    text = { Text(tab.name.replace("_", " & "), fontSize = 11.sp) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (ui.activeObjectSubTab) {
                ObjectSubTab.MOVE -> {
                    Text(
                        "Pos (${"%.2f".format(obj.pos.x)}, ${"%.2f".format(obj.pos.y)}, ${"%.2f".format(obj.pos.z)})  Rot (${obj.rotDeg.x.toInt()}°, ${obj.rotDeg.y.toInt()}°, ${obj.rotDeg.z.toInt()}°)",
                        fontSize = 11.sp, color = StudioPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { vm.nudgeSelectedPosition(-1f, 0f, 0f) }) { Text("◀ X-") }
                        Button(onClick = { vm.nudgeSelectedPosition(1f, 0f, 0f) }) { Text("X+ ▶") }
                        Button(onClick = { vm.nudgeSelectedPosition(0f, 0f, 1f) }) { Text("▲ Z+") }
                        Button(onClick = { vm.nudgeSelectedPosition(0f, 0f, -1f) }) { Text("Z- ▼") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { vm.nudgeSelectedPosition(0f, 1f, 0f) }) { Text("Up Y+") }
                        Button(onClick = { vm.nudgeSelectedPosition(0f, -1f, 0f) }) { Text("Dn Y-") }
                        OutlinedButton(onClick = { vm.updateSelectedObject { it.copy(pos = it.pos.copy(y = 0f)) } }) { Text("Y=0") }
                        OutlinedButton(onClick = { vm.updateSelectedObject { it.copy(pos = it.pos.copy(y = 14f)) } }) { Text("Sky Y=14") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.nudgeSelectedRotation(0f, -15f, 0f) }) { Text("Turn L") }
                        OutlinedButton(onClick = { vm.nudgeSelectedRotation(0f, 15f, 0f) }) { Text("Turn R") }
                        OutlinedButton(onClick = { vm.nudgeSelectedRotation(15f, 0f, 0f) }) { Text("Tilt X") }
                        OutlinedButton(onClick = { vm.updateSelectedObject { it.copy(rotDeg = Vec3()) } }) { Text("Angles 0°") }
                    }
                    Text("Move Gap: ${"%.2f".format(ui.moveGap)}", fontSize = 11.sp)
                    Slider(value = ui.moveGap, onValueChange = { vm.setMoveGap(it) }, valueRange = 0.02f..6.0f)

                    Text("Wheel Speed: ${"%.1f".format(obj.wheelSpeed)}", fontSize = 11.sp)
                    Slider(
                        value = obj.wheelSpeed,
                        onValueChange = { v -> vm.updateSelectedObject { it.copy(wheelSpeed = v) } },
                        valueRange = -15f..25f
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = obj.autoSyncWheels, onCheckedChange = { c -> vm.updateSelectedObject { it.copy(autoSyncWheels = c) } })
                            Text("Auto-Sync Wheels", fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = obj.snapLockRoad, onCheckedChange = { c -> vm.updateSelectedObject { it.copy(snapLockRoad = c) } })
                            Text("Snap Lock Road", fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EasingType.entries.forEach { e ->
                            FilterChip(selected = selectedEasing == e, onClick = { selectedEasing = e }, label = { Text(e.name, fontSize = 11.sp) })
                        }
                    }
                    Button(onClick = { vm.addSelectedObjectKeyframe("move", easing = selectedEasing) }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Add Move Keyframe")
                    }
                }

                ObjectSubTab.SIZE -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = obj.scaleLocked, onCheckedChange = { c -> vm.updateSelectedObject { it.copy(scaleLocked = c) } })
                        Text("Lock X/Y/Z Scale", fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { vm.updateSelectedObject { it.copy(scale = Vec3(it.scale.x * 1.15f, it.scale.y * 1.15f, it.scale.z * 1.15f)) } }) { Text("Bigger") }
                        Button(onClick = { vm.updateSelectedObject { it.copy(scale = Vec3(it.scale.x * 0.85f, it.scale.y * 0.85f, it.scale.z * 0.85f)) } }) { Text("Smaller") }
                        OutlinedButton(onClick = { vm.updateSelectedObject { it.copy(scale = Vec3(1f, 1f, 1f)) } }) { Text("1x") }
                        OutlinedButton(onClick = { vm.updateSelectedObject { it.copy(scale = Vec3(0.01f, 0.01f, 0.01f)) } }) { Text("Pop 0") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.updateSelectedObject { it.copy(scale = Vec3(1.25f, 0.72f, 1.25f)) } }) { Text("Squash") }
                        OutlinedButton(onClick = { vm.updateSelectedObject { it.copy(scale = Vec3(0.78f, 1.35f, 0.78f)) } }) { Text("Stretch") }
                    }
                    Button(onClick = { vm.addSelectedObjectKeyframe("move") }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Add Scale Keyframe")
                    }
                }

                ObjectSubTab.ANIM -> {
                    Text("Procedural Cartoon Animations", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ProceduralAnimType.entries) { anim ->
                            FilterChip(
                                selected = obj.activeAnim == anim,
                                onClick = { vm.updateSelectedObject { it.copy(activeAnim = anim) } },
                                label = { Text(anim.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (obj.availableGlbClips.isNotEmpty()) {
                        Text("Built-in GLB Clips", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(obj.availableGlbClips) { clip ->
                                FilterChip(
                                    selected = obj.glbClipName == clip,
                                    onClick = { vm.updateSelectedObject { it.copy(glbClipName = clip) } },
                                    label = { Text(clip, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    Button(onClick = { vm.addSelectedObjectKeyframe("anim") }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Add Anim Keyframe")
                    }
                }

                ObjectSubTab.PARTS -> {
                    if (obj.parts.isEmpty()) {
                        Text("No smart sub-parts detected on this object.", fontSize = 12.sp, color = Color.LightGray)
                    } else {
                        obj.parts.forEachIndexed { idx, part ->
                            Card(colors = CardDefaults.cardColors(containerColor = StudioCard)) {
                                Column(Modifier.padding(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(part.partName, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                        Checkbox(
                                            checked = part.autoSpin,
                                            onCheckedChange = { spin ->
                                                vm.updateSelectedObject { o ->
                                                    val nextParts = o.parts.toMutableList()
                                                    nextParts[idx] = part.copy(autoSpin = spin)
                                                    o.copy(parts = nextParts)
                                                }
                                            }
                                        )
                                        Text("Auto-Spin", fontSize = 11.sp)
                                    }
                                    Slider(
                                        value = part.rotY,
                                        onValueChange = { deg ->
                                            vm.updateSelectedObject { o ->
                                                val nextParts = o.parts.toMutableList()
                                                nextParts[idx] = part.copy(rotY = deg)
                                                o.copy(parts = nextParts)
                                            }
                                        },
                                        valueRange = -180f..180f
                                    )
                                }
                            }
                        }
                    }
                }

                ObjectSubTab.COLOR_FX -> {
                    // Toggles: Visible, Eyes, Blink, Lights, Doors
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = obj.visible, onClick = { vm.updateSelectedObject { it.copy(visible = !it.visible) } }, label = { Text("Visible", fontSize = 10.sp) })
                        FilterChip(selected = obj.eyesOpen, onClick = { vm.updateSelectedObject { it.copy(eyesOpen = !it.eyesOpen) } }, label = { Text("Eyes", fontSize = 10.sp) })
                        FilterChip(selected = obj.blinkEnabled, onClick = { vm.updateSelectedObject { it.copy(blinkEnabled = !it.blinkEnabled) } }, label = { Text("Blink", fontSize = 10.sp) })
                        FilterChip(selected = obj.lightsOn, onClick = { vm.updateSelectedObject { it.copy(lightsOn = !it.lightsOn) } }, label = { Text("Lights", fontSize = 10.sp) })
                        FilterChip(selected = obj.doorsOpen, onClick = { vm.updateSelectedObject { it.copy(doorsOpen = !it.doorsOpen) } }, label = { Text("Doors", fontSize = 10.sp) })
                    }

                    // 7 Swatches + Blend/Hold toggle
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioPresets.COLOR_SWATCHES.forEach { hex ->
                            val cInt = hex.removePrefix("#").toLong(16).toInt() or 0xFF000000.toInt()
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(cInt))
                                    .border(if (obj.colorHex.equals(hex, true)) 2.5.dp else 1.dp, Color.White, CircleShape)
                                    .clickable { vm.updateSelectedObject { it.copy(colorHex = hex) } }
                            )
                        }
                        FilterChip(
                            selected = obj.colorBlend,
                            onClick = { vm.updateSelectedObject { it.copy(colorBlend = !it.colorBlend) } },
                            label = { Text(if (obj.colorBlend) "Blend" else "Hold", fontSize = 10.sp) }
                        )
                    }
                    Button(onClick = { vm.addSelectedObjectKeyframe("color") }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Add Color Keyframe")
                    }

                    // 3D Particle FX
                    Text("3D Particle FX", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(FxType.entries) { fx ->
                            FilterChip(selected = selectedFx == fx, onClick = { selectedFx = fx }, label = { Text(fx.label, fontSize = 11.sp) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.testParticleFx(selectedFx, obj.colorHex) }) { Text("Test FX") }
                        Button(onClick = { vm.addSelectedObjectKeyframe("fx", fxType = selectedFx) }) { Text("+ Add FX KF") }
                    }

                    // 18 Built-in Procedural SFX
                    Text("Built-in Procedural SFX (18 Presets)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(BuiltInSfxType.entries.filter { it != BuiltInSfxType.NONE }) { sfx ->
                            FilterChip(selected = selectedSfx == sfx, onClick = { selectedSfx = sfx }, label = { Text(sfx.key, fontSize = 11.sp) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.audioMixer.playBuiltInSfxAsync(selectedSfx, sfxVol) }) { Text("Test SFX") }
                        Button(onClick = { vm.addSelectedObjectKeyframe("fx", sfxType = selectedSfx, sfxVol = sfxVol) }) { Text("+ Add SFX KF") }
                    }
                }
            }
        }
    }
}
