# Guía de Desarrollo y Compilación — PP4DAndroid

Guía técnica directa sobre la estructura del repositorio, compilación del motor nativo ARM64 (`libp4d.so`), empaquetado/firma de `.apk` y arquitectura en tiempo real de **PP4DAndroid**.

---

## 1. Alcance y exclusiones de compilación

El repositorio público incluye el runtime HLE propio (`Engine/`), el puente nativo Android (`p4d_android_main.c`) y el proyecto Gradle/launcher (`PP4DAndroid/`). Por motivos legales y de seguridad, **`.gitignore` excluye**:

- Dumps del juego y firmware (`Engine/PCSE00764/`, `Firmware/`, `*.cpk`, `*.suprx`, `*.pup`, `*.sfo`, `*.trp`, `eboot.bin`).
- Código recompilado generado desde el binario del juego (`Engine/game/*.c`, `Engine/modules/*.c`).
- Llaves de firma y artefactos de salida (`PP4DAndroid/keystore.properties`, `*.jks`, `*.keystore`, `*.apk`, `*.aab`, `local.properties`).

Para compilar un APK funcional necesitas generar o colocar tus propias unidades en `Engine/game/` y `Engine/modules/`.

---

## 2. Estructura del repositorio

```text
PP4DRECOMP/
├── README.md                          ← Documentación principal (ES)
├── README.en.md                       ← Documentation (EN)
├── DEVELOPMENT.md                     ← Esta guía técnica
├── LICENSE                            ← GNU GPL v3.0
├── .gitignore                         ← Excluye dumps, módulos generados, llaves y APKs
├── docs/screenshots/                  ← Capturas públicas del launcher y gameplay
├── Engine/                            ← Motor nativo recompilado compartido
│   ├── include/                       ← Cabeceras base (p4d.h, rt.h)
│   ├── loader/                        ← Cargador ELF/NIDs (p4d_loader.c, p4d_nidmap.h)
│   ├── vfs/                           ← VFS directo app0:/savedata0:/addcont0: (p4d_vfs.c)
│   ├── runtime/                       ← Subsistemas HLE (core, gfx, audio, media, input, ui, net, stubs, platform)
│   ├── third_party/                   ← hevag, libatrac9, stb
│   ├── game/                          ← [ignorado] game*.c generados desde eboot.bin
│   └── modules/                       ← [ignorado] mod_libc / libfios2 / libgpu_es4 / libgxm_es4
└── PP4DAndroid/                       ← Proyecto Gradle Android (com.pp4dandroid.xgowther2102)
    ├── local.properties               ← [ignorado] Ruta local del Android SDK
    ├── keystore.properties            ← [ignorado] Credenciales locales de firma Release
    └── app/
        ├── build.gradle               ← SDK 35/min 29, arm64-v8a, firma y BuildConfig.RELEASE_CERT_SHA256
        ├── libs/SDL3-3.4.22.aar       ← Empaquetado Java/Kotlin de SDL3
        └── src/main/
            ├── jniLibs/arm64-v8a/libSDL3.so
            ├── cpp/
            │   ├── CMakeLists.txt     ← Compila libp4d.so (-O2, -ffp-contract=off, compile_pool=2)
            │   ├── p4d_android_main.c ← Bridge SDL3/Android, JNI, ciclo de vida y logging
            │   └── third_party/sdl3/include/
            └── java/com/pp4dandroid/xgowther2102/   ← 24 clases Java del launcher y runtime UI
```

### Clases Java (`com.pp4dandroid.xgowther2102`, 24 archivos)

| Grupo | Clases |
| :--- | :--- |
| **Launcher y tema** | `LauncherActivity`, `PersonaTheme`, `RhythmEqualizerView`, `MenuBgmPlayer`, `UiSfxPlayer`, `MarkdownRenderer`, `GraphicsGlossary` |
| **Asistente, dumps, mods y logros** | `SetupWizardOverlay`, `DumpChecker`, `VitaPupExtractor`, `ModManager`, `TrophyPackReader`, `IniStore` |
| **Juego, HUD y controles** | `P4dActivity`, `InGameMenuOverlay`, `TouchOverlayView`, `GamepadUtils`, `GamepadRemapper`, `PadPreviewView` |
| **Rendimiento y diagnóstico** | `PerfHudMonitor`, `RootKernelBoost` |
| **Actualizador OTA** | `UpdateChecker`, `UpdateNotifier`, `ApkFileProvider` |

---

## 3. Requisitos previos

- **Android SDK:** `compileSdk 35`, `targetSdk 35`, `minSdk 29` (Android 10+, ABI `arm64-v8a`).
- **Android NDK:** `28.2.13676358`.
- **CMake:** `3.22.1`.
- **JDK:** JDK 17+ (`sourceCompatibility` / `targetCompatibility` fijados en Java 11).
- **`PP4DAndroid/local.properties`:** apuntando a tu instalación local del SDK (`sdk.dir=...`).
- **Unidades recompiladas:** archivos `.c`/`.h` presentes en `Engine/game/` y `Engine/modules/`.

---

## 4. Compilación de `libp4d.so` y `.apk`

Gradle invoca automáticamente `PP4DAndroid/app/src/main/cpp/CMakeLists.txt` para compilar **`libp4d.so`** (`arm64-v8a`) junto con las fuentes de `Engine/`.

