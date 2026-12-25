<p align="right">
  <b>Español</b> | <a href="README.en.md">English</a>
</p>

# PP4DAndroid — Persona 4: Dancing All Night (PS Vita → Android ARM64)

<p align="center">
  <img src="PP4DAndroid/assets/pp4dandroid_logo_bg.png" alt="PP4DAndroid Logo" width="520" />
</p>

<p align="center">
  <a href="https://github.com/xGowther2102/PP4DAndroid/releases/latest"><img src="https://img.shields.io/github/v/release/xGowther2102/PP4DAndroid?include_prereleases&label=release&color=FFE01B" alt="Release" /></a>
  <a href="https://github.com/xGowther2102/PP4DAndroid/releases"><img src="https://img.shields.io/github/downloads/xGowther2102/PP4DAndroid/total?label=downloads&color=4c1" alt="Downloads" /></a>
  <a href="https://github.com/xGowther2102/PP4DAndroid/issues"><img src="https://img.shields.io/github/issues/xGowther2102/PP4DAndroid?label=issues&color=00D4FF" alt="Issues" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="License GPL-3.0" /></a>
  <a href="https://ko-fi.com/xGowther2102"><img src="https://img.shields.io/badge/Ko--fi-apoyar-FF5E5B?logo=ko-fi&logoColor=white" alt="Ko-fi" /></a>
  <br />
  <img src="https://img.shields.io/badge/Android-10%2B%20(arm64--v8a)-3DDC84?logo=android&logoColor=white" alt="Android 10+ arm64-v8a" />
  <img src="https://img.shields.io/badge/PS%20Vita-PCSE00764%20(US)-003791?logo=playstation&logoColor=white" alt="PS Vita PCSE00764" />
  <img src="https://img.shields.io/badge/Vulkan-1.1%2B-AC162C?logo=vulkan&logoColor=white" alt="Vulkan 1.1+" />
  <img src="https://img.shields.io/badge/SDL3-Android-1A5C9A" alt="SDL3 Android" />
</p>

> **Versión actual:** `v0.4.0-alpha` · **Creador del port:** `xGowther2102`

**PP4DAndroid** es un port nativo recompilado (`libp4d.so`) de **Persona 4: Dancing All Night (`PCSE00764`, US)** para Android ARM64 mediante recompilación estática en lugar de emulación tradicional, con **Vulkan nativo**, **audio AAudio**, cinemáticas **H.264** (`AMediaCodec`), control táctil **Dual Ring (`960×544`)** editable en vivo, soporte amplio de **mandos físicos**, sistema de **Logros** y **launcher propio**.

---

## Aviso Legal

**PP4DAndroid** es un proyecto independiente y sin fines de lucro. No tiene afiliación, respaldo ni relación alguna con **ATLUS**, **SEGA** ni **Sony Interactive Entertainment**. Todas las marcas registradas y derechos de autor pertenecen a sus respectivos propietarios.

* Este repositorio y los APK publicados **no incluyen** dumps del juego (`eboot.bin`, `.cpk`, `.sfo`, `.trp`), módulos de firmware PS Vita (`.suprx`, `PSVUPDAT.PUP`), claves ni código recompilado de juego.
* Necesitas aportar tu propia **copia legal descifrada** de *Persona 4: Dancing All Night* (US `PCSE00764`) y el firmware oficial **PS Vita 3.74** (`PSVUPDAT.PUP`, compatible `3.60–3.74`).

---

## Estado del proyecto (`v0.4.0-alpha`)

