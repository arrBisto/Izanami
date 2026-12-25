# Izanami

An Android multi-agent cyber HUD workspace built with Kotlin, Jetpack Compose, Material 3, and a companion C++20 native core.

## Overview

Izanami combines a pure-black neon launcher, a floating draggable assistant orb, vault-linked online and local AI routing, voice duplex controls, preflight safety guards, reverse-engineering and math tools, and a project hub in one Android app (`com.arrbisto.izanami`).

## Features

- **Launcher HUD**: Vertically scrollable 3-column neon grid with a hexagonal hero orb that minimizes into a floating overlay.
- **Chat**: Full-screen conversation view with live token telemetry, microphone control, and zero-permission photo/file attachments (`PickVisualMedia` and `OpenDocument`).
- **Models**: Combined online token counter, **Online / Offline** mode switch, **Uncensored** model filter, 13 vault-linked API providers with free-tier model chips, custom provider endpoint support, and local GGUF/ONNX folder scanning.
- **Orb Skin**: Built-in **Izanami** skins (`Orb`, `Bust`, `Full Body`), custom character skin library stored on disk via the system photo picker, and 5 live-previewed speech bubble styles (`Cyber Glass`, `Neon HUD`, `Classic`, `Crimson`, `Minimal`).
- **Voice**: Male/Female voice profile presets, pitch/rate/VAD silence sliders, Open Chat duplex toggle, and Orb press-to-talk vs. drag gesture settings.
- **Universal Gotchas**: Persisted failure signatures and avoidance rules with a live preflight command/prompt tester, one-tap universal safety presets, and per-rule enable/disable switches.
- **RAG Memory**: Local chunk indexing and retrieval alongside Gotcha memory inspection.
- **Projects**: Track GitHub repositories, local apps, scripts, and docs with direct shortcuts into VSCodroid and RE Lab.
- **RE Lab**: Reverse-engineering and repository analysis tools.
- **ASM Lab & Maths Lab**: Assembly sandbox, calculus, physics, and astrophysics solvers.
- **Bot Studio**: Avatar anchor calibration and agent visual configuration.
- **Sandbox (PRoot)**: Terminal sandbox interface for Linux environment workflows.
- **Vault**: Hardware-backed key storage handle manager (`{{VAULT:name}}` indirection).
- **Black Box**: Boot self-heal checkpoints and crash recovery log.
- **Blueprint, Scratch Pad, Skills, Plugins, Game Lab, VSCodroid, Soul Matrix**: Supporting multi-agent telemetry, 5-channel scratch notes, procedural skills, Lua/native plugin manager, game vision co-pilot, IDE workspace, and persona tuning sliders.

## Architecture

```text
app/src/main/java/com/arrbisto/izanami/
├── MainActivity.kt               # Edge-to-edge host & route navigation
├── jni/NativeIzanamiBridge.kt    # JNI bridge with Kotlin fallback & persistence
├── service/                      # Floating overlay & audio duplex services
└── ui/
    ├── launcher/                 # Cyber HUD launcher grid
    ├── tabs/                     # Feature tabs (Chat, Models, Gotchas, Voice, etc.)
    ├── theme/                    # AMOLED glass theme, typography & avatar renderer
    └── wizard/                   # First-run setup wizard

native/src/                       # C++20 core (38 source files linked via CMakeLists.txt)
CMakeLists.txt                    # Native library build definition
.github/workflows/build-izanami.yml
```

The app attempts to load `libizanami_core.so` at runtime and falls back seamlessly to its Kotlin implementation when built without the NDK.

## Security & Privacy

- Backups and cloud/device extraction are explicitly disabled (`backup_rules.xml`, `data_extraction_rules.xml`).
- Media and file attachments use zero-permission Android system pickers instead of broad storage permissions.
- Secrets and build artifacts (`.env*`, keystores, `build/`, `.cxx/`, temp folders) are excluded via `.gitignore`.
- API keys are referenced through Vault handles (`{{VAULT:name}}`) rather than hardcoded in source files.

## Building

### Debug APK (Gradle)
```bash
./gradlew :app:assembleDebug
```

### Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```

### CI Build
See `.github/workflows/build-izanami.yml` for the automated GitHub Actions build workflow.
