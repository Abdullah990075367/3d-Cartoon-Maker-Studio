package com.cartoonmaker.studio.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.cartoonmaker.studio.model.AssetCategory
import com.cartoonmaker.studio.model.LibraryAsset
import com.cartoonmaker.studio.model.SoundBankItem
import com.cartoonmaker.studio.model.SoundCategory
import com.cartoonmaker.studio.model.StudioProject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Permanent storage manager strictly rooted inside Android/data/<package>/files/.
 * Never uses cacheDir or externalCacheDir so Android OS cache cleaners will not wipe user projects,
 * 3D assets, sound bank files, or exports.
 */
class PermanentStorageManager(private val context: Context) {

    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Root permanent directory:
     * /storage/emulated/0/Android/data/com.cartoonmaker.studio/files/
     * Falls back to internal persistent filesDir only if external storage is unavailable.
     */
    val dataRootDir: File by lazy {
        val externalDataFiles = context.getExternalFilesDir(null)
        val root = externalDataFiles ?: context.filesDir
        if (!root.exists()) root.mkdirs()
        root
    }

    val projectsDir: File by lazy { ensureDir(File(dataRootDir, "projects")) }
    val thumbnailsDir: File by lazy { ensureDir(File(dataRootDir, "projects/thumbnails")) }
    val libraryDir: File by lazy { ensureDir(File(dataRootDir, "library")) }
    val soundBankDir: File by lazy { ensureDir(File(dataRootDir, "soundbank")) }
    val exportsDir: File by lazy { ensureDir(File(dataRootDir, "exports")) }

    private val libraryIndexFile: File by lazy { File(libraryDir, "library_index.json") }
    private val soundBankIndexFile: File by lazy { File(soundBankDir, "soundbank_index.json") }