| Área | Estado | Notas |
| :--- | :--- | :--- |
| Motor nativo recompilado ARM64 / Vulkan | Jugable | **60 FPS** en menús/resultados, **47–58 FPS** en canciones 3D pesadas (POCO F3 / Adreno 650), **30 FPS** automáticos en FMVs H.264 y caché de shaders (`recipes.txt`). |
| Audio AAudio | Funcional | Cola `64–68 ms`, **`0` underruns** medidos en canción completa (`10 min`), ajuste A/V (`-40` a `+40 ms`). |
| Control Dual Ring `960×544` + Editor `✎` | Funcional | Cambio automático vía `DanceProcess` (`st=11`), editor en vivo para mover/escalar (`65%–160%`) botones `SCR`, dianas Ring y grupos Classic; `✎`/`✕` se ajustan solos ante las métricas. |
| Mandos físicos + navegación launcher | Funcional | Filtro anti-OEM, remapeo de 12 botones, preset Nintendo `A↔B/X↔Y`, prompts dinámicos (`AUTO|PS|XBOX|SWITCH`) y navegación completa del launcher (`L1/R1/L2/R2/D-Pad/sticks/A/B/START`). |
| Launcher (6 pestañas), Verificador, Logros y Updater | Funcional | `JUGAR · AJUSTES · MANDO · LOGROS · ARCHIVOS · INFO`, verificador con asistente guiado e importador de carpetas, `idioma AUTO`, extractor automático `PSVUPDAT.PUP`, métricas PDG3 ajustables (transparencia `0–100%` y tamaño), transiciones fluidas, glosario claro, notas Markdown y verificación de firma + `SHA-256`. |
| `Root Kernel Boost` | Experimental | Opcional (`su -c`), apagado por defecto; ajusta `uclamp`, `schedutil`, `sconfig` y `kgsl min_freq` solo al jugar y restaura valores originales al pausar o salir. |
| Cargador de Mods (`.zip`) | Funcional | Prioridad FIFO en `/sdcard/PP4DAndroid/mods/`; compatible con **`v1.00` y `v1.01`** (protege automáticamente los menús de `v1.01` frente a mods antiguos) y traduce textos/avisos del juego sin tocar los archivos originales. |
| Trucos en vivo | Funcional | Efímeros en RAM desde `AJUSTES → TRUCOS` y `Quick Menu → TRUCOS` (`No-Fail`, `Max Hype`, `Auto Fever`, `Good=Combo`, `All Perfect`, timing, velocidad/visibilidad de notas, ocultar HUD, `Debug Menu [EXP]`) y acciones de guardado con backup `.zip`. |
| Diagnóstico y Logs | Funcional | `pp4d_perf.log` (rotación automática a `pp4d_perf.prev.log`, tope `2 MB`), `pp4d_crash.log` (Java + nativo), `pp4d_diagnostics.txt` y exportación `.zip`. |

---

## Características técnicas

- **Recompilación nativa directa (`libp4d.so`):** recompilación estática `ARMv7 → C → ARM64` sin JIT ni emulación de CPU tradicional, enlazada con runtime HLE propio (`loader`, `vfs`, `kernel`, `apputil`, `trophy`), aislamiento de proceso (`:game` en `P4dActivity` + launcher dedicado en `LauncherActivity`) y directorio dedicado `/sdcard/PP4DAndroid/`.
- **Renderizado Vulkan 1.1+ y vídeo H.264:** traducción `GXM/USSE → SPIR-V` con compilación asíncrona multihilo (`build_worker`), blending programable `FB U8` sin copia, caché persistente de shaders (`shader_cache/recipes.txt`), escalado `1x`/`2x` (`960×544` / `1920×1088`), filtrado anisotrópico hasta `16x`, `FXAA 3.11`, `CAS Sharpen`, `Frames in Flight (1–3)`, `Present Mode` (`MAILBOX`/`FIFO`/`IMMEDIATE`), objetivo `60 FPS` con cambio automático a `30 FPS` en cinemáticas **H.264** decodificadas por hardware (`AMediaCodec`).
- **Audio de baja latencia y sincronización:** salida nativa **AAudio** vía `SDL3`, decodificación `libatrac9` + HLE `SceNgs`, cola configurable (`1–4` buffers; `2` buffers ≈ `64–68 ms` con `0` underruns) y compensación A/V (`-40` a `+40 ms`).
- **VFS directo y extractor de firmware:** montaje directo sin descomprimir de `app0:` (`data.cpk`/`vita.cpk`), `savedata0:` (escritura asíncrona FIFO + respaldos `.zip` con protección zip-slip) y `addcont0:`; extractor puro en Java de `PSVUPDAT.PUP` (`SCEUF → os0 SPKG → FAT16 → SELF → ELF` con verificación `SHA-256`).
- **Control Dual Ring `960×544` y mandos físicos:** lectura en tiempo real de `DanceProcess` (`st==11`, excluyendo pausa/replay) para alternar entre layout clásico y anillo exacto PS Vita (`6` dianas + `SCR`), editor HUD en vivo (`✎`) con coordenadas normalizadas y escala `65%–160%`, soporte amplio de mandos con filtro anti-OEM, remapeo de 12 botones, preset Nintendo `A↔B/X↔Y`, prompts dinámicos (`AUTO|PS|XBOX|SWITCH`) y navegación completa del launcher por mando.
- **Telemetría, rendimiento y seguridad:** barra de métricas en tiempo real (FPS, frametime, CPU/GPU, RAM, temperatura, cola de audio/UR) en hilo daemon (`1 Hz`, `0` carga en `OFF`, transparencia `0–100%`, tamaño `PEQ/MED/GRA` y auto-evitación de botones `✎`/`✕`), `Root Kernel Boost [EXPERIMENTAL]` reversible (`su -c`), logs rotativos (`pp4d_perf.log`/`pp4d_perf.prev.log`, `pp4d_crash.log` Java+nativo, `pp4d_diagnostics.txt`) y actualizador GitHub con notas Markdown y verificación dual (`APK SHA-256` + certificado v2 RSA-4096).
- **Mods `.zip` y trucos en RAM (`ModManager` / `mods.c` / `cheats.c`):** fusión FIFO de paquetes `.zip` en `cache/mods_merged.cpk` (`RECOMP_MOD_CPK` / `RECOMP_MOD_STRINGS`) sin alterar los archivos base del juego, soporte de 28 alertas embebidas (`@alert:00..27`) y trucos efímeros conmutables al vuelo + utilidades de `savedata/` con backup `.zip` automático.

