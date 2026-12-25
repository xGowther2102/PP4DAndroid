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

public final class VerifyAssistantOverlay extends FrameLayout {
    public interface Callbacks {
        void onRequestStoragePerm();
        void onAutoFixMisplaced();
        void onImportFolder();
        void onImportFile(int reqCode);
        void onImportPup();
        void onExportDiagnostics();
        void onLaunchGame();
        boolean isSpanish();
        PersonaTheme getTheme();
        default String getPromptPref() { return "auto"; }
    }

    private final Callbacks cb;
    private int insetL, insetT, insetR, insetB;
    private LinearLayout shell;
    private LinearLayout bodyCol;
    private TextView subTv;
    private TextView statusTv;
    private TextView primaryBtn;
    private int animSeq = 0;
    private static final DecelerateInterpolator DECEL = new DecelerateInterpolator(1.7f);

    public VerifyAssistantOverlay(Context ctx, Callbacks cb) {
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
            shell.setPadding(
                Math.max(dp(16), insetL),
                Math.max(dp(10), insetT / 2),
                Math.max(dp(16), insetR),
                Math.max(dp(10), insetB / 2));
        }
    }

    public void open() {
        animSeq++;
        animate().cancel();
        setAlpha(0f);
        setScaleX(0.96f);
        setScaleY(0.96f);
        setVisibility(VISIBLE);
        bringToFront();
        refresh();
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190L).setInterpolator(DECEL).start();
    }

    public void close() {
        if (getVisibility() != VISIBLE) return;
        final int seq = ++animSeq;
        animate().cancel();
        animate().alpha(0f).scaleX(0.97f).scaleY(0.97f).setDuration(140L).setInterpolator(DECEL)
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
        setBackgroundColor(Color.argb(250, Color.red(th.bg), Color.green(th.bg), Color.blue(th.bg)));

        shell = new LinearLayout(ctx);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(16), dp(10), dp(16), dp(10));
        addView(shell, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setBackground(th.topAccentBorderBox(ctx, th.panel, th.border, th.accent, 3f));
        hdr.setPadding(dp(14), dp(8), dp(10), dp(8));

        LinearLayout hdrTxt = new LinearLayout(ctx);
        hdrTxt.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(ctx);
        title.setText(t("ASISTENTE DE VERIFICACI\u00D3N 100%", "100% VERIFICATION ASSISTANT"));
        title.setTextColor(th.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(ctx));
        title.setLetterSpacing(0.06f);
        hdrTxt.addView(title);

        subTv = new TextView(ctx);
        subTv.setText("PP4DAndroid v" + BuildConfig.VERSION_NAME + " \u00B7 PCSE00764 v1.00/v1.01 + FW 3.74 \u00B7 " + IniStore.BASE_DIR);
        subTv.setTextColor(th.textMuted);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        subTv.setTypeface(Typeface.MONOSPACE);
        hdrTxt.addView(subTv);
        hdr.addView(hdrTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = th.actionButton(ctx, "\u2715  " + t("CERRAR", "CLOSE"), false);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        closeBtn.setPadding(dp(11), dp(6), dp(11), dp(6));
        closeBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
            close();
        });
        hdr.addView(closeBtn);
        shell.addView(hdr);

        ScrollView sv = new ScrollView(ctx);
        bodyCol = new LinearLayout(ctx);
        bodyCol.setOrientation(LinearLayout.VERTICAL);
        bodyCol.setPadding(0, dp(8), 0, dp(4));
        sv.addView(bodyCol);
        shell.addView(sv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(th.box(th.panel, th.border, Math.max(1, dp(1))));
        bar.setPadding(dp(10), dp(7), dp(10), dp(7));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(8);

        statusTv = new TextView(ctx);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
        statusTv.setTypeface(PersonaTheme.fontBold(ctx));
        bar.addView(statusTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        bar.addView(barButton(th, t("REVERIFICAR", "RE-VERIFY"), false, () -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
            refresh();
        }), barBtnLp(6));

        bar.addView(barButton(th, t("IMPORTAR CARPETA", "IMPORT FOLDER"), false, () -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            cb.onImportFolder();
        }), barBtnLp(6));

        bar.addView(barButton(th, t("EXPORTAR LOGS .ZIP", "EXPORT LOGS .ZIP"), false, () -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            cb.onExportDiagnostics();
        }), barBtnLp(6));

        primaryBtn = barButton(th, t("CERRAR", "CLOSE"), true, () -> {
            DumpChecker dc = DumpChecker.inspect();
            if (dc.allReady) {
                close();
                cb.onLaunchGame();
            } else {
                UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
                close();
            }
        });
        bar.addView(primaryBtn, barBtnLp(8));
        shell.addView(bar, bLp);
    }

    private TextView barButton(PersonaTheme th, String label, boolean primary, Runnable onClick) {
        TextView btn = th.actionButton(getContext(), label, primary);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        btn.setPadding(dp(10), dp(7), dp(10), dp(7));
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private LinearLayout.LayoutParams barBtnLp(int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(leftDp);
        return lp;
    }

    public void refresh() {
        Context ctx = getContext();
        PersonaTheme th = cb.getTheme();
        boolean es = cb.isSpanish();
        DumpChecker dc = DumpChecker.inspect();
        List<DumpChecker.IntegrityItem> items = DumpChecker.runDeepVerify(es);
        setBackgroundColor(Color.argb(250, Color.red(th.bg), Color.green(th.bg), Color.blue(th.bg)));

        boolean spotless = dc.allReady
            && dc.issueCount == 0
            && dc.misplacedNotes.isEmpty()
            && dc.dlcEncryptedCount == 0
            && dc.dlcV101OnlyCount == 0
            && !dc.hasPfsContainer;

        bodyCol.removeAllViews();

        /* 1. Verdict Card */
        int vAccent = spotless ? th.ok : (dc.allReady ? th.warn : th.err);
        LinearLayout vCard = card(th, vAccent);
        LinearLayout vHdr = new LinearLayout(ctx);
        vHdr.setOrientation(LinearLayout.HORIZONTAL);
        vHdr.setGravity(Gravity.CENTER_VERTICAL);

        String vBadgeTxt = spotless ? "100% OK" : (dc.allReady ? "WARN" : t("BLOQUEADO", "BLOCKED"));
        int vBadgeBg = spotless ? Color.parseColor("#112D20")
            : (dc.allReady ? Color.parseColor("#3B2B0C") : Color.parseColor("#35141A"));
        vHdr.addView(th.badge(ctx, vBadgeTxt, vBadgeBg, vAccent, vAccent));

        TextView vTitle = new TextView(ctx);
        int shownIssues = dc.issueCount + (dc.misplacedNotes.isEmpty() ? 0 : 1);
        vTitle.setText(spotless
            ? t("100% VERIFICADO \u00B7 PCSE00764 " + (dc.isV101 ? "v1.01" : "v1.00"),
                "100% VERIFIED \u00B7 PCSE00764 " + (dc.isV101 ? "v1.01" : "v1.00"))
            : t(shownIssues + " PROBLEMA" + (shownIssues == 1 ? "" : "S") + " DETECTADO" + (shownIssues == 1 ? "" : "S"),
                shownIssues + " ISSUE" + (shownIssues == 1 ? "" : "S") + " DETECTED"));
        vTitle.setTextColor(vAccent);
        vTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        vTitle.setTypeface(PersonaTheme.fontExtraBold(ctx));
        LinearLayout.LayoutParams vtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        vtLp.leftMargin = dp(10);
        vHdr.addView(vTitle, vtLp);
        vCard.addView(vHdr);

        TextView vSub = new TextView(ctx);
        vSub.setText(spotless
            ? t("Cabeceras ELF/FSELF, nombres SceModuleInfo, PT_LOAD, CPK+@UTF, TROPHY.TRP y "
                + dc.dlcCount + " DLCs validados exactamente.",
                "ELF/FSELF headers, SceModuleInfo names, PT_LOAD bounds, CPK+@UTF, TROPHY.TRP and "
                + dc.dlcCount + " DLCs verified exactly.")
            : t("Sigue las soluciones guiadas de abajo para dejar tu dump al 100% antes de jugar.",
                "Follow the guided fixes below to reach 100% verification before launching."));
        vSub.setTextColor(th.textMuted);
        vSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f);
        vSub.setTypeface(PersonaTheme.fontRegular(ctx));
        vSub.setPadding(0, dp(5), 0, 0);
        vCard.addView(vSub);

        /* 2. Guided Fixes Card (only when anything needs attention) */
        if (!spotless) {
            LinearLayout fCard = card(th, th.warn);
            fCard.addView(th.sectionHeader(ctx, t("SOLUCIONES GUIADAS", "GUIDED FIXES")));

            if (!dc.hasStoragePerm) {
                addFixRow(fCard, th, th.err,
                    t("Sin permiso de almacenamiento", "Missing storage permission"),
                    t("Habilita el acceso total para leer /sdcard/PP4DAndroid/.",
                      "Enable all-files access so the app can read /sdcard/PP4DAndroid/."),
                    t("DAR PERMISO", "GRANT ACCESS"), true,
                    cb::onRequestStoragePerm);
            }
            if (!dc.misplacedNotes.isEmpty()) {
                addFixRow(fCard, th, th.warn,
                    t(dc.misplacedNotes.size() + " archivo(s) mal ubicado(s)",
                      dc.misplacedNotes.size() + " misplaced file(s)"),
                    dc.misplacedNotes.get(0),
                    t("MOVER AUTO", "AUTO-FIX"), true,
                    cb::onAutoFixMisplaced);
            }
            if (dc.hasEncryptedHint || dc.dlcEncryptedCount > 0 || dc.hasPfsContainer) {
                String encDesc = DumpChecker.buildEncryptedGuideText(
                    dc.encryptedFileDetails, dc.hasPfsContainer, es);
                addFixRow(fCard, th, th.err,
                    dc.hasPfsContainer
                        ? t("Contenido cifrado (contenedor PFS detectado)",
                            "Encrypted content (PFS container detected)")
                        : (dc.dlcEncryptedCount > 0
                            ? t("Contenido cifrado (" + dc.dlcEncryptedCount + " DLC(s))",
                                "Encrypted content (" + dc.dlcEncryptedCount + " DLC(s))")
                            : t("Archivos cifrados detectados", "Encrypted files detected")),
                    encDesc,
                    t("IMPORTAR CARPETA", "IMPORT FOLDER"), true,
                    cb::onImportFolder);
            }
            if (dc.dlcV101OnlyCount > 0) {
                addFixRow(fCard, th, th.warn,
                    t(dc.dlcV101OnlyCount + " DLC(s) exclusivos de v1.01",
                      dc.dlcV101OnlyCount + " v1.01-only DLC(s)"),
                    t("Tu juego base es v1.00. Para activar todos los DLCs copia el overlay v1.01 (eboot.bin + data/patch.cpk) en patch/PCSE00764/.",
                      "Base game is v1.00. To enable all DLCs copy the v1.01 overlay (eboot.bin + data/patch.cpk) into patch/PCSE00764/."),
                    t("IMPORTAR CARPETA", "IMPORT FOLDER"), false,
                    cb::onImportFolder);
            }
            if (dc.isV101 && dc.patchCpkStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    "patch.cpk (v1.01)",
                    t("El eboot.bin v1.01 requiere data/patch.cpk descifrado (CPK+@UTF, ~481 MB).",
                      "v1.01 eboot.bin requires decrypted data/patch.cpk (CPK+@UTF, ~481 MB)."),
                    t("IMP patch.cpk", "IMP patch.cpk"), true,
                    () -> cb.onImportFile(SetupWizardOverlay.REQ_IMPORT_PATCH_CPK));
            }
            if (dc.ebootStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    "eboot.bin",
                    dc.hasWrongEbootVersion
                        ? t("Versi\u00F3n incompatible. Requiere PCSE00764 US v1.00 o v1.01 descifrado (xrd722_psp2_master).",
                            "Incompatible version. Needs decrypted PCSE00764 US v1.00 or v1.01 (xrd722_psp2_master).")
                        : t("Falta o est\u00E1 cifrado/truncado. Importa eboot.bin descifrado (ELF/FSELF).",
                            "Missing, encrypted or truncated. Import decrypted eboot.bin (ELF/FSELF)."),
                    t("IMP eboot.bin", "IMP eboot.bin"), true,
                    () -> cb.onImportFile(SetupWizardOverlay.REQ_IMPORT_EBOOT));
            }
            if (dc.cpkStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    "data.cpk",
                    t("Debe ser CPK+@UTF descifrado >= 1.68 GB (~1.69 GB).", "Must be decrypted CPK+@UTF >= 1.68 GB (~1.69 GB)."),
                    t("IMP data.cpk", "IMP data.cpk"), false,
                    () -> cb.onImportFile(SetupWizardOverlay.REQ_IMPORT_CPK));
            }
            if (dc.vitaCpkStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    "vita.cpk",
                    t("Debe ser CPK+@UTF descifrado >= 1.40 GB (~1.42 GB).", "Must be decrypted CPK+@UTF >= 1.40 GB (~1.42 GB)."),
                    t("IMP vita.cpk", "IMP vita.cpk"), false,
                    () -> cb.onImportFile(SetupWizardOverlay.REQ_IMPORT_VITA_CPK));
            }
            if (dc.paramSfoStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    "param.sfo",
                    t("Debe ser PSF descifrado de PCSE00764 US v01.00 o v01.01 acorde al eboot.bin.",
                      "Must be decrypted PSF for PCSE00764 US v01.00 or v01.01 matching eboot.bin."),
                    t("IMP param.sfo", "IMP param.sfo"), false,
                    () -> cb.onImportFile(SetupWizardOverlay.REQ_IMPORT_PARAM_SFO));
            }
            if (dc.libcStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    "libc.suprx",
                    t("Requiere m\u00F3dulo SceLibc descifrado (ELF/FSELF) del dump.",
                      "Needs decrypted SceLibc module (ELF/FSELF) from your dump."),
                    t("IMP libc.suprx", "IMP libc.suprx"), false,
                    () -> cb.onImportFile(SetupWizardOverlay.REQ_IMPORT_LIBC));
            }
            if (dc.libfios2Status != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    "libfios2.suprx",
                    t("Requiere m\u00F3dulo SceLibFios2 descifrado (ELF/FSELF) del dump.",
                      "Needs decrypted SceLibFios2 module (ELF/FSELF) from your dump."),
                    t("IMP libfios2", "IMP libfios2"), false,
                    () -> cb.onImportFile(SetupWizardOverlay.REQ_IMPORT_LIBFIOS2));
            }
            if (dc.gxmStatus != DumpChecker.IntegrityItem.STATUS_OK || dc.gpuStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.err,
                    t("M\u00F3dulos FW 3.74 (SceGxm / SceGpuEs4User)", "FW 3.74 modules (SceGxm / SceGpuEs4User)"),
                    t("Importa PSVUPDAT.PUP / PSP2UPDAT.PUP oficial (FW 3.74) para extraer ambos ELF autom\u00E1ticamente.",
                      "Import official PSVUPDAT.PUP / PSP2UPDAT.PUP (FW 3.74) to extract both ELFs automatically."),
                    t("EXTRAER PUP", "EXTRACT PUP"), true,
                    cb::onImportPup);
            }
            if (dc.trophyTrpStatus != DumpChecker.IntegrityItem.STATUS_OK) {
                addFixRow(fCard, th, th.warn,
                    "TROPHY.TRP",
                    t("Falta o est\u00E1 cifrado/truncado (~3.3 MB). Usa el importador de carpeta descifrada.",
                      "Missing, encrypted or truncated (~3.3 MB). Use the decrypted folder importer."),
                    t("IMPORTAR CARPETA", "IMPORT FOLDER"), false,
                    cb::onImportFolder);
            }
            if (dc.hasTruncatedHint || dc.hasWrongModuleHint) {
                addFixRow(fCard, th, th.warn,
                    t("Dump truncado o m\u00F3dulos cruzados", "Truncated dump or mismatched modules"),
                    t("Vuelve a copiar los archivos afectados desde tu dump legal PCSE00764 US verificando el tama\u00F1o.",
                      "Re-copy the flagged files from your legal PCSE00764 US dump and verify file sizes."),
                    t("EXPORTAR LOGS", "EXPORT LOGS"), false,
                    cb::onExportDiagnostics);
            }
        }

        /* 3. Exact 100% Technical Checklist Card */
        LinearLayout cCard = card(th, spotless ? th.ok : th.accent2);
        cCard.addView(th.sectionHeader(ctx, t("CHECKLIST T\u00C9CNICO 100%", "100% TECHNICAL CHECKLIST")));
        for (DumpChecker.IntegrityItem it : items) {
            addChecklistRow(cCard, th, it);
        }

        bodyCol.animate().cancel();
        bodyCol.setAlpha(0f);
        bodyCol.setTranslationY(dp(8));
        bodyCol.animate().alpha(1f).translationY(0f).setDuration(160L).setInterpolator(DECEL).start();

        String acc = GamepadUtils.acceptGlyph(cb.getPromptPref());
        primaryBtn.setText(dc.allReady
            ? t("\u25B6  JUGAR AHORA [" + acc + "]", "\u25B6  PLAY NOW [" + acc + "]")
            : t("CERRAR", "CLOSE"));
        statusTv.setText(spotless
            ? t("Dump 100% verificado.", "Dump 100% verified.")
            : (dc.allReady
                ? t("Listo para jugar (hay avisos).", "Ready to play (with warnings).")
                : t("Corrige los bloqueos antes de jugar.", "Fix blocking items before launching.")));
        statusTv.setTextColor(vAccent);
    }

    private LinearLayout card(PersonaTheme th, int accentCol) {
        LinearLayout c = new LinearLayout(getContext());
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(th.topAccentBox(getContext(), th.panel, accentCol));
        c.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        bodyCol.addView(c, lp);
        return c;
    }

    private void addFixRow(LinearLayout parent, PersonaTheme th, int accentCol,
                           String title, String desc, String btnLabel, boolean primary, Runnable onClick) {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(th.box(th.panelAlt, th.border, Math.max(1, dp(1))));
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(6);

        LinearLayout txt = new LinearLayout(ctx);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView k = new TextView(ctx);
        k.setText(title);
        k.setTextColor(accentCol);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        k.setTypeface(PersonaTheme.fontBold(ctx));
        txt.addView(k);
        TextView d = new TextView(ctx);
        d.setText(desc);
        d.setTextColor(th.textMuted);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        d.setTypeface(PersonaTheme.fontRegular(ctx));
        txt.addView(d);
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = th.actionButton(ctx, btnLabel, primary);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        btn.setPadding(dp(9), dp(6), dp(9), dp(6));
        btn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            onClick.run();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        row.addView(btn, blp);
        parent.addView(row, rLp);
    }

    private void addChecklistRow(LinearLayout parent, PersonaTheme th, DumpChecker.IntegrityItem it) {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        String tag;
        int fg;
        int bg;
        if (it.status == DumpChecker.IntegrityItem.STATUS_OK) {
            tag = "OK"; fg = th.ok; bg = Color.parseColor("#112D20");
        } else if (it.state == DumpChecker.ContentState.CIFRADO) {
            tag = t("CIFRADO", "ENCRYPT"); fg = th.err; bg = Color.parseColor("#35141A");
        } else if (it.status == DumpChecker.IntegrityItem.STATUS_WARN) {
            tag = "WARN"; fg = th.warn; bg = Color.parseColor("#3B2B0C");
        } else if (it.status == DumpChecker.IntegrityItem.STATUS_OPTIONAL) {
            tag = t("OPC", "OPT"); fg = th.accent2; bg = Color.parseColor("#0D2630");
        } else {
            tag = t("AUSENTE", "MISSING"); fg = th.err; bg = Color.parseColor("#35141A");
        }
        TextView badge = th.badge(ctx, tag, bg, fg, fg);
        row.addView(badge, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout txt = new LinearLayout(ctx);
        txt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);

        TextView k = new TextView(ctx);
        k.setText(it.name);
        k.setTextColor(th.ivory);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        k.setTypeface(PersonaTheme.fontBold(ctx));
        txt.addView(k);

        TextView d = new TextView(ctx);
        String statePrefix = it.state == DumpChecker.ContentState.CIFRADO
            ? ("[CIFRADO" + (it.encryptionReason.isEmpty() ? "" : (": " + it.encryptionReason)) + "] ")
            : (it.status == DumpChecker.IntegrityItem.STATUS_OK && it.state == DumpChecker.ContentState.EN_CLARO
                ? "[EN_CLARO] " : "");
        d.setText(it.relPath + " \u2014 " + statePrefix + it.detail);
        d.setTextColor(it.state == DumpChecker.ContentState.CIFRADO || it.status == DumpChecker.IntegrityItem.STATUS_MISSING
            ? th.err
            : (it.status == DumpChecker.IntegrityItem.STATUS_WARN ? th.warn : th.textMuted));
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        d.setTypeface(Typeface.MONOSPACE);
        txt.addView(d);

        row.addView(txt, tlp);
        parent.addView(row);
        parent.addView(th.dividerH(ctx));
    }
}