    private fun ensureDir(dir: File): File {
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getPermanentStoragePathLabel(): String = dataRootDir.absolutePath

    // --- Atomic File Write (prevents corruption on crash) ---
    private fun atomicWriteText(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    // --- PROJECTS CRUD ---
    fun listProjects(): List<StudioProject> {
        return projectsDir.listFiles { f -> f.isFile && f.extension == "json" }
            ?.mapNotNull { file ->
                runCatching { json.decodeFromString<StudioProject>(file.readText(Charsets.UTF_8)) }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAtEpochMs }
            ?: emptyList()
    }

    fun saveProject(project: StudioProject): StudioProject {
        val updated = project.copy(updatedAtEpochMs = System.currentTimeMillis())
        val outFile = File(projectsDir, "${updated.id}.json")
        atomicWriteText(outFile, json.encodeToString(updated))
        return updated
    }

    fun loadProject(projectId: String): StudioProject? {
        val f = File(projectsDir, "$projectId.json")
        if (!f.exists()) return null
        return runCatching { json.decodeFromString<StudioProject>(f.readText(Charsets.UTF_8)) }.getOrNull()
    }

    fun deleteProject(projectId: String) {
        File(projectsDir, "$projectId.json").delete()
        File(thumbnailsDir, "$projectId.png").delete()
    }

    fun duplicateProject(projectId: String): StudioProject? {
        val orig = loadProject(projectId) ?: return null
        val copy = orig.copy(
            id = UUID.randomUUID().toString(),
            name = "${orig.name} (Copy)",
            createdAtEpochMs = System.currentTimeMillis(),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        return saveProject(copy)
    }

    fun renameProject(projectId: String, newName: String): StudioProject? {
        val orig = loadProject(projectId) ?: return null
        return saveProject(orig.copy(name = newName.trim().ifEmpty { orig.name }))
    }

    fun exportProjectJsonFile(project: StudioProject): File {
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
        val out = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.json")
        atomicWriteText(out, json.encodeToString(project))
        return out
    }

    fun importProjectFromUri(uri: Uri): StudioProject? {
        return runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return null
            val parsed = json.decodeFromString<StudioProject>(raw)
            val imported = parsed.copy(
                id = UUID.randomUUID().toString(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
            saveProject(imported)
        }.getOrNull()
    }

    // --- OFFLINE 3D ASSET LIBRARY (GLB / GLTF / ZIP) ---
    fun listLibraryAssets(): List<LibraryAsset> {
        if (!libraryIndexFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<LibraryAsset>>(libraryIndexFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private fun saveLibraryIndex(items: List<LibraryAsset>) {
        atomicWriteText(libraryIndexFile, json.encodeToString(items))
    }

    fun importAssetToLibrary(uri: Uri, category: AssetCategory): Result<LibraryAsset> {
        return runCatching {
            val displayName = resolveDisplayName(uri) ?: "asset_${System.currentTimeMillis()}.glb"
            val ext = displayName.substringAfterLast('.', "glb").lowercase()
            val subDir = ensureDir(File(libraryDir, category.name.lowercase()))

            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read selected file")
            val hash = sha256Hex(bytes)

            val existing = listLibraryAssets()
            val dup = existing.firstOrNull { it.sha256 == hash && it.category == category }
            if (dup != null) return@runCatching dup

            val id = UUID.randomUUID().toString()
            val savedFile: File = if (ext == "zip") {
                val unpackDir = ensureDir(File(subDir, id))
                var primaryModel: File? = null
                ZipInputStream(bytes.inputStream()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val cleanName = entry.name.replace("..", "_")
                            val outFile = File(unpackDir, cleanName)
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { zis.copyTo(it) }
                            val lower = outFile.name.lowercase()
                            if (primaryModel == null && (lower.endsWith(".glb") || lower.endsWith(".gltf"))) {
                                primaryModel = outFile
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                primaryModel ?: error("ZIP archive did not contain a .glb or .gltf 3D model")
            } else {
                val outFile = File(subDir, "${id}.$ext")
                outFile.writeBytes(bytes)
                outFile
            }

            val relPath = savedFile.relativeTo(dataRootDir).path
            val asset = LibraryAsset(
                id = id,
                name = displayName.substringBeforeLast('.'),
                category = category,
                relativePath = relPath,
                fileSizeBytes = savedFile.length(),
                sha256 = hash
            )
            saveLibraryIndex(listOf(asset) + existing)
            asset
        }
    }

    fun deleteLibraryAsset(assetId: String) {
        val current = listLibraryAssets()
        val target = current.firstOrNull { it.id == assetId }
        if (target != null) {
            File(dataRootDir, target.relativePath).delete()
            saveLibraryIndex(current.filterNot { it.id == assetId })
        }
    }

    fun resolvePermanentFile(relativePath: String): File = File(dataRootDir, relativePath)

    // --- PERMANENT SOUND BANK ---
    fun listSoundBank(): List<SoundBankItem> {
        if (!soundBankIndexFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SoundBankItem>>(soundBankIndexFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private fun saveSoundBankIndex(items: List<SoundBankItem>) {
        atomicWriteText(soundBankIndexFile, json.encodeToString(items))
    }

    fun importAudioToSoundBank(uri: Uri, category: SoundCategory): Result<List<SoundBankItem>> {
        return runCatching {
            val displayName = resolveDisplayName(uri) ?: "sound_${System.currentTimeMillis()}.wav"
            val ext = displayName.substringAfterLast('.', "wav").lowercase()
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read audio file")

            val added = mutableListOf<SoundBankItem>()
            val existing = listSoundBank().toMutableList()

            if (ext == "zip") {
                ZipInputStream(bytes.inputStream()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val lower = entry.name.lowercase()
                        if (!entry.isDirectory && (lower.endsWith(".wav") || lower.endsWith(".mp3") || lower.endsWith(".ogg") || lower.endsWith(".m4a"))) {
                            val entryBytes = zis.readBytes()
                            val hash = sha256Hex(entryBytes)
                            if (existing.none { it.sha256 == hash }) {
                                val id = UUID.randomUUID().toString()
                                val entryExt = lower.substringAfterLast('.')
                                val outFile = File(soundBankDir, "$id.$entryExt")
                                outFile.writeBytes(entryBytes)
                                val item = SoundBankItem(
                                    id = id,
                                    name = File(entry.name).nameWithoutExtension,
                                    category = category,
                                    relativePath = outFile.relativeTo(dataRootDir).path,
                                    durationSec = estimateAudioDurationSec(entryBytes, entryExt),
                                    sha256 = hash,
                                    waveformPeaks = extractSimplePeaks(entryBytes)
                                )
                                added.add(item)
                                existing.add(0, item)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } else {
                val hash = sha256Hex(bytes)
                val dup = existing.firstOrNull { it.sha256 == hash }
                if (dup != null) return@runCatching listOf(dup)
                val id = UUID.randomUUID().toString()
                val outFile = File(soundBankDir, "$id.$ext")
                outFile.writeBytes(bytes)
                val item = SoundBankItem(
                    id = id,
                    name = displayName.substringBeforeLast('.'),
                    category = category,
                    relativePath = outFile.relativeTo(dataRootDir).path,
                    durationSec = estimateAudioDurationSec(bytes, ext),
                    sha256 = hash,
                    waveformPeaks = extractSimplePeaks(bytes)
                )
                added.add(item)
                existing.add(0, item)
            }

            saveSoundBankIndex(existing)
            added
        }
    }

    fun deleteSoundBankItem(soundId: String) {
        val current = listSoundBank()
        val target = current.firstOrNull { it.id == soundId }
        if (target != null) {
            File(dataRootDir, target.relativePath).delete()
            saveSoundBankIndex(current.filterNot { it.id == soundId })
        }
    }

    fun exportSoundBankCatalogText(): String {
        val items = listSoundBank()
        val sb = StringBuilder("=== 3d Cartoon Maker Studio Sound Catalog ===\n")
        items.forEach { sb.append("- [${it.category.key}] ${it.name} (${String.format("%.2f", it.durationSec)}s)\n") }
        return sb.toString()
    }

    fun backupSoundBankIndex(): File {
        val out = File(exportsDir, "soundbank_backup_${System.currentTimeMillis()}.json")
        atomicWriteText(out, json.encodeToString(listSoundBank()))
        return out
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) return cursor.getString(nameIdx)
        }
        return uri.lastPathSegment
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun estimateAudioDurationSec(bytes: ByteArray, ext: String): Float {
        if (ext == "wav" && bytes.size > 44) {
            val byteRate = (bytes[28].toInt() and 0xFF) or
                ((bytes[29].toInt() and 0xFF) shl 8) or
                ((bytes[30].toInt() and 0xFF) shl 16) or
                ((bytes[31].toInt() and 0xFF) shl 24)
            if (byteRate > 0) return ((bytes.size - 44).toFloat() / byteRate).coerceIn(0.2f, 600f)
        }
        return (bytes.size / 16000f).coerceIn(0.4f, 180f)
    }

    private fun extractSimplePeaks(bytes: ByteArray, buckets: Int = 32): List<Float> {
        if (bytes.size < 64) return List(buckets) { 0.3f }
        val step = (bytes.size - 44).coerceAtLeast(1) / buckets
        return (0 until buckets).map { b ->
            val start = 44 + b * step
            val end = (start + step).coerceAtMost(bytes.size)
            var peak = 0f
            var i = start
            while (i < end) {
                val v = kotlin.math.abs(bytes[i].toInt()) / 128f
                if (v > peak) peak = v
                i += 4
            }
            peak.coerceIn(0.1f, 1f)
        }
    }
}
