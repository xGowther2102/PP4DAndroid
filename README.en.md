<p align="right">
  <a href="README.md">Español</a> | <b>English</b>
</p>

# PP4DAndroid — Persona 4: Dancing All Night (PS Vita → Android ARM64)

<p align="center">
  <img src="PP4DAndroid/assets/pp4dandroid_logo_white_rounded.png" alt="PP4DAndroid Logo" width="520" />
</p>

<p align="center">
  <a href="https://github.com/xGowther2102/PP4DAndroid/releases/latest"><img src="https://img.shields.io/github/v/release/xGowther2102/PP4DAndroid?include_prereleases&label=release&color=FFE01B" alt="Release" /></a>
  <a href="https://github.com/xGowther2102/PP4DAndroid/releases"><img src="https://img.shields.io/github/downloads/xGowther2102/PP4DAndroid/total?label=downloads&color=4c1" alt="Downloads" /></a>
  <a href="https://github.com/xGowther2102/PP4DAndroid/issues"><img src="https://img.shields.io/github/issues/xGowther2102/PP4DAndroid?label=issues&color=00D4FF" alt="Issues" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="License GPL-3.0" /></a>
  <a href="https://ko-fi.com/xGowther2102"><img src="https://img.shields.io/badge/Ko--fi-support-FF5E5B?logo=ko-fi&logoColor=white" alt="Ko-fi" /></a>
  <br />
  <img src="https://img.shields.io/badge/Android-10%2B%20(arm64--v8a)-3DDC84?logo=android&logoColor=white" alt="Android 10+ arm64-v8a" />
  <img src="https://img.shields.io/badge/PS%20Vita-PCSE00764%20(US)-003791?logo=playstation&logoColor=white" alt="PS Vita PCSE00764" />
  <img src="https://img.shields.io/badge/Vulkan-1.1%2B-AC162C?logo=vulkan&logoColor=white" alt="Vulkan 1.1+" />
  <img src="https://img.shields.io/badge/SDL3-Android-1A5C9A" alt="SDL3 Android" />
</p>

> **Current version:** `v0.4.0-alpha` · **Port author:** `xGowther2102`

**PP4DAndroid** is a native ARM64 recomp port (`libp4d.so`) of **Persona 4: Dancing All Night (`PCSE00764`, US)** for Android using static recompilation instead of traditional emulation, powered by **native Vulkan**, **AAudio**, hardware **H.264 FMVs** (`AMediaCodec`), a live-editable **Dual Ring (`960×544`)** touch layout, **physical gamepads**, **Trophies**, and a custom **launcher**.

---

## Legal Notice

**PP4DAndroid** is an independent, non-profit project with no affiliation with **ATLUS**, **SEGA**, or **Sony Interactive Entertainment**. All trademarks and copyrights belong to their respective owners.

* This repository and published APKs **do not contain** game dumps (`eboot.bin`, `.cpk`, `.sfo`, `.trp`), PS Vita firmware modules (`.suprx`, `PSVUPDAT.PUP`), encryption keys, or recompiled game code.
* You must supply your own **legal decrypted dump** of *Persona 4: Dancing All Night* (US `PCSE00764`) and official **PS Vita FW 3.74** (`PSVUPDAT.PUP`, `3.60–3.74` supported).

---

## Project Status (`v0.4.0-alpha`)

