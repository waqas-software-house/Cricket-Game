<div align="center">

<img src="docs/assets/apex-cricket-banner.jpg" alt="Apex Cricket 3D Banner" width="100%" />

# 🏏 APEX CRICKET

**Ultra-Realistic Real-Time 3D Mobile Cricket Simulation for Android**

[![Platform](https://img.shields.io/badge/Android-API%2024--37-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![OpenGL ES](https://img.shields.io/badge/OpenGL%20ES-2.0%20Real--Time%203D-5586A4?style=for-the-badge&logo=opengl&logoColor=white)](https://www.khronos.org/opengles/)
[![Firebase](https://img.shields.io/badge/Firebase-Firestore%20%26%20Auth-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](https://firebase.google.com)

*Hardware-accelerated 3D stadiums • Articulated skeletal cricketers • Unified ball swing, spin & bounce physics • Broadcast & Spidercam angles • DRS Hawk-Eye reviews • Offline AI & Firebase Multiplayer*

</div>

---

## ✨ Highlights

- **Genuine Real-Time OpenGL ES 3D Engine (`CricketGLRenderer`)**  
  GPU-rendered multi-tiered stadiums with procedural turf mowing stripes, stitched pitch creases aligned to world meters, 360° LED perimeter signage, floodlight cones, volumetric sky/weather particles, and soft ground shadows.
- **Articulated Skeletal Cricketers (`SkeletalCricketRig`)**  
  Anatomically proportioned 3D players with helmets, face grilles, batting gloves, leg pads, willow bats, and procedural biomechanics for batting stances (left & right-handed), cover drives, pulls, sweeps, lofts, bowler run-ups, gather leaps, windmill release & follow-throughs, fielding intercepts, and umpire signals.
- **Deterministic Cricket Physics (`CricketPhysicsEngine`)**  
  Continuous pre-impact and post-impact simulation modeling air swing, seam deviation, off/leg spin turn, pitch bounce restitution, bat-ball sweet-spot vs edge collisions, overstep no-ball checks, wides, byes/leg-byes, catching, running between wickets, and Hawk-Eye stump projections.
- **Broadcast-Style Camera Suite**  
  Switch seamlessly between **Broadcast**, **Striker Cam**, **Spidercam**, and **Bowler End**, plus **slow-motion instant replays** (`0.25x`–`1.0x`) and **DRS Hawk-Eye** ball tracking.
- **Full Game Modes & Progression**  
  - **Quick Blitz (5 Overs)**, **T20 International (20 Overs)**, **ODI (50 Overs)**, **Test Match (Multi-Innings + Declarations)**, and **World Cup Tournaments**
  - **Custom Team Builder** with jersey colors, player roles, and custom rosters
  - **Online 1v1 Multiplayer** backed by **Firebase Firestore** and **Google Sign-In (Credential Manager)**
  - **Local + Cloud Sync** via **Room**, **DataStore**, and **Firestore**
  - **Performance Controls** with **30 / 60 FPS** targets, **Low / Medium / High / Ultra** graphics presets, and live on-screen FPS telemetry.

---

## 🏟️ Stadiums, Cameras & Weather

| International Venues | Match Formats | Broadcast Cameras | Dynamic Weather |
| :--- | :--- | :--- | :--- |
| Melbourne Grand Oval | Quick Blitz (5 Overs) | Broadcast | Clear Sunshine |
| Wankhede Marine Arena | T20 International (20 Overs) | Striker Cam | Overcast Swing |
| London Heritage Pavilion | ODI (50 Overs) | Spidercam | Floodlit Night |
| Desert Ring Stadium | Test Match (4 Innings) | Bowler End | Passing Drizzle |
| Gaddafi Floodlight Bowl | World Cup Tournament | Slow-Mo Replay | — |
| Table Mountain Oval | Online Multiplayer | DRS Hawk-Eye | — |

---

## 🏗️ Architecture

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge Compose host & Credential Manager auth
├── engine/
│   ├── CricketPhysicsEngine.kt      # Pre/post-impact aerodynamics, bounce, spin & Hawk-Eye
│   ├── CricketMatchEngine.kt        # Match rules, overs, strike rotation, DRS & highlights
│   ├── CricketCommentaryEngine.kt   # Context-aware live broadcast commentary
│   └── CricketAudioEngine.kt        # Bat impact, stumps rattle, crowd roar & ambience
├── ui/
│   ├── render3d/
│   │   ├── Cricket3DViewport.kt     # GLSurfaceView Compose bridge + live FPS reporting
│   │   ├── CricketGLRenderer.kt     # Real-time 3D scene graph, lighting & dynamic cameras
│   │   ├── SkeletalCricketRig.kt    # Hierarchical joint rig & shot/bowling keyframes
│   │   ├── GlShaderAndMesh.kt       # Cached-uniform GLSL shaders & multi-stepped geometry
│   │   └── GlProceduralTextures.kt  # Pitch creases, mowed turf, leather seam & LED banners
│   ├── screens/                     # Dashboard, Match Setup, Gameplay HUD, DRS, Tournament, Team Builder, Multiplayer
│   └── theme/                       # Material 3 stadium dark palette & typography
├── data/
│   ├── model/                       # Teams, venues, stats & Firestore models
│   ├── local/                       # Room database & DataStore preferences
│   └── remote/                      # Firebase Auth, Firestore sync & multiplayer rooms
└── viewmodel/
    └── ApexCricketViewModel.kt      # StateFlow match loop, timing meter & persistence orchestration
```

---

## 🚀 Building the APK & GitHub Releases

### Prerequisites
- **Android Studio** (or CLI with **JDK 17+** & Android SDK **API 37**)
- Optional for Cloud Sync / Multiplayer: Firebase project configured in `app/firebase_applet_config.xml` / `google-services.json`

### 1. Build Ready-to-Install APK (Debug Signed)
Builds an immediately installable APK for Android devices (`minSdk 24`):

```bash
./gradlew :app:assembleDebug
```
Output APK path:
- `app/build/outputs/apk/debug/app-debug.apk`

### 2. Build Signed Release APK & App Bundle (AAB)
Provide your release keystore credentials via environment variables (without hardcoding secrets):

```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password

./gradlew :app:assembleRelease :app:bundleRelease
```
Outputs:
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/bundle/release/app-release.aab`

### 3. Automated GitHub Releases (`.github/workflows/release-apk.yml`)
Pushing a version tag (for example `git tag v1.0.0 && git push origin v1.0.0`) or triggering the **Release APK** workflow in GitHub Actions automatically:
1. Runs core JVM unit tests (`CricketEngineUnitTest` & `ExampleUnitTest`)
2. Builds `app-debug.apk`
3. If `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` GitHub Secrets are set, also builds signed `app-release.apk` and `app-release.aab`
4. Publishes the artifacts directly to a **GitHub Release**

---

## 🧪 Verification & Testing

Run the cricket physics, match rules, and skeletal rig unit test suite:

```bash
./gradlew :app:testDebugUnitTest --tests "com.example.CricketEngineUnitTest" --tests "com.example.ExampleUnitTest"
```

---

<div align="center">

Built with **Kotlin**, **Jetpack Compose**, and **OpenGL ES** • Package ID: `com.aistudio.apexcricket.krmvxq`

</div>
