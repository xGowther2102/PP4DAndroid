package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Filterable technical glossary for PP4DAndroid graphics, performance, input and audio settings.
 */
final class GraphicsGlossary {
    static final class Term {
        final int cat; // 1=GFX, 2=PERF, 3=PAD, 4=AUDIO
        final String titleEs, titleEn;
        final String descEs, descEn;

        Term(int cat, String titleEs, String titleEn, String descEs, String descEn) {
            this.cat = cat;
            this.titleEs = titleEs;
            this.titleEn = titleEn;
            this.descEs = descEs;
            this.descEn = descEn;
        }
    }

    static final Term[] TERMS = new Term[] {
        new Term(1, "Escala de renderizado (1x / 2x)", "Render Scale (1x / 2x)",
            "1x mantiene la resoluci\u00F3n nativa de PS Vita (960\u00D7544) con el m\u00E1ximo rendimiento. 2x (1920\u00D71088) multiplica por 4 los p\u00EDxeles: gran nitidez, mayor consumo de GPU y temperatura.",
            "1x renders at native PS Vita resolution (960\u00D7544) for peak FPS. 2x (1920\u00D71088) renders 4x pixels for crisp edges at higher GPU/thermal cost."),
        new Term(1, "Relaci\u00F3n de aspecto (FIT / STRETCH / FILL)", "Aspect Ratio (FIT / STRETCH / FILL)",
            "FIT respeta 16:9 exacto sin deformar (recomendado para Dual Ring). STRETCH estira al ancho total. FILL recorta bordes para llenar pantallas 20:9.",
            "FIT preserves exact 16:9 (recommended for Dual Ring). STRETCH fills width. FILL crops edges to fill 20:9 panels."),
        new Term(1, "FXAA 3.11 & CAS Sharpen", "FXAA 3.11 & CAS Sharpen",
            "Suavizado de bordes y nitidez aplicados sobre la resoluci\u00F3n final. En Android vienen OFF por defecto porque consumen fill-rate en GPUs m\u00F3viles.",
            "Post-processing antialiasing and sharpening at full output size. Default OFF on Android to avoid mobile fill-rate drops."),
        new Term(1, "Filtrado anisotr\u00F3pico (1x–16x)", "Anisotropic Filtering (1x–16x)",
            "Mejora la claridad del suelo y escenarios vistos en \u00E1ngulo oblicuo. En Android 4x ofrece excelente nitidez casi sin impacto en FPS.",
            "Sharpens angled floor/stage textures. 4x gives crisp detail on mobile GPUs with virtually zero FPS loss."),
        new Term(1, "FB Fetch Blit (COPY / BLIT)", "FB Fetch Blit (COPY / BLIT)",
            "Define c\u00F3mo se resuelve el blending programable de GXM sobre Vulkan. COPY evita artefactos y suele rendir mejor en Adreno.",
            "Controls how GXM programmable framebuffer blending resolves in Vulkan. COPY avoids artifacts and runs faster on Adreno."),
        new Term(1, "Decodificar BC en CPU (GPU No BC)", "CPU BC Fallback (GPU No BC)",
            "Solo activa ON si tu GPU m\u00F3vil no soporta texturas comprimidas BC1/BC2/BC3 por hardware (algunas Mali/PowerVR antiguas). En Adreno d\u00E9jalo en OFF.",
            "Enable ON only if your mobile GPU lacks hardware BC1/BC2/BC3 texture support. Leave OFF on Adreno."),
        new Term(2, "FPS Objetivo (30 / 60)", "Target FPS (30 / 60)",
            "P4D corre originalmente a 30 FPS en PS Vita. 60 FPS duplica la fluidez en canciones 3D y men\u00FAs; si tu equipo se calienta, baja a 30 FPS.",
            "P4D targets 30 FPS on PS Vita. 60 FPS doubles smoothness in 3D songs and menus; drop to 30 FPS to reduce heat/battery."),
        new Term(2, "Auto FMV 30 FPS", "Auto FMV 30 FPS",
            "Baja autom\u00E1ticamente a 30 FPS durante videos H.264 para mantener sincron\u00EDa exacta de audio y evitar frames duplicados.",
            "Automatically drops to 30 FPS during H.264 FMVs to keep exact A/V sync and avoid redundant frames."),
        new Term(2, "Frames in Flight (1 / 2 / 3)", "Frames in Flight (1 / 2 / 3)",
            "Cu\u00E1ntos fotogramas puede preparar la CPU por delante de la GPU. 1 = m\u00EDnima latencia pero m\u00E1s riesgo de ca\u00EDdas. 2 = equilibrio ideal. 3 = m\u00E1s suave pero mayor latencia.",
            "How many frames CPU can queue ahead of GPU. 1 = lowest latency, 2 = best balance, 3 = smoother throughput with extra latency."),
        new Term(2, "Present Mode (MAILBOX / FIFO / IMMEDIATE)", "Present Mode (MAILBOX / FIFO / IMMEDIATE)",
            "MAILBOX descarta frames viejos sin tearing ni bloqueo (ideal 60/120 Hz). FIFO usa V-Sync estricto (puede frenar a 30 si bajan FPS). IMMEDIATE reduce latencia pero puede cortar imagen.",
            "MAILBOX replaces stale queued frames with low latency and no tearing. FIFO enforces strict V-Sync. IMMEDIATE minimizes latency with possible tearing."),
        new Term(2, "Compilaci\u00F3n Async de Shaders & Cach\u00E9", "Async Shader Build & Cache",
            "Compila shaders GXM/USSE a SPIR-V en hilos secundarios y los guarda en /sdcard/PP4DAndroid/shader_cache/recipes.txt para eliminar tirones tras la primera vez.",
            "Compiles GXM/USSE shaders to SPIR-V on worker threads and persists recipes in shader_cache/recipes.txt to eliminate repeat hitches."),
        new Term(2, "Root Kernel Boost [EXPERIMENTAL]", "Root Kernel Boost [EXPERIMENTAL]",
            "Ajuste opcional con root (su), apagado por defecto. Solo mientras juegas eleva uclamp/schedtune, acelera schedutil (cpu4/cpu7), activa perfil t\u00E9rmico sconfig=9 y fija min_freq GPU Adreno (490 MHz si existe). Restaura autom\u00E1ticamente todos los valores originales al pausar o salir.",
            "Optional root (su) boost, OFF by default. Only while playing tunes uclamp/schedtune, schedutil (cpu4/cpu7), thermal sconfig=9 and Adreno GPU min_freq (490 MHz if available). Restores every original value on pause or exit."),
        new Term(2, "Logs y Diagn\u00F3sticos (.log / .prev / crash)", "Logs & Diagnostics (.log / .prev / crash)",
            "Cada arranque rota pp4d_perf.log a pp4d_perf.prev.log (tope 2 MB) y guarda cabecera de dispositivo, pp4d.ini, Vulkan, VFS, Root Boost, trofeos, errores y hitches. Los crashes Java/nativos se guardan en pp4d_crash.log y todo se exporta en .ZIP desde ARCHIVOS.",
            "Every boot rotates pp4d_perf.log to pp4d_perf.prev.log (2 MB cap) and records device info, pp4d.ini, Vulkan, VFS, Root Boost, trophies, errors and hitches. Java/native crashes go to pp4d_crash.log; export everything as .ZIP in FILES."),
        new Term(2, "Hitch Log (pp4d_perf.log)", "Hitch Log (pp4d_perf.log)",
            "Registra en /sdcard/PP4DAndroid/pp4d_perf.log cada frame que tarde m\u00E1s de N milisegundos (tope 2 MB). \u00DAsalo junto con pp4d_perf.prev.log para diagnosticar bajones.",
            "Logs frames exceeding N ms into /sdcard/PP4DAndroid/pp4d_perf.log (capped at 2 MB). Use with pp4d_perf.prev.log for hitch diagnostics."),
        new Term(2, "VFS Directo (app0: / savedata0: / addcont0:)", "Direct VFS (app0: / savedata0: / addcont0:)",
            "Mapea las rutas internas de PS Vita directo a carpetas en /sdcard/PP4DAndroid/ sin empaquetar ni duplicar los 3.3 GB de CPKs.",
            "Maps PS Vita paths straight onto /sdcard/PP4DAndroid/ folders without duplicating or repacking the 3.3 GB CPKs."),
        new Term(3, "Control Dual Auto (Ring 960\u00D7544)", "Dual Auto Control (960\u00D7544 Ring)",
            "Lee el estado real de DanceProcess en memoria: muestra el anillo exacto de PS Vita en canciones activas y el mando cl\u00E1sico en men\u00FAs/pausa.",
            "Reads DanceProcess directly from game memory: shows the exact Vita ring during active songs and classic gamepad in menus/pause."),
        new Term(3, "Stick Deadzone & Ring Slop", "Stick Deadzone & Ring Slop",
            "Deadzone elimina drift en sticks f\u00EDsicos (0–30%). Ring Slop ampl\u00EDa el margen t\u00E1ctil de los 6 botones del anillo (1.05\u00D7–1.35\u00D7).",
            "Deadzone suppresses physical stick drift (0–30%). Ring Slop expands touch hitbox tolerance around the 6 ring targets (1.05\u00D7–1.35\u00D7)."),
        new Term(2, "M\u00E9tricas HUD en vivo (estilo PDG3)", "Live HUD Metrics (PDG3 style)",
            "Muestra FPS (verde/ambar/rojo), frametime ms, CPU MHz/%, GPU MHz/%, RAM, temperatura \u00B0C y cola de audio/UR. Se puede ajustar o apagar por completo en gameplay desde Men\u00FA R\u00E1pido \u2192 PERF; los botones del HUD se recolocan solos para no estorbar.",
            "Shows colored FPS, frametime ms, CPU MHz/%, GPU MHz/%, RAM, \u00B0C temp and audio queue/UR. Toggle each metric or turn OFF live from Quick Menu \u2192 PERF; HUD utility buttons auto-shift around it."),
        new Term(3, "Editor t\u00E1ctil en vivo (\u270E)", "Live Touch Layout Editor (\u270E)",
            "Pulsa el icono \u270E del HUD (o Men\u00FA R\u00E1pido \u2192 MANDO \u2192 Editar layout) para arrastrar y redimensionar (65%\u2013160%) los botones SCR (palancas duales), el anillo 960\u00D7544 y los grupos CLASSIC (D-Pad, Face, L/R, SEL/STA, Sticks).",
            "Tap the \u270E HUD button (or Quick Menu \u2192 PAD \u2192 Edit Layout) to drag and resize (65%\u2013160%) dual SCR buttons, 960\u00D7544 Ring targets, and Classic clusters (D-Pad, Face, L/R, SEL/STA, Sticks)."),
        new Term(3, "Auto-ocultar HUD & Bot\u00F3n \u2715", "HUD Auto-Hide & \u2715 Quick-Hide",
            "Al conectar un mando f\u00EDsico se oculta el HUD t\u00E1ctil autom\u00E1ticamente. El bot\u00F3n \u2715 junto a PAD: oculta incluso la p\u00EDldora sin cambiar tu modo guardado.",
            "Connecting a physical gamepad auto-hides touch controls. The \u2715 pill hides even the PAD: bar without overwriting your saved mode."),
        new Term(4, "Buffers AAudio & Ajuste A/V", "AAudio Buffers & A/V Trim",
            "2 buffers equilibran latencia (~66 ms) y 0 cortes (underruns). Ajuste A/V compensa latencia de auriculares Bluetooth.",
            "2 buffers balance latency (~66 ms) and 0 underruns. A/V Trim compensates Bluetooth headset delay.")
    };

