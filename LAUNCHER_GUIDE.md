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
│   ├── eboot.bin
│   ├── data/
│   │   ├── data.cpk
│   │   └── vita.cpk
│   └── sce_sys/
│       ├── param.sfo
│       └── trophy/NPWR09381_00/TROPHY.TRP
└── fw374/
    ├── libgxm_es4.suprx.elf
    └── libgpu_es4.suprx.elf
```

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
- Organizado en 3 subsecciones: **`DATOS Y FW`** (verificación individual de archivos obligatorios, importación y extractor automático de `PSVUPDAT.PUP`), **`MODS (.ZIP)`** (importación, activar/desactivar, prioridad FIFO y limpieza de caché `mods_merged.cpk`) y **`SAVES Y LOGS`** (backups `.zip` de `savedata/` y visor/exportador de logs).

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

## 7. Solución rápida de problemas

- **Faltan archivos / no habilita `JUGAR`:** revisa **`ARCHIVOS`**; confirma que todos los archivos de `PCSE00764/` y `fw374/` estén en verde (ninguno es opcional).
- **Audio adelantado o atrasado respecto al ritmo:** ajusta el valor **A/V** (`-40` a `+40 ms`) en **`AJUSTES → AUDIO`**. Para estabilidad sin cortes usa `2` buffers.
- **Tirones la primera vez en una canción:** ocurre al compilar shaders nuevos; el caché `shader_cache/recipes.txt` los reutiliza en ejecuciones siguientes.
- **Cierre o fallo visual:** abre **`ARCHIVOS`**, exporta los logs en `.zip` (`pp4d_perf.log`, `pp4d_perf.prev.log`, `pp4d_crash.log`, `pp4d_diagnostics.txt`) y adjúntalos al reportar un issue en GitHub.