- Opciones nativas clave: `-DANDROID_PLATFORM=android-29`, `-DANDROID_STL=none`, `-O2 -ffp-contract=off -w`, `useLegacyPackaging = false`.
- Límites de memoria integrados en CMake: `compile_pool=2` y `link_pool=1` para evitar picos de RAM al compilar los módulos grandes de `Engine/game/`.
- Enlazado: `SDL3::SDL3` (`libSDL3.so`), `mediandk`, `z`, `log`, `android`, `m`.

### Variante Debug

Ejecutar dentro de `PP4DAndroid/`:

```powershell
.\gradlew.bat assembleDebug --no-daemon
```

Salida: `PP4DAndroid/app/build/outputs/apk/debug/`.

### Variante Release firmada

Configura tus credenciales mediante `PP4DAndroid/keystore.properties` (excluido de Git) o variables de entorno:

```properties
# PP4DAndroid/keystore.properties (ejemplo sin valores reales)
storeFile=tu-keystore-release.jks
storePassword=<tu-password>
keyAlias=<tu-alias>
keyPassword=<tu-password>
```

Variables de entorno equivalentes: `PP4D_STORE_FILE`, `PP4D_STORE_PASSWORD`, `PP4D_KEY_ALIAS` y `PP4D_KEY_PASSWORD`.

`app/build.gradle` lee el certificado (`PKCS12` o `JKS`) y rellena automáticamente `BuildConfig.RELEASE_CERT_SHA256` para la verificación integrada del actualizador. En `debug`, ese campo queda vacío (`""`).

Compilar Release (dentro de `PP4DAndroid/`):

```powershell
.\gradlew.bat assembleRelease -x lintVitalRelease --no-daemon
```

> **Nota conocida (JDK 25 + `--no-daemon`):** `lintVitalAnalyzeRelease` falla en AGP con `Already disposed: MessageBus`, por lo que se recomienda pasar `-x lintVitalRelease`.

Salida: `PP4DAndroid/app/build/outputs/apk/release/`.

### Verificación de firma y hash

```powershell
# Firma v2 y huella del certificado
apksigner verify --verbose --print-certs .\app\build\outputs\apk\release\<tu-apk>.apk

# SHA-256 del APK (Windows PowerShell)
Get-FileHash -Algorithm SHA256 .\app\build\outputs\apk\release\<tu-apk>.apk
```

---

## 5. Arquitectura en tiempo real (Android)

- **Aislamiento de procesos:**
  - `LauncherActivity` corre en el proceso principal (6 pestañas: `JUGAR · AJUSTES · MANDO · LOGROS · ARCHIVOS · INFO`, `SetupWizardOverlay`, `VitaPupExtractor`, `UpdateChecker`).
  - `P4dActivity` corre en el proceso dedicado `:game` (extiende `SDLActivity`, carga `libSDL3.so` + `libp4d.so`).
- **Configuración y puente JNI:**
  - `IniStore` y `p4d_android_main.c` comparten `/sdcard/PP4DAndroid/pp4d.ini`.
  - En vivo se consultan estado de `DanceProcess` (`st==11` para alternar el layout Dual Ring excluyendo pausa/replay), contadores de rendimiento para `PerfHudMonitor`, ajustes de render y salida limpia.
  - **Mods y trucos nativos (`mods.{h,c}`, `cheats.{h,c}`):** `ModManager` fusiona paquetes `.zip` habilitados en `cache/mods_merged.cpk` y `cache/mods_strings.tsv` (`RECOMP_MOD_CPK` / `RECOMP_MOD_STRINGS`), aplicando overlay CPK sin tocar dumps y parcheando las 28 alertas embebidas (`@alert:00..27`); `P4dActivity` reenvía la configuración de trucos y acciones de guardado vía `nativeSetCheatConfig` / `nativeApplySaveCheat`.
- **`RootKernelBoost` (EXPERIMENTAL):**
  - Desactivado por defecto y estrictamente opt-in vía `su -c`. Solo aplica ajustes temporales (`uclamp`, `schedutil`, `sconfig`, `kgsl min_freq`) durante el juego y restaura los valores originales en `onPause` / `exitToLauncher`.
- **Mapa de datos y diagnóstico (`/sdcard/PP4DAndroid/`):**
  - `PCSE00764/` — Dump legal descifrado del juego (`eboot.bin`, `data/*.cpk`, `sce_sys/`).
  - `fw374/` — Módulos `libgxm_es4.suprx.elf` y `libgpu_es4.suprx.elf`.
  - `mods/` — Paquetes `.zip` opcionales ordenados por prioridad FIFO (`mod.json`, `files/`, `strings_eboot.tsv`).
  - `cache/mods_merged.cpk` y `cache/mods_strings.tsv` — Caché fusionada temporal regenerada al cambiar mods.
  - `savedata/` — Partidas y respaldos `.zip` (con validación anti zip-slip).
  - `shader_cache/recipes.txt` — Caché persistente de recetas de shaders Vulkan.
  - `pp4d_perf.log` / `pp4d_perf.prev.log` — Logs rotativos de rendimiento (tope `2 MB`).
  - `pp4d_crash.log` — Captura de fallos Java y nativos (`SIGSEGV/ABRT/BUS/FPE/ILL`).
  - `pp4d_diagnostics.txt` — Reporte resumido de entorno y estado del dispositivo.