    private GraphicsGlossary() {}

    static String categoryTitle(int cat, boolean es) {
        switch (cat) {
            case 1: return es ? "GLOSARIO \u00B7 GR\u00C1FICOS" : "GLOSSARY \u00B7 GRAPHICS";
            case 2: return es ? "GLOSARIO \u00B7 RENDIMIENTO" : "GLOSSARY \u00B7 PERFORMANCE";
            case 3: return es ? "GLOSARIO \u00B7 MANDO" : "GLOSSARY \u00B7 CONTROLS";
            case 4: return es ? "GLOSARIO \u00B7 AUDIO" : "GLOSSARY \u00B7 AUDIO";
            default: return es ? "GLOSARIO T\u00C9CNICO" : "TECHNICAL GLOSSARY";
        }
    }

    static void populate(Context ctx, LinearLayout parent, PersonaTheme th, boolean es, int catFilter) {
        for (Term tm : TERMS) {
            if (catFilter != 0 && tm.cat != catFilter) continue;
            int col = tm.cat == 1 ? th.accent2 : (tm.cat == 2 ? th.accent : (tm.cat == 3 ? th.ok : th.ivory));
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(th.topAccentBox(ctx, th.panelAlt, col));
            card.setPadding(PersonaTheme.dp(ctx, 12), PersonaTheme.dp(ctx, 9),
                PersonaTheme.dp(ctx, 12), PersonaTheme.dp(ctx, 9));

            TextView title = new TextView(ctx);
            title.setText(es ? tm.titleEs : tm.titleEn);
            title.setTextColor(th.ivory);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
            title.setTypeface(PersonaTheme.fontBold(ctx));
            card.addView(title);

            TextView body = new TextView(ctx);
            body.setText(es ? tm.descEs : tm.descEn);
            body.setTextColor(th.textMuted);
            body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
            body.setTypeface(PersonaTheme.fontRegular(ctx));
            body.setLineSpacing(PersonaTheme.dp(ctx, 1), 1.08f);
            body.setPadding(0, PersonaTheme.dp(ctx, 3), 0, 0);
            card.addView(body);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = PersonaTheme.dp(ctx, 6);
            parent.addView(card, lp);
        }
    }
}
