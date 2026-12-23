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
        final int cat; // 1=GFX, 2=PERF, 3=PAD, 4=AUDIO, 5=CHEATS/MODS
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
            "Qu\u00E9 hace: cambia la nitidez del juego. 1x usa la resoluci\u00F3n original de PS Vita (960\u00D7544) y da los mejores FPS. 2x (1920\u00D71088) dibuja 4 veces m\u00E1s p\u00EDxeles para bordes muy finos.\nCu\u00E1ndo usarlo: deja 1x para jugar fluido y fr\u00EDo; prueba 2x solo si tu cel es potente y no baja de 60 FPS.",
            "What it does: adjusts sharpness. 1x matches native PS Vita (960\u00D7544) for peak FPS; 2x (1920\u00D71088) renders 4x pixels for crisp edges.\nWhen to use: keep 1x for smooth/cool play; try 2x only on high-end devices with thermal headroom."),
        new Term(1, "Relaci\u00F3n de aspecto (FIT / STRETCH / FILL)", "Aspect Ratio (FIT / STRETCH / FILL)",
            "Qu\u00E1 hace: decide c\u00F3mo se acomoda la imagen en la pantalla de tu cel. FIT mantiene el 16:9 original con franjas limpias; STRETCH estira la imagen; FILL la agranda recortando bordes.\nCu\u00E1ndo usarlo: usa FIT siempre que juegues con Dual Ring para que las dianas caigan exactas.",
            "What it does: controls how 16:9 fits your screen. FIT keeps true proportions; STRETCH widens; FILL zooms and crops edges.\nWhen to use: keep FIT when using Dual Ring so touch targets stay aligned."),
        new Term(1, "Suavizado de bordes (FXAA 3.11) y Nitidez (CAS)", "Edge Smoothing (FXAA 3.11) & Sharpen (CAS)",
            "Qu\u00E9 hace: FXAA suaviza bordes dentados y CAS Sharpen resalta detalles finos al final de cada fotograma (post-procesado Vulkan).\nCu\u00E1ndo usarlo: d\u00E9jalos en OFF para m\u00E1ximo rendimiento; act\u00EDvalos solo si te sobran FPS y notas bordes muy marcados.",
            "What it does: FXAA smooths jagged edges and CAS adds sharpness as final Vulkan post-processing.\nWhen to use: leave OFF for best FPS; enable only if you have GPU headroom."),
        new Term(1, "Filtrado anisotr\u00F3pico (1x\u201316x)", "Anisotropic Filtering (1x\u201316x)",
            "Qu\u00E9 hace: evita que el suelo y el escenario se vean borrosos a lo lejos o en diagonal.\nCu\u00E1ndo usarlo: 4x es el punto ideal en celular (gran mejora visual casi sin costo). Sube a 8x/16x si tu GPU va sobrada.",
            "What it does: keeps floors and stage textures sharp at steep viewing angles.\nWhen to use: 4x is the mobile sweet spot; raise to 8x/16x on stronger GPUs."),
        new Term(1, "M\u00E9todo de mezcla gr\u00E1fica (FB Fetch Blit)", "Framebuffer Resolve (FB Fetch Blit)",
            "Qu\u00E9 hace: define c\u00F3mo se copian los efectos de luz y transparencia de PS Vita a Vulkan (COPY vs BLIT).\nCu\u00E1ndo usarlo: deja COPY (recomendado en Snapdragon/Adreno). Cambia a BLIT solo si ves parpadeos o texturas raras en otra GPU.",
            "What it does: picks how PS Vita blending effects resolve in Vulkan (COPY vs BLIT).\nWhen to use: keep COPY (best on Adreno). Try BLIT only if you see visual glitches on another GPU."),
        new Term(1, "Decodificar texturas BC en CPU (GPU No BC)", "CPU BC Texture Fallback (GPU No BC)",
            "Qu\u00E9 hace: descomprime texturas del juego (BC1/BC2/BC3) usando la CPU si tu chip gr\u00E1fico no las soporta de f\u00E1brica.\nCu\u00E1ndo usarlo: d\u00E9jalo en OFF en Snapdragon/Adreno modernos. Act\u00EDvalo en ON solo si ves texturas negras o corruptas en GPUs antiguas.",
            "What it does: decodes compressed textures (BC1/BC2/BC3) on the CPU when hardware support is missing.\nWhen to use: keep OFF on modern Adreno GPUs. Enable only if textures look black or garbled."),
        new Term(2, "FPS objetivo (30 / 60)", "Target FPS (30 / 60)",
            "Qu\u00E9 hace: marca el l\u00EDmite de fluidez (fotogramas por segundo). El juego original corre a 30 FPS en PS Vita; 60 FPS duplica la suavidad.\nCu\u00E1ndo usarlo: 60 FPS si tu cel aguanta; baja a 30 FPS si notas calor, gasto alto de bater\u00EDa o bajones constantes.",
            "What it does: sets the framerate cap. PS Vita runs at 30 FPS; 60 FPS doubles smoothness.\nWhen to use: use 60 FPS on capable devices; drop to 30 FPS to cut heat and battery drain."),
        new Term(2, "Auto 30 FPS en videos (FMVs)", "Auto 30 FPS for Cutscenes (FMVs)",
            "Qu\u00E9 hace: baja temporalmente a 30 FPS durante cinem\u00E1ticas de video (H.264 / AMediaCodec) y vuelve a 60 al terminar.\nCu\u00E1ndo usarlo: d\u00E9jalo siempre en ON para evitar videos trabados o audio desfasado.",
            "What it does: temporarily drops to 30 FPS during H.264 video cutscenes, then returns to 60.\nWhen to use: keep ON for smooth playback and exact audio sync."),
        new Term(2, "Frames en espera (Frames in Flight 1\u20133)", "Frames in Flight (1\u20133)",
            "Qu\u00E9 hace: cu\u00E1ntos fotogramas adelanta el procesador antes de que la GPU los dibuje en pantalla.\nCu\u00E1ndo usarlo: 2 es el equilibrio ideal. Usa 1 si buscas respuesta m\u00E1s r\u00E1pida o 3 si hay peque\u00F1os tirones.",
            "What it does: how many frames the CPU prepares ahead of the GPU.\nWhen to use: 2 is best balanced. Try 1 for lower latency or 3 to smooth minor stutters."),
        new Term(2, "Sincron\u00EDa de pantalla (Present Mode)", "Present Mode (MAILBOX / FIFO / IMMEDIATE)",
            "Qu\u00E9 hace: controla c\u00F3mo se entrega cada imagen a la pantalla Vulkan.\nCu\u00E1ndo usarlo: MAILBOX = fluido y sin cortes (ideal). FIFO = V-Sync cl\u00E1sico (m\u00E1s estable/fresco, pero puede bajar a 30). IMMEDIATE = m\u00EDnima latencia, puede partir la imagen (tearing).",
            "What it does: controls how Vulkan submits frames to the display.\nWhen to use: MAILBOX = smooth, no tearing (recommended). FIFO = strict V-Sync (cooler). IMMEDIATE = lowest latency, may tear."),
        new Term(2, "Compilaci\u00F3n de shaders en segundo plano y cach\u00E9", "Async Shader Build & Cache",
            "Qu\u00E9 hace: prepara los efectos visuales (shaders SPIR-V) en hilos aparte y los guarda en /sdcard/PP4DAndroid/shader_cache/recipes.txt.\nCu\u00E1ndo usarlo: d\u00E9jalo en ON; la primera vez que ves un escenario puede tardar un segundo extra, pero despu\u00E9s ya no dar\u00E1 tirones.",
            "What it does: compiles SPIR-V shaders on background threads and saves them in shader_cache/recipes.txt.\nWhen to use: keep ON; after a stage loads once, future runs avoid repeat stutters."),
        new Term(2, "Root Kernel Boost [EXPERIMENTAL]", "Root Kernel Boost [EXPERIMENTAL]",
            "Qu\u00E9 hace: funci\u00F3n avanzada para equipos con root (su). Solo mientras juegas sube temporalmente los relojes/perfil de CPU, GPU Adreno y t\u00E9rmico; al pausar o salir restaura todo a como estaba.\nCu\u00E1ndo usarlo: apagado por defecto. Pru\u00E9balo solo si tienes root y quieres exprimir FPS extra (puede calentar m\u00E1s el equipo).",
            "What it does: optional root (su) tuner. Only while playing raises CPU/Adreno GPU clocks and thermal profile, then restores original values on pause/exit.\nWhen to use: OFF by default. Use only if rooted and seeking extra FPS (increases heat)."),
        new Term(2, "Logs y diagn\u00F3sticos (.log / .prev / crash)", "Logs & Diagnostics (.log / .prev / crash)",
            "Qu\u00E9 hace: guarda el historial de cada sesi\u00F3n en pp4d_perf.log (respalda la anterior en pp4d_perf.prev.log, tope 2 MB) y cualquier cierre inesperado en pp4d_crash.log.\nCu\u00E1ndo usarlo: cuando reportes un error o baj\u00F3n, exporta el paquete .ZIP desde ARCHIVOS \u2192 SAVES Y LOGS.",
            "What it does: records each session in pp4d_perf.log (previous kept as pp4d_perf.prev.log, 2 MB cap) and crashes in pp4d_crash.log.\nWhen to use: export the .ZIP bundle from FILES \u2192 SAVES & LOGS when reporting bugs."),
        new Term(2, "Registro de tirones (Hitch Log)", "Hitch Log (pp4d_perf.log)",
            "Qu\u00E9 hace: anota en pp4d_perf.log cada fotograma que tarda m\u00E1s de los milisegundos que elijas (ej. 45 ms).\nCu\u00E1ndo usarlo: \u00FAsalo si sientes trabones para saber cu\u00E1ndo y por qu\u00E9 ocurrieron; pon OFF si no est\u00E1s depurando.",
            "What it does: writes frames slower than your threshold (e.g. 45 ms) to pp4d_perf.log.\nWhen to use: helpful when tracking stutters; turn OFF if you don't need logs."),
        new Term(2, "M\u00E9tricas en pantalla (HUD de rendimiento)", "On-Screen Metrics (HUD)",
            "Qu\u00E9 hace: muestra arriba los FPS (verde = bien, \u00E1mbar = medio, rojo = bajo), tiempo por cuadro (ms), CPU, GPU, RAM, temperatura y estado del audio/UR.\nCu\u00E1ndo usarlo: act\u00EDvalo al probar ajustes; d\u00E9jalo en OFF en partidas normales para cero distracciones y cero carga extra. Puedes apagarlo al vuelo en Quick Menu \u2192 PERF.",
            "What it does: shows live FPS, frametime (ms), CPU, GPU, RAM, temp and audio queue/underruns.\nWhen to use: turn ON while tuning settings; OFF for normal play. Toggle live in Quick Menu \u2192 PERF."),
        new Term(2, "Lectura directa de archivos (VFS)", "Direct File Mounting (VFS)",
            "Qu\u00E9 hace: lee eboot.bin, data.cpk, partidas y DLCs directo desde /sdcard/PP4DAndroid/ sin copiar ni descomprimir los 3+ GB del juego.\nCu\u00E1ndo usarlo: funciona solo; solo aseg\u00FArate de mantener intacta la estructura de carpetas mostrada en ARCHIVOS.",
            "What it does: streams eboot.bin, data.cpk, saves and DLC straight from /sdcard/PP4DAndroid/ without duplicating 3+ GB.\nWhen to use: automatic; just keep the folder layout verified in FILES."),
        new Term(3, "Control Dual Ring autom\u00E1tico (960\u00D7544)", "Dual Ring Auto Control (960\u00D7544)",
            "Qu\u00E9 hace: cambia solo entre el mando cl\u00E1sico (en men\u00FAs y pausa) y el anillo t\u00E1ctil exacto de PS Vita (mientras suena la canci\u00F3n).\nCu\u00E1ndo usarlo: ideal si juegas en pantalla t\u00E1ctil. Si prefieres solo un estilo, elige CL\u00C1SICO o RING en MANDO.",
            "What it does: switches automatically between classic buttons (menus/pause) and exact PS Vita ring targets (during songs).\nWhen to use: best for touch play. Pick CLASSIC or RING in PAD to lock one style."),
        new Term(3, "Zona muerta (Deadzone) y Margen del anillo (Ring Slop)", "Stick Deadzone & Ring Slop",
            "Qu\u00E9 hace: Deadzone ignora peque\u00F1os movimientos fantasma (drift) del stick f\u00EDsico (0\u201330%). Ring Slop agranda el \u00E1rea t\u00E1ctil invisible alrededor de cada bot\u00F3n del anillo (1.05\u00D7\u20131.35\u00D7).\nCu\u00E1ndo usarlo: sube Deadzone si el cursor se mueve solo; sube Ring Slop si se te escapan notas por tocar un poco al lado.",
            "What it does: Deadzone filters stick drift (0\u201330%). Ring Slop widens touch hitboxes around the 6 ring targets (1.05\u00D7\u20131.35\u00D7).\nWhen to use: raise Deadzone for drifting sticks; raise Ring Slop for more forgiving taps."),
        new Term(3, "Editor t\u00E1ctil en vivo (\u270E)", "Live Touch Layout Editor (\u270E)",
            "Qu\u00E9 hace: te deja arrastrar y cambiar tama\u00F1o (65%\u2013160%) de los botones SCR, las 6 dianas del anillo y los controles cl\u00E1sicos.\nCu\u00E1ndo usarlo: pulsa el icono \u270E arriba durante la partida (o Quick Menu \u2192 MANDO). Al guardar, tu posici\u00F3n queda en pp4d.ini.",
            "What it does: lets you drag and resize (65%\u2013160%) SCR buttons, ring targets and classic groups.\nWhen to use: tap \u270E during play (or Quick Menu \u2192 PAD). Positions save automatically in pp4d.ini."),
        new Term(3, "Auto-ocultar HUD y bot\u00F3n \u2715", "HUD Auto-Hide & \u2715 Quick-Hide",
            "Qu\u00E9 hace: esconde los botones en pantalla cuando conectas un mando f\u00EDsico. El bot\u00F3n \u2715 oculta hasta la barra flotante de HUD.\nCu\u00E1ndo usarlo: perfecto para capturas limpias o jugar con control Bluetooth/USB sin perder tu configuraci\u00F3n guardada.",
            "What it does: hides on-screen buttons when a gamepad connects. The \u2715 button hides even the floating HUD bar.\nWhen to use: great for clean screenshots or physical controller play without changing saved modes."),
        new Term(4, "Cola de audio (Buffers AAudio) y Ajuste A/V", "Audio Buffers (AAudio) & A/V Trim",
            "Qu\u00E9 hace: controla cu\u00E1nto audio se prepara por adelantado y compensa retrasos (por ejemplo, de aud\u00EDfonos Bluetooth).\nCu\u00E1ndo usarlo: deja 2 buffers (~66 ms y 0 cortes). Sube a 3\u20134 si el audio truena; mueve Ajuste A/V (\u00B140 ms) si las notas llegan antes o despu\u00E9s del ritmo.",
            "What it does: sets queued AAudio buffer size and offsets audio delay (e.g. Bluetooth earbuds).\nWhen to use: keep 2 buffers (~66 ms, 0 dropouts). Raise to 3\u20134 if crackling; tune A/V (\u00B140 ms) to match the beat."),
        new Term(5, "Mods en .ZIP y prioridad de carga", ".ZIP Mods & Priority Order",
            "Qu\u00E9 hace: carga traducciones, voces o texturas desde /sdcard/PP4DAndroid/mods/ sin modificar tus archivos originales del juego (data.cpk ni eboot.bin).\nC\u00F3mo usarlo: importa el .zip en ARCHIVOS \u2192 MODS (.ZIP) y act\u00EDvalo. Si tienes varios, usa \u2191/\u2193 para decidir cu\u00E1l tiene prioridad (el cach\u00E9 se regenera solo al abrir el juego).",
            "What it does: loads translations, voices or textures from /sdcard/PP4DAndroid/mods/ without editing original game files (data.cpk / eboot.bin).\nHow to use: import the .zip in FILES \u2192 MODS (.ZIP) and toggle ON. Use \u2191/\u2193 to control override order; cache rebuilds on launch."),
        new Term(5, "Trucos en vivo (No-Fail, Hype, Fever, Perfect)", "Live Cheats (No-Fail, Hype, Fever, Perfect)",
            "Qu\u00E9 hace: ayudas opcionales en memoria RAM que no da\u00F1an tu partida guardada. Permiten no perder canciones, llenar la barra de p\u00FAblico/Fever, mantener combo con Good o convertir todo en Perfect.\nC\u00F3mo usarlo: act\u00EDvalos o ap\u00E1galos antes de jugar (AJUSTES \u2192 TRUCOS) o al instante durante la canci\u00F3n (Quick Menu \u2192 TRUCOS).",
            "What it does: optional in-RAM gameplay assists that never corrupt saves (prevent fails, max Hype, lock Fever, keep combo on Good, or turn hits into Perfect).\nHow to use: toggle in SETTINGS \u2192 CHEATS or live mid-song via Quick Menu \u2192 CHEATS."),
        new Term(5, "Timing, Velocidad y Visibilidad de notas", "Note Timing, Speed & Visibility",
            "Qu\u00E9 hace: ajusta qu\u00E9 tan exigente es acertar (Sim\u00E9trico, F\u00E1cil +50% o Estricto), qu\u00E9 tan r\u00E1pido viajan las notas (0.75x\u20132.0x) o si aparecen/desaparecen (Hidden, Sudden, Fade).\nC\u00F3mo usarlo: F\u00E1cil +50% ayuda en pantalla t\u00E1ctil; 1.25x\u20131.50x separa notas juntas sin desincronizar el audio.",
            "What it does: tunes hit window strictness (Symmetric, Easy +50%, Strict), note approach speed (0.75x\u20132.0x) and visibility modifiers (Hidden, Sudden, Fade).\nHow to use: Easy +50% helps on touch; 1.25x\u20131.50x spaces dense charts without shifting audio."),
        new Term(5, "Acciones de guardado (+1M P$ / Desbloquear Todo)", "Save Helpers (+1M P$ / Unlock All)",
            "Qu\u00E9 hace: suma dinero P$ o desbloquea canciones, dificultad All Night, trajes, accesorios y personajes directamente en tu partida.\nC\u00F3mo usarlo: \u00E1brelo desde Quick Menu \u2192 TRUCOS estando en el men\u00FA del juego. Antes de aplicar, crea solo un backup .zip en savedata/ por si quieres volver atr\u00E1s.",
            "What it does: adds P$ or unlocks songs, All Night, costumes, accessories and characters in your save.\nHow to use: run from Quick Menu \u2192 CHEATS while in the game menu. Creates an automatic .zip backup in savedata/ first.")
    };

    private GraphicsGlossary() {}

    static String categoryTitle(int cat, boolean es) {
        switch (cat) {
            case 1: return es ? "GLOSARIO \u00B7 GR\u00C1FICOS" : "GLOSSARY \u00B7 GRAPHICS";
            case 2: return es ? "GLOSARIO \u00B7 RENDIMIENTO" : "GLOSSARY \u00B7 PERFORMANCE";
            case 3: return es ? "GLOSARIO \u00B7 MANDO" : "GLOSSARY \u00B7 CONTROLS";
            case 4: return es ? "GLOSARIO \u00B7 AUDIO" : "GLOSSARY \u00B7 AUDIO";
            case 5: return es ? "GLOSARIO \u00B7 TRUCOS Y MODS" : "GLOSSARY \u00B7 CHEATS & MODS";
            default: return es ? "GLOSARIO Y GU\u00CDA" : "GLOSSARY & GUIDE";
        }
    }

    static void populate(Context ctx, LinearLayout parent, PersonaTheme th, boolean es, int catFilter) {
        for (Term tm : TERMS) {
            if (catFilter != 0 && tm.cat != catFilter) continue;
            int col = tm.cat == 1 ? th.accent2 : (tm.cat == 2 ? th.accent : (tm.cat == 3 ? th.ok : (tm.cat == 5 ? th.warn : th.ivory)));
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
