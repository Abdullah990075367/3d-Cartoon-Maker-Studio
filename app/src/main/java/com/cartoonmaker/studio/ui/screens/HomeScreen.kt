package com.cartoonmaker.studio.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cartoonmaker.studio.R
import com.cartoonmaker.studio.model.AssetCategory
import com.cartoonmaker.studio.ui.theme.*
import com.cartoonmaker.studio.viewmodel.StudioUiState
import com.cartoonmaker.studio.viewmodel.StudioViewModel

@Composable
fun HomeScreen(
    ui: StudioUiState,
    vm: StudioViewModel,
    onPickProjectJson: () -> Unit,
    onPick3dAsset: (AssetCategory) -> Unit
) {
    var homeTab by remember { mutableStateOf(0) } // 0 = Projects, 1 = Offline Library
    var newProjectName by remember { mutableStateOf("") }
    var showNewDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLibCat by remember { mutableStateOf<AssetCategory?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .padding(14.dp)
    ) {
        // Header with uploaded icon-512 logo & permanent Android/data indicator
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                painter = painterResource(id = R.drawable.studio_logo),
                contentDescription = "App Logo",
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("3d Cartoon Maker Studio", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Pure Native Kotlin • OpenGL ES 3.0", fontSize = 12.sp, color = StudioPrimary)
            }
            Button(onClick = { showNewDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("New")
            }
        }

        Spacer(Modifier.height(8.dp))
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Permanent Data Storage: ${vm.storage.getPermanentStoragePathLabel()}",
                fontSize = 11.sp,
                color = StudioSuccess,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Spacer(Modifier.height(10.dp))
        TabRow(selectedTabIndex = homeTab, containerColor = StudioSurface) {
            Tab(selected = homeTab == 0, onClick = { homeTab = 0 }, text = { Text("Projects (${ui.projects.size})") })
            Tab(selected = homeTab == 1, onClick = { homeTab = 1 }, text = { Text("Offline Library (${ui.libraryAssets.size})") })
        }

        Spacer(Modifier.height(10.dp))

        if (homeTab == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickProjectJson) {
                    Icon(Icons.Default.FileUpload, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Import Project JSON")
                }
            }
            Spacer(Modifier.height(8.dp))
            if (ui.projects.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No projects yet in Android/data/", color = Color.LightGray)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { vm.createNewProject("My First 3D Episode") }) {
                            Text("Create Demo Road Episode")
                        }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ui.projects, key = { it.id }) { proj ->
                        Card(colors = CardDefaults.cardColors(containerColor = StudioSurface)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(proj.name, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(
                                        "${proj.objects.size} objects • ${proj.durationSec.toInt()}s • ${proj.aspectRatio.label}",
                                        fontSize = 12.sp, color = Color.LightGray
                                    )
                                }
                                Button(onClick = { vm.openProject(proj) }) { Text("Open") }
                                IconButton(onClick = { vm.duplicateProject(proj.id) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", tint = StudioPrimary)
                                }
                                IconButton(onClick = { vm.deleteProject(proj.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StudioDanger)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Offline 3D Library (.GLB / .GLTF / .ZIP)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search Offline Library") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = selectedLibCat == null, onClick = { selectedLibCat = null }, label = { Text("All") })
                AssetCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedLibCat == cat,
                        onClick = { selectedLibCat = cat },
                        label = { Text(cat.label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onPick3dAsset(AssetCategory.VEHICLE) }) { Text("+ Vehicle .GLB") }
                Button(onClick = { onPick3dAsset(AssetCategory.MODEL) }) { Text("+ Model .GLB") }
                Button(onClick = { onPick3dAsset(AssetCategory.WORLD) }) { Text("+ World .GLB/.ZIP") }
            }
            Spacer(Modifier.height(8.dp))
            val filtered = ui.libraryAssets.filter { asset ->
                (selectedLibCat == null || asset.category == selectedLibCat) &&
                    asset.name.contains(searchQuery, ignoreCase = true)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered, key = { it.id }) { asset ->
                    Card(colors = CardDefaults.cardColors(containerColor = StudioSurface)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(asset.name, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text("${asset.category.label} • ${asset.fileSizeBytes / 1024} KB", fontSize = 11.sp, color = Color.LightGray)
                            }
                            IconButton(onClick = {
                                vm.storage.deleteLibraryAsset(asset.id)
                                vm.refreshAllStorage()
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StudioDanger)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("New 3D Cartoon Project") },
            text = {
                OutlinedTextField(
                    value = newProjectName,
                    onValueChange = { newProjectName = it },
                    label = { Text("Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.createNewProject(newProjectName.ifBlank { "Cartoon Episode ${ui.projects.size + 1}" })
                    newProjectName = ""
                    showNewDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Cancel") }
            }
        )
    }
}
