# Cletus Music Player

An offline native Android music player built with Kotlin, Jetpack Compose, Material 3, Android Media3 ExoPlayer, Room Database, and DataStore.

## Build the APK Without a Computer (Phone Only)

This project includes a ready-to-run **GitHub Actions** workflow at `.github/workflows/build-apk.yml` that compiles an installable debug APK in the cloud.

### 1. Push the project to GitHub
- In Google AI Studio, tap the **GitHub** button to connect your GitHub account and push this project to a new repository.

### 2. Run the APK build in Chrome
1. Open your repository on `github.com` in Chrome on your Android phone.
2. Tap **Actions** (if hidden, tap the menu/three-dots icon or switch to **Desktop site**).
3. Select **Build Cletus Music Player APK**.
4. A build starts automatically on push — or tap **Run workflow** → **Run workflow** to trigger it manually.
5. Wait a few minutes until the run shows a green checkmark.

### 3. Download and install on your phone
1. Tap the completed workflow run.
2. Scroll down to **Artifacts** and tap **Cletus-Music-Player-APK** to download the ZIP file.
3. Open your phone's **Files** app, go to **Downloads**, and extract the ZIP file.
4. Tap **`Cletus-Music-Player-debug.apk`**.
5. If prompted, allow Chrome or Files to **Install unknown apps**, then tap **Install**.