| Area | Status | Notes |
| :--- | :--- | :--- |
| Native ARM64 / Vulkan recomp engine | Playable | **60 FPS** menus/results, **47–58 FPS** heavy 3D songs (POCO F3 / Adreno 650), auto **30 FPS** H.264 FMVs, persistent shader cache (`recipes.txt`). |
| AAudio | Working | `64–68 ms` queue, **`0` underruns** over full 10-min song run, A/V sync trim (`-40` to `+40 ms`). |
| Dual Ring `960×544` + Live Editor `✎` | Working | Auto-switches via `DanceProcess` (`st=11`), live drag & resize (`65%–160%`) for `SCR`, Ring targets, and Classic groups; `✎`/`✕` auto-avoid the metrics bar. |
| Physical gamepads + launcher nav | Working | Anti-OEM filter, 12-button remapper, Nintendo `A↔B/X↔Y` swap, dynamic prompts (`AUTO|PS|XBOX|SWITCH`), full launcher nav (`L1/R1/L2/R2/D-Pad/sticks/A/B/START`). |
| 6-tab Launcher, Verifier, Trophies & Updater | Working | `PLAY · SETTINGS · PAD · TROPHIES · FILES · INFO`, guided file verifier + folder importer, `AUTO` locale, built-in `PSVUPDAT.PUP` extractor, customizable PDG3 metrics (opacity `0–100%` + size), smooth UI transitions, plain-language glossary, Markdown release notes, cert + `SHA-256` verification. |
| `Root Kernel Boost` | Experimental | Opt-in (`su -c`), OFF by default; tunes `uclamp`, `schedutil`, `sconfig` and `kgsl min_freq` only while playing and restores original values on pause/exit. |
| `.zip` Mod Loader | Working | FIFO priority under `/sdcard/PP4DAndroid/mods/`; supports both **`v1.00` and `v1.01`** (automatically protects `v1.01` menus from older mods) and applies text/dialog overrides without modifying original game files. |
| Live Cheats | Working | Ephemeral in-RAM toggles from `SETTINGS → CHEATS` and `Quick Menu → CHEATS` (`No-Fail`, `Max Hype`, `Auto Fever`, `Good=Combo`, `All Perfect`, timing, note speed/visibility, hide HUD, `Debug Menu [EXP]`) plus save actions with auto `.zip` backup. |
| Diagnostics & Logs | Working | `pp4d_perf.log` (auto-rotates to `pp4d_perf.prev.log`, `2 MB` cap), `pp4d_crash.log` (Java + native), `pp4d_diagnostics.txt`, and `.zip` export. |

---

## Technical Features

- **Native recompilation architecture (`libp4d.so`):** static `ARMv7 → C → ARM64` recompilation with no JIT or traditional CPU emulation, linked against a custom HLE runtime (`loader`, `vfs`, `kernel`, `apputil`, `trophy`), process isolation (`:game` in `P4dActivity` + dedicated `LauncherActivity`), and dedicated storage under `/sdcard/PP4DAndroid/`.
- **Vulkan 1.1+ rendering & H.264 video:** `GXM/USSE → SPIR-V` shader translation with multithreaded async compilation (`build_worker`), zero-copy programmable `FB U8` blending, persistent shader cache (`shader_cache/recipes.txt`), `1x`/`2x` resolution scaling (`960×544` / `1920×1088`), anisotropic filtering up to `16x`, `FXAA 3.11`, `CAS Sharpen`, `Frames in Flight (1–3)`, `Present Mode` (`MAILBOX`/`FIFO`/`IMMEDIATE`), `60 FPS` target with automatic `30 FPS` fallback during hardware-decoded **H.264** FMVs (`AMediaCodec`).
- **Low-latency audio & sync:** native **AAudio** output via `SDL3`, `libatrac9` decoding + HLE `SceNgs`, configurable queue (`1–4` buffers; `2` buffers ≈ `64–68 ms` with `0` underruns), and A/V offset trim (`-40` to `+40 ms`).
- **Direct VFS & firmware extractor:** direct unextracted mounting for `app0:` (`data.cpk`/`vita.cpk`), `savedata0:` (async FIFO writes + `.zip` backups with zip-slip protection), and `addcont0:`; pure-Java `PSVUPDAT.PUP` extractor (`SCEUF → os0 SPKG → FAT16 → SELF → ELF` with `SHA-256` verification).
- **Dual Ring `960×544` & physical gamepads:** real-time `DanceProcess` state reading (`st==11`, excluding pause/replay) to auto-switch between classic layout and exact PS Vita ring geometry (`6` targets + `SCR`), live HUD editor (`✎`) with normalized coordinates and `65%–160%` scale, wide gamepad support with anti-OEM filter, 12-button remapping, Nintendo `A↔B/X↔Y` preset, dynamic prompts (`AUTO|PS|XBOX|SWITCH`), and full launcher gamepad navigation.
- **Telemetry, performance & security:** real-time hardware metrics bar (FPS, frametime, CPU/GPU, RAM, temperature, audio queue/UR) on a daemon thread (`1 Hz`, `0` overhead when `OFF`, `0–100%` opacity, `PEQ/MED/GRA` size, and auto-avoidance for `✎`/`✕`), reversible `Root Kernel Boost [EXPERIMENTAL]` (`su -c`), rotating logs (`pp4d_perf.log`/`pp4d_perf.prev.log`, Java+native `pp4d_crash.log`, `pp4d_diagnostics.txt`), and GitHub updater with Markdown release notes and dual verification (`APK SHA-256` + RSA-4096 v2 certificate).
- **`.zip` mods & in-RAM cheats (`ModManager` / `mods.c` / `cheats.c`):** FIFO merge of `.zip` packages into `cache/mods_merged.cpk` (`RECOMP_MOD_CPK` / `RECOMP_MOD_STRINGS`) without modifying original game dumps, 28 embedded alert overrides (`@alert:00..27`), live-toggleable ephemeral cheats, and `savedata/` helpers with automatic `.zip` backup.

