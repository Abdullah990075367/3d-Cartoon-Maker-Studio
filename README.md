# 3d Cartoon Maker Studio (Pure Native Android)

Pure native Kotlin + Jetpack Compose + OpenGL ES 3.0 Android application — **0% JavaScript, 0% HTML, 0% CSS, 0% WebView**.

## Permanent Android Data Folder Storage
All user data is stored permanently inside Android's persistent app data directory (never in cache):
`/storage/emulated/0/Android/data/com.cartoonmaker.studio/files/`
- `projects/` — Project JSON files with 2.5s auto-save & atomic writes
- `library/vehicle/`, `library/model/`, `library/world/` — Offline `.GLB` / `.GLTF` / `.ZIP` 3D assets
- `soundbank/` — Permanent Sound Bank audio assets
- `exports/` — Exported `.mp4` videos and `.wav` mixes

## How to Build the APK in Android Studio
1. Extract this `.zip` archive.
2. Open the extracted `3dCartoonMakerStudio` folder in **Android Studio (Ladybug or newer)** with JDK 17.
3. Wait for Gradle Sync to finish.
4. Click **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Your installable `.apk` will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
