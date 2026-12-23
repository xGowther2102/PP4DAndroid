package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/**
 * 4-step guided installation wizard modeled on PDG3Android's buildSetupOverlay.
 */
public final class SetupWizardOverlay extends FrameLayout {
    public interface Callbacks {
        void onRequestStoragePerm();
        void onCreateFolders();
        void onImportFile(int reqCode);
        void onImportPup();
        void onRunDeepVerify();
        void onLaunchGame();
        boolean isSpanish();
        PersonaTheme getTheme();
        default String getPromptPref() { return "auto"; }
    }

    public static final int REQ_IMPORT_EBOOT     = 4001;
    public static final int REQ_IMPORT_CPK       = 4002;
    public static final int REQ_IMPORT_GXM       = 4003;
    public static final int REQ_IMPORT_GPU       = 4004;
    public static final int REQ_IMPORT_PUP       = 4005;
    public static final int REQ_IMPORT_VITA_CPK  = 4006;
    public static final int REQ_IMPORT_PARAM_SFO = 4007;

    private final Callbacks cb;
    private int step = 0;
    private int insetL, insetT, insetR, insetB;

    private LinearLayout shell;
    private LinearLayout stepperRow;
    private LinearLayout bodyCol;
    private TextView statusTv;
    private TextView backBtn;
    private TextView nextBtn;

    public SetupWizardOverlay(Context ctx, Callbacks cb) {
        super(ctx);
        this.cb = cb;
        setVisibility(GONE);
        setClickable(true);
        setFocusable(true);
        buildShell();
    }

    private int dp(float v) {
        return PersonaTheme.dp(getContext(), v);
    }

    private String t(String esTxt, String enTxt) {
        return cb.isSpanish() ? esTxt : enTxt;
    }

    public boolean isOpen() {
        return getVisibility() == VISIBLE;
    }

    public void setSafeInsets(int l, int t, int r, int b) {
        insetL = l;
        insetT = t;
        insetR = r;
        insetB = b;
        if (shell != null) {
            shell.setPadding(Math.max(dp(16), insetL), Math.max(dp(10), insetT / 2),
                Math.max(dp(16), insetR), Math.max(dp(10), insetB / 2));
        }
    }

    private int animSeq = 0;
    private static final DecelerateInterpolator WIZ_DECEL = new DecelerateInterpolator(1.7f);