---

## Screenshots

| Main Launcher | Graphics & Performance Settings |
| :---: | :---: |
| ![Main Launcher](docs/screenshots/menu_principal.jpg) | ![Graphics & Performance Settings](docs/screenshots/ajustes_graficos.jpg) |

| Trophies System (`TROPHY.TRP`) | In-Game Main Menu |
| :---: | :---: |
| ![Trophies System](docs/screenshots/logros.jpg) | ![In-Game Main Menu](docs/screenshots/menu_juego.jpg) |

| Song Select | Dual Ring Gameplay + Metrics |
| :---: | :---: |
| ![Song Select](docs/screenshots/eligiendo_cancion.jpg) | ![Dual Ring Gameplay + Metrics](docs/screenshots/gameplay.jpg) |

| Back Dock Menu | In-Game Quick Menu |
| :---: | :---: |
| ![Back Dock Menu](docs/screenshots/menu_back.jpg) | ![In-Game Quick Menu](docs/screenshots/quick_menu.jpg) |

---

## Requirements & Setup (`/sdcard/PP4DAndroid/`)

1. Android **10+** (`arm64-v8a`) with **Vulkan 1.1+**.
2. Place or import all required files under `/sdcard/PP4DAndroid/`:

```text
/sdcard/PP4DAndroid/
├── PCSE00764/
│   ├── eboot.bin                      ← v1.00 base OR v1.01 (plaintext ELF/FSELF)
│   ├── data/
│   │   ├── data.cpk
│   │   ├── vita.cpk
│   │   └── patch.cpk                  ← required only when using v1.01 (~481 MB)
│   ├── sce_module/
│   │   ├── libc.suprx
│   │   └── libfios2.suprx
│   └── sce_sys/
│       ├── param.sfo
│       └── trophy/NPWR09381_00/TROPHY.TRP
├── patch/PCSE00764/                   ← optional: separate v1.01 overlay without overwriting base
├── addcont/PCSE00764/                 ← optional: decrypted DLCs (25 on v1.00 · 41 on v1.01)
└── fw374/
    ├── libgxm_es4.suprx.elf
    └── libgpu_es4.suprx.elf
# Optional:
# └── mods/   ← .zip mod packages (original dumps untouched)
```

### Common Setup Issues

- **Encrypted files:** the game requires a fully decrypted copy; **the app does not decrypt files**. If you copy from **Vita3K**, game data and DLCs are usually ready, but `eboot.bin` and the files inside `sce_module/` remain encrypted — dump those decrypted from your PS Vita (for example using **VitaShell → *Open decrypted***).
- **Preparing your own copy (external tool):**&#8203; if your copy is encrypted and you prefer to prepare it on Android, the independent community utility **[VitaPrep](https://github.com/ereintony-code/VitaPrep)**&#8203; ([v1.0 APK](https://github.com/ereintony-code/VitaPrep/releases/tag/v1.0)) can help you inspect and prepare the data of **your own legitimately owned copy**. It is an external project unaffiliated with PP4DAndroid, not part of this repository or its APKs; this port does not bundle or distribute tools, keys, or game copies. Its use is solely the user's responsibility and requires lawful ownership of the game.
- **Region & version:** only the **US `PCSE00764` (`v1.00` or `v1.01`)** release is supported. European and Japanese copies are not supported yet. When using **`v1.01`**, include `data/patch.cpk` (~481 MB) as well; it also enables **41 DLCs** (vs **25** on `v1.00`).
- **Verifier & folder importer:** use **`IMPORT FOLDER`** and **`VERIFY` / `RE-VERIFY`** under **`FILES`**. The app tells you exactly which files are missing, encrypted, or misplaced, skips encrypted files during import, and can move misplaced ones with **`AUTO-FIX`**.
- **Mods on `v1.01`:** make sure you use mods updated for `v1.01`. If an older `v1.00`-only mod is enabled, the app automatically skips incompatible parts so DLC character and costume menus stay intact.
- **Reporting an issue:** always attach the `.zip` created from **`FILES → SAVES & LOGS → EXPORT (.ZIP)`**.