---

## Capturas de muestra

| Launcher principal | Ajustes gráficos y rendimiento |
| :---: | :---: |
| ![Launcher principal](docs/screenshots/menu_principal.jpg) | ![Ajustes gráficos y rendimiento](docs/screenshots/ajustes_graficos.jpg) |

| Sistema de logros (`TROPHY.TRP`) | Menú del juego |
| :---: | :---: |
| ![Sistema de logros](docs/screenshots/logros.jpg) | ![Menú del juego](docs/screenshots/menu_juego.jpg) |

| Selección de canción | Gameplay Dual Ring + Métricas |
| :---: | :---: |
| ![Selección de canción](docs/screenshots/eligiendo_cancion.jpg) | ![Gameplay Dual Ring + Métricas](docs/screenshots/gameplay.jpg) |

| Menú Atrás (Back Dock) | Menú Rápido en partida |
| :---: | :---: |
| ![Menú Atrás](docs/screenshots/menu_back.jpg) | ![Menú Rápido](docs/screenshots/quick_menu.jpg) |

---

## Requisitos e instalación (`/sdcard/PP4DAndroid/`)

1. Android **10+** (`arm64-v8a`) con soporte **Vulkan 1.1+**.
2. Copia o importa todos los archivos obligatorios dentro de `/sdcard/PP4DAndroid/`:

```text
/sdcard/PP4DAndroid/
├── PCSE00764/
│   ├── eboot.bin                      ← v1.00 base O v1.01 (ELF/FSELF descifrado)
│   ├── data/
│   │   ├── data.cpk
│   │   ├── vita.cpk
│   │   └── patch.cpk                  ← obligatorio solo si usas v1.01 (~481 MB)
│   ├── sce_module/
│   │   ├── libc.suprx
│   │   └── libfios2.suprx
│   └── sce_sys/
│       ├── param.sfo
│       └── trophy/NPWR09381_00/TROPHY.TRP
├── patch/PCSE00764/                   ← opcional: update v1.01 separado sin sobrescribir la base
├── addcont/PCSE00764/                 ← opcional: DLCs descifrados (25 en v1.00 · 41 en v1.01)
└── fw374/
    ├── libgxm_es4.suprx.elf
    └── libgpu_es4.suprx.elf
# Opcional:
# └── mods/   ← paquetes .zip de mods (sin modificar dumps originales)
```

### Problemas frecuentes antes de iniciar

- **Archivos cifrados:** el juego necesita una copia completamente descifrada; **la app no descifra archivos**. Si usas **Vita3K**, los datos y DLCs suelen estar listos, pero `eboot.bin` y los módulos de `sce_module/` siguen cifrados y debes prepararlos descifrados desde tu PS Vita (por ejemplo con **VitaShell → *Open decrypted***).
- **Preparar tu propia copia (herramienta externa):**&#8203; si tu copia está cifrada y prefieres prepararla desde Android, existe la utilidad comunitaria independiente **[VitaPrep](https://github.com/ereintony-code/VitaPrep)**&#8203; ([APK v1.0](https://github.com/ereintony-code/VitaPrep/releases/tag/v1.0)), que ayuda a inspeccionar y preparar los datos de **tu propia copia legítima**. Es un proyecto externo sin afiliación con PP4DAndroid, no forma parte de este repositorio ni de sus APK, y este port no incluye ni distribuye herramientas, claves ni copias de juego. Su uso es responsabilidad del usuario y requiere poseer legítimamente el juego.
- **Región y versión:** solo funciona la versión **US `PCSE00764` (`v1.00` o `v1.01`)**. Las versiones de Europa y Japón no están soportadas. Si usas la **`v1.01`**, recuerda incluir también `data/patch.cpk` (~481 MB); además desbloquea **41 DLCs** (frente a **25** en `v1.00`).
- **Verificador e importador de carpetas:** usa **`IMPORTAR CARPETA`** y **`VERIFICAR` / `REVERIFICAR`** en **`ARCHIVOS`**. La app te dice exactamente qué archivo falta, está cifrado o quedó fuera de lugar, omite archivos cifrados al importar y puede reubicar los desordenados con **`MOVER AUTO`**.
- **Mods en `v1.01`:** asegúrate de usar mods actualizados para `v1.01`. Si tienes un mod viejo pensado solo para `v1.00`, la app omite automáticamente las partes incompatibles para no dañar los menús de personajes DLC ni de vestimenta.
- **Reportar un problema:** adjunta siempre el `.zip` generado desde **`ARCHIVOS → SAVES Y LOGS → EXPORTAR (.ZIP)`**.