    public void open(int startStep) {
        step = Math.max(0, Math.min(3, startStep));
        animSeq++;
        animate().cancel();
        setAlpha(0f);
        setScaleX(0.96f);
        setScaleY(0.96f);
        setVisibility(VISIBLE);
        bringToFront();
        refresh();
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190L).setInterpolator(WIZ_DECEL).start();
    }

    public void openAtFirstMissing() {
        DumpChecker dc = DumpChecker.inspect();
        if (!dc.hasStoragePerm) open(0);
        else if (!dc.hasEboot || !dc.hasCpk || !dc.hasVitaCpk || !dc.hasParamSfo) open(1);
        else if (!dc.hasGxm || !dc.hasGpu) open(2);
        else open(3);
    }

    public void close() {
        if (getVisibility() != VISIBLE) return;
        final int seq = ++animSeq;
        animate().cancel();
        animate().alpha(0f).scaleX(0.97f).scaleY(0.97f).setDuration(140L).setInterpolator(WIZ_DECEL)
            .withEndAction(() -> {
                if (animSeq != seq) return;
                setVisibility(GONE);
                setAlpha(1f);
                setScaleX(1f);
                setScaleY(1f);
            }).start();
    }

    private void buildShell() {
        Context ctx = getContext();
        PersonaTheme th = cb.getTheme();
        setBackgroundColor(Color.argb(248, Color.red(th.bg), Color.green(th.bg), Color.blue(th.bg)));

        shell = new LinearLayout(ctx);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(16), dp(10), dp(16), dp(10));
        addView(shell, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        /* Header bar */
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setBackground(th.topAccentBorderBox(ctx, th.panel, th.border, th.accent, 3f));
        hdr.setPadding(dp(14), dp(8), dp(10), dp(8));

        LinearLayout hdrTxt = new LinearLayout(ctx);
        hdrTxt.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(ctx);
        title.setText(t("ASISTENTE DE INSTALACI\u00D3N", "SETUP WIZARD"));
        title.setTextColor(th.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        title.setTypeface(PersonaTheme.fontExtraBold(ctx));
        title.setLetterSpacing(0.06f);
        hdrTxt.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText("PP4DAndroid v0.3.0-alpha \u00B7 PCSE00764 + FW 3.74 \u00B7 " + IniStore.BASE_DIR);
        sub.setTextColor(th.textMuted);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        sub.setTypeface(Typeface.MONOSPACE);
        hdrTxt.addView(sub);
        hdr.addView(hdrTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = th.actionButton(ctx, "\u2715  " + t("CERRAR", "CLOSE"), false);
        closeBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        closeBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
            close();
        });
        hdr.addView(closeBtn);
        shell.addView(hdr);

        /* Stepper row */
        stepperRow = new LinearLayout(ctx);
        stepperRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(8);
        stLp.bottomMargin = dp(8);
        shell.addView(stepperRow, stLp);

        /* Scrollable step content */
        ScrollView sv = new ScrollView(ctx);
        bodyCol = new LinearLayout(ctx);
        bodyCol.setOrientation(LinearLayout.VERTICAL);
        sv.addView(bodyCol);
        shell.addView(sv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        /* Bottom bar */
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(th.box(th.panel, th.border, Math.max(1, dp(1))));
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(8);

        statusTv = new TextView(ctx);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusTv.setTypeface(PersonaTheme.fontBold(ctx));
        bar.addView(statusTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        backBtn = th.actionButton(ctx, t("ATR\u00C1S", "BACK"), false);
        backBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
        backBtn.setOnClickListener(v -> {
            if (step > 0) {
                UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
                step--;
                refresh();
            }
        });
        bar.addView(backBtn);

        TextView verifyBtn = th.actionButton(ctx, t("VERIFICAR", "REFRESH"), false);
        verifyBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
        verifyBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
            refresh();
        });
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vLp.leftMargin = dp(8);
        bar.addView(verifyBtn, vLp);

        nextBtn = th.actionButton(ctx, t("SIGUIENTE", "NEXT"), true);
        nextBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        nextBtn.setOnClickListener(v -> {
            if (step < 3) {
                UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
                step++;
                refresh();
            } else {
                DumpChecker dc = DumpChecker.inspect();
                if (dc.allReady) {
                    close();
                    cb.onLaunchGame();
                } else {
                    UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.ALERT);
                    openAtFirstMissing();
                }
            }
        });
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.leftMargin = dp(8);
        bar.addView(nextBtn, nLp);

        shell.addView(bar, bLp);
    }

    public void refresh() {
        Context ctx = getContext();
        PersonaTheme th = cb.getTheme();
        DumpChecker dc = DumpChecker.inspect();
        setBackgroundColor(Color.argb(248, Color.red(th.bg), Color.green(th.bg), Color.blue(th.bg)));

        boolean[] done = {
            dc.hasStoragePerm,
            dc.hasEboot && dc.hasCpk && dc.hasVitaCpk && dc.hasParamSfo,
            dc.hasGxm && dc.hasGpu,
            dc.allReady
        };
        String[] labels = {
            "1. " + t("PERMISO", "STORAGE"),
            "2. PCSE00764",
            "3. FW 3.74",
            "4. " + t("LISTO", "READY")
        };

        stepperRow.removeAllViews();
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            boolean active = (i == step);
            int topCol = done[i] ? th.ok : (active ? th.accent : th.border);
            int bdrCol = active ? th.accent : (done[i] ? th.ok : th.border);
            TextView st = new TextView(ctx);
            st.setText((done[i] ? "\u2713 " : "") + labels[i]);
            st.setGravity(Gravity.CENTER);
            st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            st.setTypeface(PersonaTheme.fontBold(ctx));
            st.setTextColor(active ? th.accent : (done[i] ? th.ok : th.textMuted));
            st.setBackground(th.topAccentBorderBox(ctx, active ? th.panelAlt : th.panel, bdrCol, topCol, 2.5f));
            st.setPadding(dp(6), dp(8), dp(6), dp(8));
            st.setClickable(true);
            st.setFocusable(true);
            st.setOnClickListener(v -> {
                if (step != idx) {
                    UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
                    step = idx;
                    refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(6);
            stepperRow.addView(st, lp);
        }

        bodyCol.removeAllViews();
        if (step == 0) buildStepStorage(dc, th);
        else if (step == 1) buildStepGame(dc, th);
        else if (step == 2) buildStepFw(dc, th);
        else buildStepReady(dc, th);
        bodyCol.animate().cancel();
        bodyCol.setAlpha(0f);
        bodyCol.setTranslationY(dp(10));
        bodyCol.animate().alpha(1f).translationY(0f).setDuration(170L).setInterpolator(WIZ_DECEL).start();

        backBtn.setEnabled(step > 0);
        backBtn.setAlpha(step > 0 ? 1f : 0.45f);
        if (step < 3) {
            nextBtn.setText(t("SIGUIENTE \u25B6", "NEXT \u25B6"));
        } else {
            String acc = GamepadUtils.acceptGlyph(cb.getPromptPref());
            nextBtn.setText(dc.allReady
                ? t("\u25B6  JUGAR AHORA [" + acc + "]", "\u25B6  PLAY NOW [" + acc + "]")
                : t("IR A FALTANTES", "FIX MISSING"));
        }
        statusTv.setText(dc.allReady
            ? t("Todo listo para iniciar Persona 4: Dancing All Night.", "All required files verified. Ready to dance!")
            : t("Completa los pasos marcados para iniciar el juego.", "Complete pending steps before launching."));
        statusTv.setTextColor(dc.allReady ? th.ok : th.warn);
    }

    private LinearLayout card(PersonaTheme th, int accentCol) {
        LinearLayout c = new LinearLayout(getContext());
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(th.topAccentBox(getContext(), th.panel, accentCol));
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        bodyCol.addView(c, lp);
        return c;
    }

    private void addDesc(LinearLayout parent, PersonaTheme th, String text) {
        TextView tv = new TextView(getContext());
        tv.setText(text);
        tv.setTextColor(th.textMuted);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        tv.setTypeface(PersonaTheme.fontRegular(getContext()));
        tv.setPadding(0, dp(4), 0, dp(8));
        parent.addView(tv);
    }

    private void addStatusLine(LinearLayout parent, PersonaTheme th, boolean ok, boolean optional, String title, String detail) {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        String tag = ok ? "OK" : (optional ? "OPC" : t("FALTA", "MISS"));
        int fg = ok ? th.ok : (optional ? th.accent2 : th.warn);
        int bg = ok ? Color.parseColor("#112D20") : (optional ? Color.parseColor("#0D2630") : Color.parseColor("#3B2B0C"));
        TextView badge = th.badge(ctx, tag, bg, fg, fg);
        row.addView(badge, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout txt = new LinearLayout(ctx);
        txt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        TextView k = new TextView(ctx);
        k.setText(title);
        k.setTextColor(th.ivory);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        k.setTypeface(PersonaTheme.fontBold(ctx));
        txt.addView(k);
        TextView d = new TextView(ctx);
        d.setText(detail);
        d.setTextColor(th.textMuted);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        d.setTypeface(Typeface.MONOSPACE);
        txt.addView(d);
        row.addView(txt, tlp);
        parent.addView(row);
    }

    private void buildStepStorage(DumpChecker dc, PersonaTheme th) {
        LinearLayout c = card(th, dc.hasStoragePerm ? th.ok : th.accent);
        c.addView(th.sectionHeader(getContext(), t("PASO 1 \u00B7 PERMISO Y CARPETAS", "STEP 1 \u00B7 STORAGE & FOLDERS")));
        addDesc(c, th, t(
            "PP4DAndroid guarda juego, firmware, partidas, cach\u00E9 de shaders y logs en una sola carpeta dedicada: /sdcard/PP4DAndroid/.",
            "PP4DAndroid stores game data, firmware, saves, shader cache and logs inside one dedicated folder: /sdcard/PP4DAndroid/."));
        addStatusLine(c, th, dc.hasStoragePerm, false,
            t("Acceso a todos los archivos", "All-files access"),
            dc.hasStoragePerm ? "MANAGE_EXTERNAL_STORAGE OK" : t("Pulsa el bot\u00F3n para habilitarlo", "Tap button below to enable"));

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);

        if (!dc.hasStoragePerm) {
            TextView permBtn = th.actionButton(getContext(), t("DAR PERMISO", "GRANT ACCESS"), true);
            permBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
                cb.onRequestStoragePerm();
            });
            row.addView(permBtn);
        }
        TextView mkBtn = th.actionButton(getContext(), t("CREAR CARPETAS", "CREATE FOLDERS"), dc.hasStoragePerm);
        mkBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onCreateFolders();
            refresh();
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!dc.hasStoragePerm) mlp.leftMargin = dp(8);
        row.addView(mkBtn, mlp);
        c.addView(row, rlp);
    }

    private void buildStepGame(DumpChecker dc, PersonaTheme th) {
        boolean gameOk = dc.hasEboot && dc.hasCpk && dc.hasVitaCpk && dc.hasParamSfo;
        LinearLayout c = card(th, gameOk ? th.ok : th.accent);
        c.addView(th.sectionHeader(getContext(), t("PASO 2 \u00B7 JUEGO PCSE00764 (US)", "STEP 2 \u00B7 GAME DUMP PCSE00764 (US)")));
        addDesc(c, th, t(
            "Copia tu dump legal descifrado completo de Persona 4: Dancing All Night (US) dentro de /sdcard/PP4DAndroid/PCSE00764/ o importa cada archivo obligatorio aqu\u00ED.",
            "Copy your complete legal decrypted Persona 4: Dancing All Night (US) dump to /sdcard/PP4DAndroid/PCSE00764/ or import each required file below."));
        addStatusLine(c, th, dc.hasEboot, false, "eboot.bin",
            dc.hasEboot ? DumpChecker.fmtBytes(dc.ebootBytes) : "PCSE00764/eboot.bin (~4.6 MB)");
        addStatusLine(c, th, dc.hasCpk, false, "data/data.cpk",
            dc.hasCpk ? DumpChecker.fmtBytes(dc.cpkBytes) : "PCSE00764/data/data.cpk (~1.7 GB)");
        addStatusLine(c, th, dc.hasVitaCpk, false, "data/vita.cpk",
            dc.hasVitaCpk ? DumpChecker.fmtBytes(dc.vitaCpkBytes) : "PCSE00764/data/vita.cpk (~1.4 GB)");
        addStatusLine(c, th, dc.hasParamSfo, false, "sce_sys/param.sfo",
            dc.hasParamSfo ? DumpChecker.fmtBytes(dc.paramSfoBytes) : "PCSE00764/sce_sys/param.sfo (~1.3 KB)");

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        TextView b1 = th.actionButton(getContext(), t("IMPORTAR eboot.bin", "IMPORT eboot.bin"), !dc.hasEboot);
        b1.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_EBOOT);
        });
        row.addView(b1);
        TextView b2 = th.actionButton(getContext(), t("IMPORTAR data.cpk", "IMPORT data.cpk"), dc.hasEboot && !dc.hasCpk);
        b2.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_CPK);
        });
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l2.leftMargin = dp(8);
        row.addView(b2, l2);
        c.addView(row, rlp);

        LinearLayout row2 = new LinearLayout(getContext());
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp2.topMargin = dp(6);
        TextView b3 = th.actionButton(getContext(), t("IMPORTAR vita.cpk", "IMPORT vita.cpk"), dc.hasEboot && dc.hasCpk && !dc.hasVitaCpk);
        b3.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_VITA_CPK);
        });
        row2.addView(b3);
        TextView b4 = th.actionButton(getContext(), t("IMPORTAR param.sfo", "IMPORT param.sfo"), dc.hasEboot && dc.hasCpk && dc.hasVitaCpk && !dc.hasParamSfo);
        b4.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_PARAM_SFO);
        });
        LinearLayout.LayoutParams l4 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l4.leftMargin = dp(8);
        row2.addView(b4, l4);
        c.addView(row2, rlp2);
    }

    private void buildStepFw(DumpChecker dc, PersonaTheme th) {
        LinearLayout c = card(th, (dc.hasGxm && dc.hasGpu) ? th.ok : th.accent);
        c.addView(th.sectionHeader(getContext(), t("PASO 3 \u00B7 M\u00D3DULOS FIRMWARE PS VITA", "STEP 3 \u00B7 PS VITA FIRMWARE MODULES")));
        addDesc(c, th, t(
            "PP4DAndroid utiliza las librer\u00EDas ELF originales de GPU/GXM de tu firmware PS Vita en /sdcard/PP4DAndroid/fw374/. Puedes importar el archivo completo PSVUPDAT.PUP (o PSP2UPDAT.PUP) y la app extraer\u00E1 autom\u00E1ticamente solo los 2 m\u00F3dulos necesarios.\n\nVersiones compatibles: FW 3.74 oficial (recomendada y verificada). El extractor soporta PUP retail 3.60\u20133.74.",
            "PP4DAndroid uses the original GPU/GXM ELF modules from your PS Vita firmware inside /sdcard/PP4DAndroid/fw374/. Import your full PSVUPDAT.PUP (or PSP2UPDAT.PUP) file and the app automatically extracts just the 2 required modules.\n\nCompatible versions: Official FW 3.74 (recommended & verified). Extractor supports retail PUP 3.60\u20133.74."));
        addStatusLine(c, th, dc.hasGxm, false, "libgxm_es4.suprx.elf",
            dc.hasGxm ? DumpChecker.fmtBytes(dc.gxmBytes) : "fw374/libgxm_es4.suprx.elf (~149 KB)");
        addStatusLine(c, th, dc.hasGpu, false, "libgpu_es4.suprx.elf",
            dc.hasGpu ? DumpChecker.fmtBytes(dc.gpuBytes) : "fw374/libgpu_es4.suprx.elf (~11 KB)");

        LinearLayout pupRow = new LinearLayout(getContext());
        pupRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.topMargin = dp(8);
        TextView pupBtn = th.actionButton(getContext(),
            t("IMPORTAR PSVUPDAT.PUP (AUTOM\u00C1TICO)", "IMPORT PSVUPDAT.PUP (AUTO EXTRACT)"), !(dc.hasGxm && dc.hasGpu));
        pupBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportPup();
        });
        pupRow.addView(pupBtn);
        c.addView(pupRow, prlp);

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(6);
        TextView b1 = th.actionButton(getContext(), t("O IMPORTAR libgxm_es4", "OR IMPORT libgxm_es4"), false);
        b1.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_GXM);
        });
        row.addView(b1);
        TextView b2 = th.actionButton(getContext(), t("O IMPORTAR libgpu_es4", "OR IMPORT libgpu_es4"), false);
        b2.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_GPU);
        });
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l2.leftMargin = dp(8);
        row.addView(b2, l2);
        c.addView(row, rlp);
    }

    private void buildStepReady(DumpChecker dc, PersonaTheme th) {
        LinearLayout c = card(th, dc.allReady ? th.ok : th.warn);
        c.addView(th.sectionHeader(getContext(), t("PASO 4 \u00B7 VERIFICACI\u00D3N FINAL", "STEP 4 \u00B7 FINAL CHECK")));
        addStatusLine(c, th, dc.hasStoragePerm, false, t("Permiso almacenamiento", "Storage permission"), IniStore.BASE_DIR);
        addStatusLine(c, th, dc.hasEboot && dc.hasCpk && dc.hasVitaCpk && dc.hasParamSfo, false, "PCSE00764",
            DumpChecker.fmtBytes(dc.ebootBytes) + " + " + DumpChecker.fmtBytes(dc.cpkBytes)
                + " + " + DumpChecker.fmtBytes(dc.vitaCpkBytes) + " + sfo");
        addStatusLine(c, th, dc.hasGxm && dc.hasGpu, false, "FW 3.74 ELF",
            DumpChecker.fmtBytes(dc.gxmBytes) + " + " + DumpChecker.fmtBytes(dc.gpuBytes));
        addStatusLine(c, th, dc.recipeLines > 0, true, "Shader Cache",
            dc.recipeLines + " " + t("recetas", "recipes") + " (" + DumpChecker.fmtBytes(dc.shaderCacheBytes) + ")");

        List<String> pads = GamepadUtils.listConnectedControllers(cb.isSpanish());
        addStatusLine(c, th, !pads.isEmpty(), true, t("Mandos f\u00EDsicos", "Physical gamepads"),
            pads.isEmpty() ? t("Ninguno (modo t\u00E1ctil Dual Ring activo)", "None (Dual Ring touch active)") : pads.get(0));

        TextView deepBtn = th.actionButton(getContext(), t("EJECUTAR CHECK PROFUNDO", "RUN DEEP CHECK"), false);
        deepBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onRunDeepVerify();
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(10);
        c.addView(deepBtn, dlp);
    }
}