> **Firmware tip:** Use **`EXTRACT FROM PSVUPDAT.PUP (AUTO)`** in **FILES** or the **Setup Wizard** with your retail `PSVUPDAT.PUP` / `PSP2UPDAT.PUP` (`3.60–3.74`; official **FW 3.74** recommended).
>
> **Full guide:** see **[LAUNCHER_GUIDE.md](LAUNCHER_GUIDE.md)** *(in Spanish)* for detailed technical error tables, VitaShell vs Vita3K vs NoNpDrm comparison, `patch/PCSE00764/` overlay, dual mods, controls, and live HUD editor (`✎`).

---

## Stability & Performance Tips

- **Resolution & shaders:** start at **`1x` (`960×544`)** (use `2x` only with thermal headroom) and keep **`shader_cache/recipes.txt`**; replaying a song skips initial shader compilation.
- **Rendering queue:** set `Present Mode` to **`MAILBOX`** (or **`FIFO`** for lower heat/battery use) and **`Frames in Flight`** to **`2`**.
- **Audio & rhythm sync:** keep **AAudio at `2` buffers** (`≈ 64–68 ms`, `0` underruns); raise to `3` if crackling occurs, and tune **A/V offset (`-40` to `+40 ms`)** for Bluetooth audio.
- **Thermals & metrics:** leave metrics **`OFF`** during normal play (`0` overhead), close heavy background apps, and avoid playing while charging.
- **`Root Kernel Boost [EXPERIMENTAL]` (optional, root only):** found in **`SETTINGS → PERFORMANCE`** (OFF by default). Uses `su -c` to temporarily tune `uclamp`, `schedutil`, `sconfig`, and `kgsl min_freq` (Adreno) only during gameplay, restoring original values on pause/exit. May increase heat and battery drain; turn it off if you notice excessive heating or instability.

> Full walkthrough available in **[LAUNCHER_GUIDE.md](LAUNCHER_GUIDE.md)** *(in Spanish)*.

---

## Official Signature Verification

All official GitHub Releases APKs are signed with the same `PKCS12` RSA-4096 certificate (v2 scheme). The built-in updater checks both the APK `SHA-256` and this signing fingerprint:

```text
Cert SHA-256: e6206cf3224c32dc6a2dbc48a32af5610b6fab6ae6325eba3252a691c523873c
```

---

## Build & Technical Structure

Instructions for building the native ARM64 engine (`libp4d.so`) and **Debug** / signed **Release** APKs for `PP4DAndroid` (along with the launcher and `:game` process architecture) are documented in **[DEVELOPMENT.md](DEVELOPMENT.md)**.

---

## License

The Android port and launcher are licensed under **[GNU GPL v3.0](LICENSE)**, preserving original third-party library licenses (`SDL3`, `SDL_GameControllerDB`, `libatrac9`, `Vulkan/SPIR-V`, etc.). Any reuse or derivative work must preserve attribution and license terms.

---

## Support the Project

If you enjoy **PP4DAndroid** and would like to optionally support ongoing Android development and device testing, leaving a ⭐ on the repository or buying a coffee on Ko-fi helps a lot:

<p align="center">
  <a href="https://ko-fi.com/xGowther2102"><img src="https://ko-fi.com/img/githubbutton_sm.svg" alt="Support on Ko-fi" /></a>
</p>