> **Tip firmware:** desde **ARCHIVOS** o el **Asistente de instalación** pulsa **`EXTRAER DESDE PSVUPDAT.PUP (AUTO)`** con tu `PSVUPDAT.PUP` / `PSP2UPDAT.PUP` retail (`3.60–3.74`; recomendada **FW 3.74 oficial**).
>
> **Guía completa:** consulta **[LAUNCHER_GUIDE.md](LAUNCHER_GUIDE.md)** para el detalle técnico de cada error, comparativa VitaShell vs Vita3K vs NoNpDrm, overlay `patch/PCSE00764/`, mods duales, controles y editor HUD (`✎`).

---

## Recomendaciones de estabilidad

- **Resolución y shaders:** inicia en **`1x` (`960×544`)** (usa `2x` solo con margen térmico) y conserva **`shader_cache/recipes.txt`**; la segunda pasada de cada canción evita la compilación inicial de shaders.
- **Rendimiento:** `Present Mode` en **`MAILBOX`** (o **`FIFO`** para menor calor/batería) y **`Frames in Flight`** en **`2`**.
- **Audio y ritmo:** **AAudio en `2` buffers** (`≈ 64–68 ms`, `0` underruns); sube a `3` si hay cortes y ajusta **A/V (`-40` a `+40 ms`)** con Bluetooth.
- **Temperatura y métricas:** deja las métricas en **`OFF`** en sesiones normales (`0` sobrecarga), cierra apps pesadas y evita jugar cargando el dispositivo.
- **`Root Kernel Boost [EXPERIMENTAL]` (opcional, solo root):** disponible en **`AJUSTES → RENDIMIENTO`** (apagado por defecto). Usa `su -c` para ajustar temporalmente `uclamp`, `schedutil`, `sconfig` y `kgsl min_freq` (Adreno) solo al jugar y restaura los valores originales al pausar o salir. Puede elevar temperatura y consumo; desactívalo si notas calor excesivo o inestabilidad.

> Guía ampliada en **[LAUNCHER_GUIDE.md](LAUNCHER_GUIDE.md)**.

---

## Verificación de firma oficial

Todos los APKs oficiales publicados en **GitHub Releases** están firmados con el mismo certificado `PKCS12` RSA-4096 (esquema v2). El actualizador integrado comprueba automáticamente tanto el `SHA-256` del APK como esta huella:

```text
Cert SHA-256: e6206cf3224c32dc6a2dbc48a32af5610b6fab6ae6325eba3252a691c523873c
```

---

## Compilación y estructura técnica

Las instrucciones para compilar el motor nativo (`libp4d.so`) y los APK **Debug** / **Release** de `PP4DAndroid` (así como la arquitectura del launcher y del proceso `:game`) se encuentran en **[DEVELOPMENT.md](DEVELOPMENT.md)**.

---

## Licencia

El código del port Android y su launcher están licenciados bajo **[GNU GPL v3.0](LICENSE)**, manteniendo las licencias originales de librerías de terceros (`SDL3`, `SDL_GameControllerDB`, `libatrac9`, `Vulkan/SPIR-V`, etc.). Cualquier reutilización o derivado debe conservar la atribución y los términos de la licencia.

---

## Apoyar el proyecto

Si **PP4DAndroid** te está gustando y deseas apoyar el desarrollo continuo y las pruebas en dispositivos Android de forma opcional, una ⭐ en el repositorio o un café en Ko-fi ayudan muchísimo:

<p align="center">
  <a href="https://ko-fi.com/xGowther2102"><img src="https://ko-fi.com/img/githubbutton_sm.svg" alt="Apoyar en Ko-fi" /></a>
</p>
