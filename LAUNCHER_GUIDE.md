# Guía de uso del Launcher — PP4DAndroid

Manual rápido en español para configurar y aprovechar todas las pestañas, controles, ajustes y menús en partida del launcher Android de **PP4DAndroid** (`com.pp4dandroid.xgowther2102`).

---

## 1. Primer inicio y configuración rápida

Al abrir **PP4DAndroid** por primera vez seguirás tres pasos automáticos:

1. **Ajustes rápidos:** configura **idioma** (`AUTO | ES | EN`), **tema**, **estilo de inicio** (`Estilo A` / `Estilo B`), **control táctil**, **métricas** y **música de fondo**. Los cambios de idioma, tema y estilo se aplican al instante.
2. **Cartel de bienvenida:** resumen del estado del port, requisitos básicos y enlace opcional de apoyo.
3. **Asistente de instalación (`Setup Wizard`):** concede el permiso de almacenamiento para acceder a `/sdcard/PP4DAndroid/` e importa o comprueba tus archivos del juego y firmware.

> Puedes reabrir la configuración desde **`AJUSTES`** o revisar los archivos en **`ARCHIVOS`** en cualquier momento.

---

## 2. Preparar archivos y extraer firmware (`ARCHIVOS`)

Todos los archivos obligatorios deben estar dentro de `/sdcard/PP4DAndroid/` (ningún archivo del juego es opcional):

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
```

> **Importante:** solo se admite **US `PCSE00764` v1.00 y v1.01** en claro (`EN_CLARO`). **PP4DAndroid NO descifra contenido DRM ni incluye claves.** Las regiones EU (`PCSB`) y JP (`PCSG`) no están soportadas.

### Comparativa de origen del dump (VitaShell vs Vita3K vs NoNpDrm/PFS)

| Origen | `data.cpk` / `vita.cpk` / `patch.cpk` / `TROPHY.TRP` / `addcont/` | `eboot.bin` / `sce_module/*.suprx` | ¿Listo para `PP4DAndroid`? |
| :--- | :--- | :--- | :--- |
| **VitaShell → *Open decrypted*** (PS Vita) | `EN_CLARO` (`CPK+@UTF` / `TRP`) | `EN_CLARO` (`ELF32` o `FSELF`) | **Sí** |
| **Vita3K** (`ux0/app/PCSE00764/`) | `EN_CLARO` (`CPK+@UTF` / `TRP`) | **`CIFRADO` (`SCE\0` SELF retail)** | **Parcial** (faltan binarios en claro) |
| **NoNpDrm / PFS sin abrir** (`sce_pfs/files.db`) | **`CIFRADO`** (`SCENGPFS` / `SCEIRODB` / sin `@UTF`) | **`CIFRADO`** | **No** (se omite al importar) |

### Versiones `v1.00` vs `v1.01`, overlay `patch/PCSE00764/` y DLCs

- **`v1.00` base:** coloca el dump base en `/sdcard/PP4DAndroid/PCSE00764/`. Soporta hasta **25 DLCs** descifrados en `addcont/PCSE00764/`.
- **`v1.01` fusionado en `PCSE00764/`:** si reemplazas `PCSE00764/eboot.bin` por `v1.01`, **`PCSE00764/data/patch.cpk` (~481 MB)** pasa a ser obligatorio.
- **`v1.01` como overlay separado (recomendado):** conserva la base `v1.00` en `PCSE00764/` y coloca los archivos `v1.01` (`eboot.bin`, `data/patch.cpk`, `sce_sys/param.sfo`) en **`/sdcard/PP4DAndroid/patch/PCSE00764/`**. El port (`libp4d_v101.so`) y el verificador dan prioridad automática a `patch/PCSE00764/`.
- **DLCs exclusivos de `v1.01`:** 16 DLCs (p. ej. `ADDCONTDLCD00000`–`00007`, `00009`–`0000B`, `00012`–`00014`, `00016`, `DLCF00016`) requieren **`v1.01` + `data/patch.cpk`**. En `v1.00` el verificador avisa con `WARN`.
- **Desfase `param.sfo` vs `eboot.bin`:** `param.sfo v01.01` + `eboot.bin v1.00` genera `WARN` (mezcla inconsistente); `eboot.bin v1.01` en `patch/` sobre `param.sfo v01.00` base sí está permitido.

### Verificador 100% e Importador de carpeta (`IMPORTAR CARPETA` / `REVERIFICAR`)

- **3 estados claros por archivo:**
  - **`EN_CLARO` (`OK`):** cabecera, nombre de módulo `SceModuleInfo`, `e_entry`, cotas `PT_LOAD` y tamaño mínimo verificados.
  - **`CIFRADO` (rojo):** detecta contenedores PFS (`SCENGPFS`, `SCEIRODB`), SELF retail cifrados (`SCE\0` sin `ELF` en `hdr_len`), `.cpk` sin `@UTF` o magics `NoNpDrm/PFS`. Muestra guía paso a paso para preparar la copia propia en claro antes de re-importar.
  - **`AUSENTE` (rojo):** falta un archivo obligatorio (o falta permiso `MANAGE_EXTERNAL_STORAGE`).
  - **`WARN` (ámbar):** archivo **`EN_CLARO`** pero truncado, con versión/región incompatible (`e_entry` o `TITLE_ID != PCSE00764`), módulo incorrecto o desfase de versión (`param.sfo` / DLCs `v1.01`).
- **Qué valida exactamente el Asistente de Verificación (`VERIFICAR` / `REVERIFICAR`):**
  - `eboot.bin`: `ELF32`/`FSELF`, `e_type=0xFE04`, `e_machine=0x28`, `SceModuleInfo = xrd722_psp2_master`, `PT_LOAD` íntegros, `e_entry` + `PT_LOAD[0].filesz` (`v1.00` o `v1.01`).
  - `libc.suprx` (`SceLibc`), `libfios2.suprx` (`SceLibFios2`), `libgxm_es4.suprx.elf` (`SceGxm`) y `libgpu_es4.suprx.elf` (`SceGpuEs4User`).
  - `data.cpk` (`>= 1.80 GB`), `vita.cpk` (`>= 1.50 GB`) y `patch.cpk` (`>= 500 MB`, en `v1.01`): `CPK ` en `0x00` + `@UTF` en `0x10` + mínimo anti-truncado.
  - `TROPHY.TRP`: magic `DC A2 4D 00`, `00 00 00 2B` en `0x10` y `>= 3 MB`.
  - `param.sfo`: `\0PSF`, `TITLE_ID = PCSE00764`, `APP_VER = 01.00` o `01.01` y cruce con `eboot.bin`.
  - `sce_pfs/{files,unicv,icv}.db`: alerta si existen marcadores `SCENGPFS` / `SCEIRODB`.
  - `addcont/PCSE00764/`: cuenta cada DLC válido (`CPK+@UTF`), separa cifrados y detecta DLCs exclusivos de `v1.01`.
- **Importador de carpeta (`IMPORTAR CARPETA`):** escanea la carpeta elegida (`File` rápido o SAF `DocumentsContract`), enruta automáticamente `eboot.bin` `v1.01` / `patch/` a `patch/PCSE00764/`, **`ADDCONT*/*.cpk`** a `addcont/PCSE00764/` y módulos FW a `fw374/`. Valida las cabeceras **antes de copiar** y omite cualquier archivo `CIFRADO` (`SCENGPFS`, `SCEIRODB`, `SCE\0`, `.cpk` sin `@UTF`).
- **Archivos mal ubicados (`MOVER AUTO`):** si dejaste archivos en otra subcarpeta dentro de `/sdcard/PP4DAndroid/` (profundidad `<= 3`), el asistente ofrece **`MOVER AUTO`** para reubicarlos sin sobrescribir archivos ya válidos.

### Extraer firmware automáticamente (`PSVUPDAT.PUP`)

1. Abre la pestaña **`ARCHIVOS`** (o el **Asistente de instalación**).
2. Pulsa **`EXTRAER DESDE PSVUPDAT.PUP (AUTO)`**.
3. Selecciona tu archivo oficial **`PSVUPDAT.PUP`** o **`PSP2UPDAT.PUP`** retail (compatible con `FW 3.60–3.74`; **FW 3.74 oficial** recomendada).
4. El launcher extrae y verifica (`SHA-256`) `libgxm_es4.suprx.elf` y `libgpu_es4.suprx.elf` directamente en `/sdcard/PP4DAndroid/fw374/`.

### Respaldos y diagnóstico

- **Partidas (`savedata/`):** crea o restaura respaldos `.zip` (con protección zip-slip) desde **`ARCHIVOS`**.
- **Logs y diagnóstico:** revisa o exporta en `.zip` los archivos `pp4d_perf.log`, `pp4d_perf.prev.log` (respaldo automático con rotación a `2 MB`), `pp4d_crash.log` y `pp4d_diagnostics.txt`.

---

## 3. Recorrido por las 6 pestañas del launcher

### `JUGAR`
- Muestra el estado de verificación del juego y firmware (`LISTO` cuando todo está completo).
- Botón principal **`JUGAR AHORA`** para iniciar el proceso de juego (`:game`).
- Reproductor integrado (*SNOWFLAKES - NARASAKI Remix*) con control de **pausa / reproducir**.
- Accesos directos rápidos hacia configuración, controles, datos y registros.

### `AJUSTES` (6 subcategorías)
- **`GRÁFICOS`:** resolución interna (`1x` `960×544` / `2x` `1920×1088`), `Anisotropy` hasta `16x`, `FXAA 3.11`, `CAS Sharpen`, `Frames in Flight (1–3)`, `Present Mode` (`MAILBOX`/`FIFO`/`IMMEDIATE`), blending GXM y botón directo al **Glosario**.
- **`RENDIMIENTO`:** optimizaciones de ejecución, compilación asíncrona de shaders y **`Root Kernel Boost [EXPERIMENTAL]`** (opcional vía `su -c`, apagado por defecto; ajusta temporalmente `uclamp`/`schedutil`/`sconfig`/`kgsl min_freq` solo durante el juego y restaura los valores originales al pausar o salir).
- **`AUDIO`:** salida **AAudio**, tamaño de cola (`1–4` buffers; `2` buffers ≈ `64–68 ms` y `0` underruns) y ajuste fino de sincronización **A/V** (`-40` a `+40 ms`).
- **`MÉTRICAS`:** activar/desactivar la barra superior de métricas (`FPS`, `ms`, `CPU`, `GPU`, `RAM`, `°C`, `Audio ms/UR`), tamaño (`PEQ | MED | GRA`), preajustes de opacidad y deslizador manual (`0–100%`).
- **`SISTEMA`:** idioma (`AUTO | ES | EN`), tema visual, **`Estilo A` / `Estilo B`** de inicio, música de fondo del launcher, sonidos de interfaz y notificaciones de actualización.
- **`TRUCOS`:** opciones efímeras en RAM (`No-Fail`, `Hype al Máximo`, `Fever Garantizado`, `Good = Combo`, `Todo Perfect`, `Timing`, velocidad/visibilidad de notas, ocultar HUD y `Debug Menu [EXP]`). Las acciones de guardado (`+1M P$` y `Desbloquear Todo`) se aplican en menú desde **`Quick Menu → TRUCOS`** con backup `.zip` automático de `savedata/`.

### `MANDO`
- **Modo táctil:** `DUAL (RING)` (cambia solo al anillo de PS Vita en canción activa), `CLÁSICO`, `RING` u `OCULTO`.
- **Auto-ocultar HUD** al detectar un mando físico conectado.
- **Mandos físicos:** filtro anti-OEM, **remapeo de 12 botones**, preset **Nintendo `A↔B / X↔Y`** e **iconos dinámicos** (`AUTO | PS | XBOX | SWITCH`).

### `LOGROS`
- Lee los trofeos nativos directamente desde `TROPHY.TRP` (`NPWR09381_00`).
- Muestra progreso general y filtros rápidos: **`TODOS`**, **`DESBLOQUEADOS`**, **`BLOQUEADOS`** y **`RAROS`** (Platino/Oro).

### `ARCHIVOS`
- Organizado en 3 subsecciones: **`DATOS Y FW`** (verificador 100% `VERIFICAR` / `REVERIFICAR`, **`IMPORTAR CARPETA`**, importación individual, `ASISTENTE` y extractor automático de `PSVUPDAT.PUP`), **`MODS (.ZIP)`** (importación, activar/desactivar, prioridad FIFO y limpieza de caché `mods_merged.cpk`) y **`SAVES Y LOGS`** (backups `.zip` de `savedata/` y visor/exportador de logs).
- **Mods duales `v1.00 + v1.01` (`ModManager`):**
  - Un paquete `.zip` puede incluir **`files/`** (base `v1.00`) y **`files_v101/`** (archivos reconstruidos sobre `patch.cpk` `v1.01`, más `strings_eboot_v101.tsv` opcional), declarando `"game_versions": ["1.00", "1.01"]` en `mod.json`.
  - La caché (`mods_cache.sig`) se etiqueta como **`v3|v100|`** o **`v3|v101|`** y se reconstruye automáticamente si cambias de versión del juego.
  - En la tarjeta de cada mod se muestra el badge **`v1.00+v1.01`** o **`v1.00`**. Si activas un mod antiguo **solo-`v1.00`** mientras corres **`v1.01`**, el cargador **omite automáticamente** los 4 archivos sensibles de `patch.cpk` (`mainmenu/common.bin`, `mainmenu/custom.spr4`, `mainmenu/freedance.spr4`, `data/msg.bin`) y muestra un aviso amarillo para evitar fallos de texturas UI en personajes DLC y vestimentas.

### `INFO` (8 subcategorías)
- **`RESUMEN`**, **`P4: DANCING`**, **`ACTUALIZACIONES`** (comprobación en GitHub, notas **Markdown**, verificación `SHA-256` y firma oficial v2), **`ARQUITECTURA`**, **`DISPOSITIVO`**, **`CRÉDITOS`**, **`LEGAL Y LICENCIA`** y **`GLOSARIO`**.

---

## 4. Navegación del launcher con mando físico

| Botón | Acción en el launcher |
| :--- | :--- |
| **`L1` / `R1`** | Cambia entre las 6 pestañas principales |
| **`L2` / `R2`** | Cambia subcategoría en `AJUSTES` / `INFO` o filtro en `LOGROS` |
| **`D-Pad` / Stick izquierdo** | Mueve el foco entre botones y tarjetas |
| **Stick derecho** | Desplaza verticalmente la lista actual |
| **`A` / `✕` / `Enter`** | Acepta o alterna la opción seleccionada |
| **`B` / `○`** | Cierra el modal activo o regresa a `JUGAR` |
| **`START`** | Lanza el juego directamente |

---

## 5. Controles y menús durante la partida

### Menú Atrás (`Back Dock`)
- Pulsa **Atrás** en Android para abrir la barra inferior con: **Reanudar**, acceso al **Menú Rápido** y **`SALIR AL LAUNCHER`** (con confirmación *"¿Estás seguro?"*).

### Menú Rápido (`Quick Menu`)
- **`AJUSTES`:** cambios rápidos en vivo sin salir de la partida.
- **`MANDO`:** cambia el modo táctil al vuelo (`DUAL (RING)`, `CLÁSICO`, `RING`, `OCULTO`) y permite ocultar incluso el botón flotante de HUD.
- **`PERF`:** activa o desactiva la barra de métricas al instante.
- **`TRUCOS`:** activa o desactiva los trucos efímeros durante la canción y permite aplicar **`+1M P$`** o **`Desbloquear Todo`** en el menú principal con backup `.zip` automático.

### Editor HUD en vivo (`✎`)
1. Pulsa el icono **`✎`** en pantalla para entrar en modo edición.
2. Arrastra o escala (`65%–160%`) los botones **`SCR`**, las 6 dianas **Ring** o los grupos **Classic** (`D-PAD`, `FACE`, `L/R`, `SEL/STA`, sticks).
3. Pulsa **`✎`** / guardar para persistir las coordenadas normalizadas en `pp4d.ini` (compatibles con distintas resoluciones y relaciones de aspecto).
4. Cuando las métricas están activas, los botones **`✎`/`✕`** se reubican solos para no tapar la barra y vuelven al centro superior al desactivarlas.

---

## 6. Recomendaciones de estabilidad y rendimiento

### Perfil estable recomendado (sin root)

- **Gráficos:** inicia en **`1x` (`960×544`)** para priorizar fluidez en canciones 3D pesadas (usa **`2x`** solo en SoCs con buen margen térmico). Mantén activada la **compilación asíncrona de shaders** y no borres **`shader_cache/recipes.txt`**: la primera pasada de cada canción compila shaders nuevos y a partir de la segunda corre mucho más fluida.
- **Presentación y cola de cuadros:** usa `Present Mode` en **`MAILBOX`** (o **`FIFO`** para menor calor y consumo de batería) y **`Frames in Flight`** en **`2`**.
- **Audio y sincronización de ritmo:** mantén **AAudio en `2` buffers** (`≈ 64–68 ms`, `0` underruns). Sube a `3` buffers solo si notas cortes en equipos modestos y calibra **A/V (`-40` a `+40 ms`)** si juegas con audio Bluetooth.
- **Métricas y temperatura:** deja las **métricas en `OFF`** durante sesiones normales (`0` carga extra) y actívalas desde **`Quick Menu → PERF`** solo para pruebas. Evita jugar mientras cargas el teléfono y cierra apps pesadas en segundo plano para reducir el *thermal throttling*.

### `Root Kernel Boost [EXPERIMENTAL]` (solo dispositivos con root)

- **Ubicación:** **`AJUSTES → RENDIMIENTO`** (apagado por defecto, 100% opcional).
- **Qué hace:** mediante `su -c`, aplica ajustes temporales de kernel (`uclamp`, `schedutil`, `sconfig` y `kgsl min_freq` en GPUs Adreno) únicamente mientras la partida está activa para evitar caídas bruscas de frecuencia en canciones exigentes.
- **Reversibilidad:** restaura automáticamente los valores originales al pausar o salir al launcher (`onPause` / `exitToLauncher`).
- **Advertencia:** es una función **EXPERIMENTAL**; puede aumentar la temperatura y el consumo de batería, y su efecto varía según el SoC y el kernel. Desactívala si notas calentamiento excesivo o inestabilidad.

---

## 7. Solución detallada de problemas

| Síntoma / Etiqueta | Causa exacta | Solución |
| :--- | :--- | :--- |
| **`CIFRADO: SCENGPFS / SCEIRODB`** | La carpeta proviene de un dump PFS/NoNpDrm sin abrir (`sce_pfs/files.db`, `unicv.db`, `icv.db`). | Exporta tu propia copia legal en claro (p. ej. **VitaShell → *Open decrypted***), re-importa con **`IMPORTAR CARPETA`** y pulsa **`REVERIFICAR`**. |
| **`CIFRADO: SCE\0 SELF`** | Binario (`eboot.bin` o `*.suprx`) cifrado como SELF retail — típico de **`Vita3K`**. | Sustituye `eboot.bin`, `libc.suprx` y `libfios2.suprx` por copias `ELF32`/`FSELF` en claro (VitaShell *Open decrypted*). |
| **`CIFRADO: CPK sin @UTF`** / `NoNpDrm/PFS` | Archivo `.cpk` o DLC aún cifrado o corrupto (sin `@UTF` en `0x10`). | Re-exporta ese `.cpk` o DLC en claro desde tu copia original y pulsa **`REVERIFICAR`**. |
| **`WARN: versión/región incompatible`** | `eboot.bin` (`e_entry` / `load0`) o `param.sfo` no corresponde a **`PCSE00764` US `v1.00`/`v1.01`** (p. ej. EU/JP). | Usa exclusivamente **`PCSE00764` US `v1.00` o `v1.01`**. Incluye el `sha` mostrado en el asistente si reportas una variante. |
| **`WARN: desfase param.sfo v01.01 + eboot v1.00`** | Mezcla de `param.sfo` del update con `eboot.bin` base `v1.00`. | Usa `eboot.bin v1.00` con `param.sfo v01.00`, o completa el overlay `v1.01` (`eboot.bin` + `data/patch.cpk`) en `patch/PCSE00764/`. |
| **`WARN: archivo truncado`** | Copia incompleta (`PT_LOAD` fuera de límites, `data.cpk < 1.80 GB`, `vita.cpk < 1.50 GB`, `patch.cpk < 500 MB`, `TROPHY.TRP < 3 MB`). | Vuelve a copiar el archivo afectado verificando espacio libre en `/sdcard/PP4DAndroid/`. |
| **`WARN: DLCs requieren v1.01`** | Hay DLCs de los 16 exclusivos de `v1.01` sobre una instalación base `v1.00`. | Añade el overlay `v1.01` (`eboot.bin` + `data/patch.cpk`) en `patch/PCSE00764/` para habilitar los 41 DLCs. |
| **Archivos mal ubicados** | Hay archivos duplicados o fuera de ruta dentro de `/sdcard/PP4DAndroid/` (p. ej. en una subcarpeta temporal). | Pulsa **`MOVER AUTO`** en el Asistente de Verificación o elimina las copias sobrantes. |
| **Texturas UI rotas en personajes DLC o vestimenta** | Un mod `.zip` solo-`v1.00` está sobrescribiendo `common.bin`, `custom.spr4`, `freedance.spr4` o `msg.bin` bajo `v1.01`. | Actualiza el mod a una versión con **`files_v101/`** (badge `v1.00+v1.01`) o desactívalo en **`ARCHIVOS → MODS (.ZIP)`** y pulsa **`LIMPIAR CACHÉ`**. |
| **Faltan archivos / no habilita `JUGAR`** | Algún archivo obligatorio o permiso está en `AUSENTE` o `CIFRADO`. | Abre **`ARCHIVOS → VERIFICAR`**, sigue **`SOLUCIONES GUIADAS`** y confirma **`100% VERIFICADO`**. |
| **Audio adelantado o atrasado respecto al ritmo** | Latencia de salida o Bluetooth. | Ajusta **A/V** (`-40` a `+40 ms`) en **`AJUSTES → AUDIO`**. Para estabilidad sin cortes usa `2` buffers (`3` si hay underruns). |
| **Tirones la primera vez en una canción** | Compilación inicial de shaders nuevos. | Es normal en la primera pasada; conserva **`shader_cache/recipes.txt`** para evitar recompilaciones. |
| **Cierre inesperado o fallo visual** | Crash nativo/Java o incompatibilidad de driver. | Abre **`ARCHIVOS → SAVES Y LOGS → EXPORTAR (.ZIP)`** (`pp4d_perf.log`, `pp4d_perf.prev.log`, `pp4d_crash.log`, `pp4d_crash.prev.log`, `pp4d_diagnostics.txt`, `pp4d.ini`) y adjúntalo al issue en GitHub. |
