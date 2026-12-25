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
        default void onImportFolder() {}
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
    public static final int REQ_IMPORT_LIBC      = 4008;
    public static final int REQ_IMPORT_LIBFIOS2  = 4009;
    public static final int REQ_IMPORT_PATCH_CPK = 4010;
    public static final int REQ_IMPORT_FOLDER    = 4011;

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

    public int getStep() {
        return step;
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
        boolean gameOk = dc.ebootStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.cpkStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.vitaCpkStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.paramSfoStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.libcStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.libfios2Status == DumpChecker.IntegrityItem.STATUS_OK;
        boolean fwOk = dc.gxmStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.gpuStatus == DumpChecker.IntegrityItem.STATUS_OK;
        if (!dc.hasStoragePerm) open(0);
        else if (!gameOk) open(1);
        else if (!fwOk) open(2);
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
        sub.setText("PP4DAndroid v" + BuildConfig.VERSION_NAME + " \u00B7 PCSE00764 v1.00/v1.01 + FW 3.74 \u00B7 " + IniStore.BASE_DIR);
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

        TextView verifyBtn = th.actionButton(ctx, t("REVERIFICAR", "RE-VERIFY"), false);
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

        boolean gameStepOk = dc.ebootStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.cpkStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.vitaCpkStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.paramSfoStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.libcStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.libfios2Status == DumpChecker.IntegrityItem.STATUS_OK;
        boolean fwStepOk = dc.gxmStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.gpuStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean[] done = {
            dc.hasStoragePerm,
            gameStepOk,
            fwStepOk,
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
            : (dc.hasAnyWarn
                ? t("Se detectaron archivos cifrados o incompatibles (WARN). Revisa el detalle.", "Encrypted or incompatible files detected (WARN). Check details.")
                : t("Completa los pasos marcados para iniciar el juego.", "Complete pending steps before launching.")));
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
        addStatusLineEx(parent, th, ok ? DumpChecker.IntegrityItem.STATUS_OK : DumpChecker.IntegrityItem.STATUS_MISSING,
            optional, title, detail);
    }

    private void addStatusLineEx(LinearLayout parent, PersonaTheme th, int status, boolean optional, String title, String detail) {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        boolean isOk = status == DumpChecker.IntegrityItem.STATUS_OK;
        boolean isWarn = status == DumpChecker.IntegrityItem.STATUS_WARN;
        boolean isEnc = detail != null && (detail.contains("CIFRADO") || detail.contains("Encrypted")
            || detail.contains("Cifrado") || detail.contains("SCE\\0") || detail.contains("SCENGPFS")
            || detail.contains("SCEIRODB"));
        String tag = isOk ? "OK" : (isEnc ? t("CIFRADO", "ENCRYPT") : (isWarn ? "WARN" : (optional ? t("OPC", "OPT") : t("AUSENTE", "MISSING"))));
        int fg = isOk ? th.ok : (isEnc ? th.err : (isWarn ? th.warn : (optional ? th.accent2 : th.err)));
        int bg = isOk ? Color.parseColor("#112D20")
            : (isEnc ? Color.parseColor("#35141A")
                : (isWarn ? Color.parseColor("#3B2B0C")
                    : (optional ? Color.parseColor("#0D2630") : Color.parseColor("#35141A"))));
        TextView badge = th.badge(ctx, tag, bg, fg, fg);
        row.addView(badge, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));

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
        d.setTextColor(isWarn ? th.warn : th.textMuted);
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

    private String statusDetail(boolean exists, long bytes, int status, String missingText, String warnHint) {
        if (!exists) return missingText;
        if (status == DumpChecker.IntegrityItem.STATUS_WARN) {
            return DumpChecker.fmtBytes(bytes) + " \u00B7 " + warnHint;
        }
        return DumpChecker.fmtBytes(bytes);
    }

    private void buildStepGame(DumpChecker dc, PersonaTheme th) {
        boolean ebootOk = dc.ebootStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean cpkOk = dc.cpkStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean vitaOk = dc.vitaCpkStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean sfoOk = dc.paramSfoStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean libcOk = dc.libcStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean fiosOk = dc.libfios2Status == DumpChecker.IntegrityItem.STATUS_OK;
        boolean gameOk = ebootOk && cpkOk && vitaOk && sfoOk && libcOk && fiosOk;
        LinearLayout c = card(th, gameOk ? th.ok : (dc.hasAnyWarn ? th.warn : th.accent));
        c.addView(th.sectionHeader(getContext(), t("PASO 2 \u00B7 JUEGO PCSE00764 (US v1.00 / v1.01)", "STEP 2 \u00B7 GAME DUMP PCSE00764 (US v1.00 / v1.01)")));
        addDesc(c, th, t(
            "Copia tu dump legal DESCIFRADO (ELF/FSELF en claro: VitaShell Open decrypted; Vita3K deja .cpk/.trp en claro pero eboot.bin/.suprx siguen siendo SELF cifrado) de Persona 4: Dancing All Night US PCSE00764 v1.00 o v1.01 (si usas v1.01 incluye data/patch.cpk).",
            "Copy your legal DECRYPTED dump (plaintext ELF/FSELF: VitaShell Open decrypted; Vita3K leaves .cpk/.trp decrypted but eboot.bin/.suprx remain encrypted SELF) of Persona 4: Dancing All Night US PCSE00764 v1.00 or v1.01 (v1.01 requires data/patch.cpk)."));
        TextView folderBtn = th.actionButton(getContext(), t("IMPORTAR CARPETA (AUTO)", "IMPORT FOLDER (AUTO)"), !gameOk);
        folderBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFolder();
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.bottomMargin = dp(6);
        c.addView(folderBtn, flp);
        String encWarn = t("CIFRADO — requiere copia en claro", "ENCRYPTED — requires plaintext copy");
        if (dc.hasEncryptedHint || dc.dlcEncryptedCount > 0 || dc.hasPfsContainer) {
            LinearLayout encBox = new LinearLayout(getContext());
            encBox.setOrientation(LinearLayout.VERTICAL);
            encBox.setBackground(th.topAccentBorderBox(getContext(), Color.parseColor("#2B1418"), th.err, th.err, 2.5f));
            encBox.setPadding(dp(12), dp(8), dp(12), dp(8));
            TextView et = new TextView(getContext());
            et.setText(t("CONTENIDO CIFRADO DETECTADO", "ENCRYPTED CONTENT DETECTED"));
            et.setTextColor(th.err);
            et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f);
            et.setTypeface(PersonaTheme.fontExtraBold(getContext()));
            encBox.addView(et);
            TextView ed = new TextView(getContext());
            ed.setText(DumpChecker.buildEncryptedGuideText(dc.encryptedFileDetails, dc.hasPfsContainer, cb.isSpanish()));
            ed.setTextColor(th.textMuted);
            ed.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            ed.setTypeface(PersonaTheme.fontRegular(getContext()));
            ed.setPadding(0, dp(4), 0, dp(6));
            encBox.addView(ed);
            TextView detBtn = th.actionButton(getContext(), t("VER DETALLE", "VIEW DETAILS"), false);
            detBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.4f);
            detBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
            detBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
                cb.onRunDeepVerify();
            });
            encBox.addView(detBtn);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            elp.bottomMargin = dp(8);
            c.addView(encBox, elp);
        }
        addStatusLineEx(c, th, dc.ebootStatus, false, "eboot.bin",
            statusDetail(dc.hasEboot, dc.ebootBytes, dc.ebootStatus,
                "AUSENTE · PCSE00764/eboot.bin (~4.62 MB v1.00 / ~4.65 MB v1.01)",
                dc.hasWrongEbootVersion ? t("EN_CLARO · versi\u00F3n incompatible (v1.00/v1.01)", "PLAINTEXT · wrong version (v1.00/v1.01)") : encWarn));
        addStatusLineEx(c, th, dc.cpkStatus, false, "data/data.cpk",
            statusDetail(dc.hasCpk, dc.cpkBytes, dc.cpkStatus, "AUSENTE · PCSE00764/data/data.cpk (~1.69 GB)", encWarn));
        if (dc.isV101 || dc.hasPatchCpk) {
            addStatusLineEx(c, th, dc.patchCpkStatus, false, "data/patch.cpk",
                statusDetail(dc.hasPatchCpk, dc.patchCpkBytes, dc.patchCpkStatus, "AUSENTE · patch/PCSE00764/data/patch.cpk (~481 MB)", encWarn));
        }
        addStatusLineEx(c, th, dc.vitaCpkStatus, false, "data/vita.cpk",
            statusDetail(dc.hasVitaCpk, dc.vitaCpkBytes, dc.vitaCpkStatus, "AUSENTE · PCSE00764/data/vita.cpk (~1.42 GB)", encWarn));
        addStatusLineEx(c, th, dc.paramSfoStatus, false, "sce_sys/param.sfo",
            statusDetail(dc.hasParamSfo, dc.paramSfoBytes, dc.paramSfoStatus, "AUSENTE · PCSE00764/sce_sys/param.sfo (~1.3 KB)", encWarn));
        addStatusLineEx(c, th, dc.libcStatus, false, "sce_module/libc.suprx",
            statusDetail(dc.hasLibc, dc.libcBytes, dc.libcStatus, "AUSENTE · PCSE00764/sce_module/libc.suprx (~395 KB)", encWarn));
        addStatusLineEx(c, th, dc.libfios2Status, false, "sce_module/libfios2.suprx",
            statusDetail(dc.hasLibfios2, dc.libfios2Bytes, dc.libfios2Status, "AUSENTE · PCSE00764/sce_module/libfios2.suprx (~235 KB)", encWarn));
        addStatusLineEx(c, th,
            dc.dlcEncryptedCount > 0 ? DumpChecker.IntegrityItem.STATUS_WARN
                : (dc.dlcCount > 0 ? DumpChecker.IntegrityItem.STATUS_OK : DumpChecker.IntegrityItem.STATUS_OPTIONAL),
            true, "DLCs (addcont)",
            dc.dlcEncryptedCount > 0
                ? (dc.dlcCount + " EN_CLARO \u00B7 " + dc.dlcEncryptedCount + t(" CIFRADO(s)", " ENCRYPTED"))
                : (dc.dlcCount > 0 ? (dc.dlcCount + t(" EN_CLARO (CPK+@UTF)", " PLAINTEXT (CPK+@UTF)"))
                    : t("AUSENTE (opcional)", "MISSING (optional)")));

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        TextView b1 = th.actionButton(getContext(), t("IMPORTAR eboot.bin", "IMPORT eboot.bin"), !ebootOk);
        b1.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_EBOOT);
        });
        row.addView(b1);
        TextView b2 = th.actionButton(getContext(), t("IMPORTAR data.cpk", "IMPORT data.cpk"), ebootOk && !cpkOk);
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
        TextView b3 = th.actionButton(getContext(), t("IMPORTAR vita.cpk", "IMPORT vita.cpk"), ebootOk && cpkOk && !vitaOk);
        b3.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_VITA_CPK);
        });
        row2.addView(b3);
        TextView b4 = th.actionButton(getContext(), t("IMPORTAR param.sfo", "IMPORT param.sfo"), ebootOk && cpkOk && vitaOk && !sfoOk);
        b4.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_PARAM_SFO);
        });
        LinearLayout.LayoutParams l4 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l4.leftMargin = dp(8);
        row2.addView(b4, l4);
        c.addView(row2, rlp2);

        LinearLayout row3 = new LinearLayout(getContext());
        row3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp3 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp3.topMargin = dp(6);
        TextView b5 = th.actionButton(getContext(), t("IMPORTAR libc.suprx", "IMPORT libc.suprx"), !libcOk && ebootOk && cpkOk && vitaOk && sfoOk);
        b5.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_LIBC);
        });
        row3.addView(b5);
        TextView b6 = th.actionButton(getContext(), t("IMPORTAR libfios2.suprx", "IMPORT libfios2.suprx"), !fiosOk && libcOk && ebootOk && cpkOk && vitaOk && sfoOk);
        b6.setOnClickListener(v -> {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFile(REQ_IMPORT_LIBFIOS2);
        });
        LinearLayout.LayoutParams l6 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l6.leftMargin = dp(8);
        row3.addView(b6, l6);
        c.addView(row3, rlp3);
    }

    private void buildStepFw(DumpChecker dc, PersonaTheme th) {
        boolean gxmOk = dc.gxmStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean gpuOk = dc.gpuStatus == DumpChecker.IntegrityItem.STATUS_OK;
        LinearLayout c = card(th, (gxmOk && gpuOk) ? th.ok : th.accent);
        c.addView(th.sectionHeader(getContext(), t("PASO 3 \u00B7 M\u00D3DULOS FIRMWARE PS VITA", "STEP 3 \u00B7 PS VITA FIRMWARE MODULES")));
        addDesc(c, th, t(
            "PP4DAndroid utiliza las librer\u00EDas ELF originales de GPU/GXM de tu firmware PS Vita en /sdcard/PP4DAndroid/fw374/. Puedes importar el archivo completo PSVUPDAT.PUP (o PSP2UPDAT.PUP) y la app extraer\u00E1 autom\u00E1ticamente solo los 2 m\u00F3dulos necesarios.\n\nVersiones compatibles: FW 3.74 oficial (recomendada y verificada). El extractor soporta PUP retail 3.60\u20133.74.",
            "PP4DAndroid uses the original GPU/GXM ELF modules from your PS Vita firmware inside /sdcard/PP4DAndroid/fw374/. Import your full PSVUPDAT.PUP (or PSP2UPDAT.PUP) file and the app automatically extracts just the 2 required modules.\n\nCompatible versions: Official FW 3.74 (recommended & verified). Extractor supports retail PUP 3.60\u20133.74."));
        String encWarn = t("Cifrado/inv\u00E1lido — extrae desde PUP", "Encrypted/invalid — extract from PUP");
        addStatusLineEx(c, th, dc.gxmStatus, false, "libgxm_es4.suprx.elf",
            statusDetail(dc.hasGxm, dc.gxmBytes, dc.gxmStatus, "fw374/libgxm_es4.suprx.elf (~149 KB)", encWarn));
        addStatusLineEx(c, th, dc.gpuStatus, false, "libgpu_es4.suprx.elf",
            statusDetail(dc.hasGpu, dc.gpuBytes, dc.gpuStatus, "fw374/libgpu_es4.suprx.elf (~11 KB)", encWarn));

        LinearLayout pupRow = new LinearLayout(getContext());
        pupRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.topMargin = dp(8);
        TextView pupBtn = th.actionButton(getContext(),
            t("IMPORTAR PSVUPDAT.PUP (AUTOM\u00C1TICO)", "IMPORT PSVUPDAT.PUP (AUTO EXTRACT)"), !(gxmOk && gpuOk));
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
        boolean gameOk = dc.ebootStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.cpkStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.vitaCpkStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.paramSfoStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.libcStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.libfios2Status == DumpChecker.IntegrityItem.STATUS_OK;
        boolean gameWarn = dc.ebootStatus == DumpChecker.IntegrityItem.STATUS_WARN
            || dc.cpkStatus == DumpChecker.IntegrityItem.STATUS_WARN
            || dc.vitaCpkStatus == DumpChecker.IntegrityItem.STATUS_WARN
            || dc.paramSfoStatus == DumpChecker.IntegrityItem.STATUS_WARN
            || dc.libcStatus == DumpChecker.IntegrityItem.STATUS_WARN
            || dc.libfios2Status == DumpChecker.IntegrityItem.STATUS_WARN;
        boolean fwOk = dc.gxmStatus == DumpChecker.IntegrityItem.STATUS_OK
            && dc.gpuStatus == DumpChecker.IntegrityItem.STATUS_OK;
        boolean fwWarn = dc.gxmStatus == DumpChecker.IntegrityItem.STATUS_WARN
            || dc.gpuStatus == DumpChecker.IntegrityItem.STATUS_WARN;
        LinearLayout c = card(th, dc.allReady ? th.ok : th.warn);
        c.addView(th.sectionHeader(getContext(), t("PASO 4 \u00B7 VERIFICACI\u00D3N FINAL", "STEP 4 \u00B7 FINAL CHECK")));
        addStatusLine(c, th, dc.hasStoragePerm, false, t("Permiso almacenamiento", "Storage permission"), IniStore.BASE_DIR);
        addStatusLineEx(c, th,
            gameOk ? DumpChecker.IntegrityItem.STATUS_OK : (gameWarn ? DumpChecker.IntegrityItem.STATUS_WARN : DumpChecker.IntegrityItem.STATUS_MISSING),
            false, dc.isV101 ? "PCSE00764 (v1.01)" : "PCSE00764 (v1.00)",
            DumpChecker.fmtBytes(dc.ebootBytes) + " + " + DumpChecker.fmtBytes(dc.cpkBytes)
                + " + " + DumpChecker.fmtBytes(dc.vitaCpkBytes) + " + sfo + sce_module");
        addStatusLineEx(c, th,
            fwOk ? DumpChecker.IntegrityItem.STATUS_OK : (fwWarn ? DumpChecker.IntegrityItem.STATUS_WARN : DumpChecker.IntegrityItem.STATUS_MISSING),
            false, "FW 3.74 ELF",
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
