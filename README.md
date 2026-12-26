# PrismX Player

An MX Player-inspired Android 4K HDR video & music player built with **Kotlin**, **Jetpack Compose**, **Material Design 3**, **Media3 ExoPlayer**, and **Jetpack DataStore**.

## Key Features
- **10 Live Full-App Themes** (instant restyling across every screen, folder, button, menu, header, footer & slider):
  1. **Flat Color Pro** — Full editor for primary, secondary, background, surface, card, text, folder, slider colors, gradient angle, shade depth, and corner radius.
  2. **Neon Glow** — Electric neon borders, text shadows, and cyber grid.
  3. **Frosty Freeze Glass** — Frozen glacial lake artwork with specular ice rim highlights & frost sparkles.
  4. **Fully Animated UI** — Living kinetic aurora waves and gradient borders.
  5. **Liquid Glass** — Translucent fluid glass cards, curved meniscus highlights, floating micro-bubbles, undulating liquid ribbons, and draw-phase touch-reactive ripple lens.
  6. **Lava Hot** — Molten magma glow, volcanic rock artwork, and rising ember sparks.
  7. **Custom Studio** — Pick custom gallery images (zero-permission Android Photo Picker) or colors individually for Background, Header, Footer, Buttons, Folder Icon, Menu, and Sliders.
  8. **Ambient Music Sync** — Dynamic color-shifting theme and jumping titles driven by playback/optional `Visualizer` spectrum energy.
  9. **Sunset Tropical** — Golden-hour coral-ocean glass theme.
  10. **Coming Soon** — Reserved mystery slot.
- **Auto-Scan Library + Hidden Dot Folders** — Silently scans device videos & music (`MediaStore` + accessible public roots) on launch, including `.dot` hidden folders (**ON by default**, toggleable in Settings or header eye icon).
- **MX-Style HDR Video Player**:
  - Horizontal touch-slide seek with **watermark overlay** showing exact delta (`+01:24`) and start → target timestamps.
  - Custom progress bar with **small glowing dot indicator**, **remaining time on the LEFT** (`-04:12`), and **total actual video length on the RIGHT** (`12:45`).
  - Left/right vertical swipe for brightness & volume; double-tap seek.
  - Speed (`0.25x–4.0x`), Aspect Ratio (`Fit/Fill/Zoom/16:9/4:3`), Screen Lock, A-B Loop, Sleep Timer, Subtitle/Audio Track picker, Rotate, Real `Equalizer` + `BassBoost` + `LoudnessEnhancer`.
- **Background Playback** — Real `Media3 MediaSessionService` (`PrismPlaybackService`) keeps audio/video sound playing after minimizing/closing the app (toggle in Settings).
- **Automatic Floating Window (PiP)** — Pressing Home during video playback automatically transitions into a clean Picture-in-Picture floating window (toggle in Settings).

## Project Architecture
```text
app/src/main/java/com/example/
├── PrismXApp.kt                      # Application & repository container
├── MainActivity.kt                   # Edge-to-edge host, permissions, PiP lifecycle, adaptive nav
├── model/PrismModels.kt              # Themes, configs, settings, media & playback models
├── data/
│   ├── PreferencesRepository.kt      # Jetpack DataStore persistence
│   └── MediaScannerRepository.kt     # Auto MediaStore + hidden dot-folder + SAF scanner
├── player/
│   ├── PrismPlaybackService.kt       # Foreground Media3 MediaSessionService
│   ├── AudioFxController.kt          # Equalizer, BassBoost, LoudnessEnhancer & gated Visualizer
│   └── SharedPlayerBridge.kt         # Single ExoPlayer bridge with zero-noise progress state
└── ui/
    ├── MainViewModel.kt              # MVVM state & background scan coordinator
    ├── theme/                        # PrismThemeEngine + local Outfit/Space Grotesk/JetBrains Mono
    ├── components/                   # PrismBackdrop, PrismSurfaceCard, PrismFolderIcon, dot progress bar
    └── screens/                      # LibraryScreen, ThemesScreen, ThemeEditors, PlayerScreen, SettingsScreen
```

## Build Instructions
```bash
# Debug APK
./gradlew :app:assembleDebug

# Release APK (provide KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD env vars)
./gradlew :app:assembleRelease
```
