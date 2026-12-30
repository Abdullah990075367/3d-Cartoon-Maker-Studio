package com.cartoonmaker.studio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cartoonmaker.studio.model.AssetCategory
import com.cartoonmaker.studio.model.SoundCategory
import com.cartoonmaker.studio.ui.screens.HomeScreen
import com.cartoonmaker.studio.ui.screens.StudioScreen
import com.cartoonmaker.studio.ui.theme.CartoonStudioTheme
import com.cartoonmaker.studio.viewmodel.StudioScreenMode
import com.cartoonmaker.studio.viewmodel.StudioViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CartoonStudioTheme {
                val vm: StudioViewModel = viewModel()
                val ui by vm.ui.collectAsState()
                var pendingAssetCategory by remember { mutableStateOf(AssetCategory.VEHICLE) }

                val pick3dLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) vm.import3dAsset(uri, pendingAssetCategory)
                }

                val pickAudioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) vm.importSoundBankFile(uri, SoundCategory.IMPACT)
                }

                val pickProjectJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) vm.importProjectJson(uri)
                }

                val shareFile: (File) -> Unit = { file ->
                    val uri = FileProvider.getUriForFile(this, "${applicationContext.packageName}.fileprovider", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = if (file.extension == "mp4") "video/mp4" else "audio/wav"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(intent, "Share Exported File"))
                }

                when (ui.screenMode) {
                    StudioScreenMode.HOME -> HomeScreen(
                        ui = ui,
                        vm = vm,
                        onPickProjectJson = { pickProjectJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        onPick3dAsset = { cat ->
                            pendingAssetCategory = cat
                            pick3dLauncher.launch(arrayOf("*/*"))
                        }
                    )
                    StudioScreenMode.STUDIO -> StudioScreen(
                        ui = ui,
                        vm = vm,
                        onPick3dAsset = { cat ->
                            pendingAssetCategory = cat
                            pick3dLauncher.launch(arrayOf("*/*"))
                        },
                        onPickAudioFile = { pickAudioLauncher.launch(arrayOf("audio/*", "application/zip", "*/*")) },
                        onShareFile = shareFile
                    )
                }
            }
        }
    }
}
