package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public final class InGameMenuOverlay extends FrameLayout {
    public interface Listener {
        void onOverlayVisibilityChanged(boolean open);
        void onConfirmExit();
        void onSyncAutoHide();
        void onPerfHudChanged();
        void onOpenLayoutEditor();
        void onCheatsChanged();
        void onApplySaveCheat(int action);
    }

    private static final int STATE_HIDDEN = 0;
    private static final int STATE_BACK_DOCK = 1;
    private static final int STATE_QUICK_MENU = 2;
    private static final int STATE_EXIT_CONFIRM = 3;

    private static final int QTAB_SETTINGS = 0;
    private static final int QTAB_PAD = 1;
    private static final int QTAB_PERF = 2;
    private static final int QTAB_CHEATS = 3;

    private final IniStore ini;
    private final TouchOverlayView touchOverlay;
    private final Listener listener;
    private PersonaTheme theme;

    private int state = STATE_HIDDEN;
    private int quickTab = QTAB_PAD;
    private boolean quickLeft = true;
    private int insetL, insetT, insetR, insetB;
    private String lastDebugRaw = "";

    private LinearLayout backDock;
    private LinearLayout quickCard;
    private LinearLayout exitCard;

    private TextView dockPadBtn;
    private TextView dockHudBtn;
    private TextView quickSideBtn;
    private TextView quickMetaTv;
    private TextView[] quickTabBtns = new TextView[4];
    private FrameLayout quickBody;
    private TextView perfLogTv;
    private TextView exitCancelBtn;

    public InGameMenuOverlay(Context ctx, IniStore ini, TouchOverlayView touchOverlay, Listener listener) {
        super(ctx);
        this.ini = ini;
        this.touchOverlay = touchOverlay;
        this.listener = listener;
        this.theme = PersonaTheme.byId(ini.getStr("theme", "midnight"));
        this.quickLeft = !"right".equals(ini.getStr("qm_side", "left"));

        setBackgroundColor(Color.parseColor("#B407060C"));
        setVisibility(GONE);
        setClickable(true);
        setFocusable(true);
        setOnClickListener(v -> {
            if (state == STATE_BACK_DOCK || state == STATE_QUICK_MENU) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.BACK);
                hideAll();
            } else if (state == STATE_EXIT_CONFIRM) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.BACK);
                showBackDock();
            }
        });

        rebuildUi();
    }

    private boolean es() {
        return ini == null || ini.isSpanish();
    }

    private String t(String esTxt, String enTxt) {
        return es() ? esTxt : enTxt;
    }

    private int dp(float v) {
        return PersonaTheme.dp(getContext(), v);
    }

    public boolean isOpen() {
        return state != STATE_HIDDEN;
    }

    public void setSafeInsets(int l, int t, int r, int b) {
        insetL = l;
        insetT = t;
        insetR = r;
        insetB = b;
        applySafeMargins();
    }

    private void applySafeMargins() {
        if (backDock != null && backDock.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) backDock.getLayoutParams();
            lp.leftMargin = Math.max(dp(16), insetL);
            lp.rightMargin = Math.max(dp(16), insetR);
            lp.bottomMargin = Math.max(dp(12), insetB);
            backDock.setLayoutParams(lp);
        }
        if (quickCard != null) {
            int pl = quickLeft ? Math.max(dp(14), insetL) : dp(14);
            int pr = quickLeft ? dp(14) : Math.max(dp(14), insetR);
            quickCard.setPadding(pl, Math.max(dp(6), insetT), pr, Math.max(dp(6), insetB));
        }
    }

    public boolean handleBack() {
        if (state == STATE_HIDDEN) {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
            showBackDock();
            return true;
        }
        if (state == STATE_QUICK_MENU || state == STATE_EXIT_CONFIRM) {
            UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.BACK);
            showBackDock();
            return true;
        }
        UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.BACK);
        hideAll();
        return true;
    }

    public void syncHudToggleLabel() {
        if (dockHudBtn != null) {
            boolean hidden = touchOverlay.isUserHiddenHud();
            dockHudBtn.setText(hidden ? "HUD: OFF" : "HUD: ON");
        }
    }

    public void syncPadModeLabel() {
        if (dockPadBtn != null) {
            dockPadBtn.setText(t("MANDO: ", "PAD: ") + touchOverlay.getModeLabel());
        }
        syncHudToggleLabel();
        if (state == STATE_QUICK_MENU && quickTab == QTAB_PAD) {
            renderQuickTab();
        }
    }

    public void updateTelemetry(String raw) {
        lastDebugRaw = (raw != null) ? raw.trim() : "";
        if (quickMetaTv != null) {
            quickMetaTv.setText(formatTelemetry(lastDebugRaw));
        }
    }

    private String formatTelemetry(String raw) {
        if (raw == null || raw.isEmpty()) return "VULKAN \u00B7 ARM64 \u00B7 -- FPS";
        return raw.replace("|", "\u00B7").replaceAll("\\s+", " ").trim();
    }

    private void notifyVisibility(boolean open) {
        if (listener != null) listener.onOverlayVisibilityChanged(open);
    }

    public void showBackDock() {
        boolean wasHidden = (state == STATE_HIDDEN);
        state = STATE_BACK_DOCK;
        setVisibility(VISIBLE);
        bringToFront();
        if (dockPadBtn != null) {
            dockPadBtn.setText(t("MANDO: ", "PAD: ") + touchOverlay.getModeLabel());
        }
        syncHudToggleLabel();
        quickCard.setVisibility(GONE);
        exitCard.setVisibility(GONE);
        backDock.setVisibility(VISIBLE);
        backDock.requestFocus();
        if (wasHidden) notifyVisibility(true);
    }

    public void showQuickMenu() {
        boolean wasHidden = (state == STATE_HIDDEN);
        state = STATE_QUICK_MENU;
        setVisibility(VISIBLE);
        bringToFront();
        backDock.setVisibility(GONE);
        exitCard.setVisibility(GONE);
        if (quickMetaTv != null) quickMetaTv.setText(formatTelemetry(lastDebugRaw));
        renderQuickTab();

        quickCard.setVisibility(VISIBLE);
        quickCard.setAlpha(0f);
        quickCard.setTranslationX(quickLeft ? -dp(44) : dp(44));
        quickCard.animate().alpha(1f).translationX(0f).setDuration(160).start();
        if (wasHidden) notifyVisibility(true);
    }

    public void showExitConfirm() {
        boolean wasHidden = (state == STATE_HIDDEN);
        state = STATE_EXIT_CONFIRM;
        setVisibility(VISIBLE);
        bringToFront();
        backDock.setVisibility(GONE);
        quickCard.setVisibility(GONE);
        exitCard.setVisibility(VISIBLE);
        if (exitCancelBtn != null) exitCancelBtn.requestFocus();
        if (wasHidden) notifyVisibility(true);
    }

    public void hideAll() {
        if (state == STATE_HIDDEN) return;
        state = STATE_HIDDEN;
        backDock.setVisibility(GONE);
        quickCard.setVisibility(GONE);
        exitCard.setVisibility(GONE);
        setVisibility(GONE);
        notifyVisibility(false);
    }

    private void rebuildUi() {
        int prevState = state;
        removeAllViews();
        buildBackDock();
        buildQuickMenuCard();
        buildExitConfirmCard();
        applySafeMargins();

        if (prevState == STATE_BACK_DOCK) showBackDock();
        else if (prevState == STATE_QUICK_MENU) showQuickMenu();
        else if (prevState == STATE_EXIT_CONFIRM) showExitConfirm();
    }

    /* ---------------- LAYER 1: BOTTOM BACK MENU DOCK ---------------- */
    private void buildBackDock() {
        Context ctx = getContext();
        backDock = new LinearLayout(ctx);
        backDock.setOrientation(LinearLayout.HORIZONTAL);
        backDock.setGravity(Gravity.CENTER_VERTICAL);
        backDock.setBackground(theme.topAccentBorderBox(ctx, theme.panel, theme.border, theme.accent, 3f));
        backDock.setPadding(dp(12), dp(12), dp(12), dp(10));
        backDock.setClickable(true);
        backDock.setVisibility(GONE);

        String backSym = GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto"));
        TextView resumeBtn = theme.actionButton(ctx, t("\u25B6  REANUDAR [" + backSym + "]", "\u25B6  RESUME [" + backSym + "]"), true);
        resumeBtn.setMinimumHeight(dp(48));
        resumeBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
            hideAll();
        });
        backDock.addView(resumeBtn, dockBtnLp(0, 1.05f));

        TextView quickBtn = theme.actionButton(ctx, t("MEN\u00DA R\u00C1PIDO", "QUICK MENU"), false);
        quickBtn.setMinimumHeight(dp(48));
        quickBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            showQuickMenu();
        });
        backDock.addView(quickBtn, dockBtnLp(dp(6), 1.05f));

        dockPadBtn = theme.actionButton(ctx, t("MANDO: ", "PAD: ") + touchOverlay.getModeLabel(), false);
        dockPadBtn.setMinimumHeight(dp(48));
        dockPadBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
            touchOverlay.cycleMode();
            ini.putInt("pad_mode", touchOverlay.getMode());
            ini.save();
            dockPadBtn.setText(t("MANDO: ", "PAD: ") + touchOverlay.getModeLabel());
        });
        backDock.addView(dockPadBtn, dockBtnLp(dp(6), 0.98f));

        dockHudBtn = theme.actionButton(ctx, touchOverlay.isUserHiddenHud() ? "HUD: OFF" : "HUD: ON", false);
        dockHudBtn.setMinimumHeight(dp(48));
        dockHudBtn.setOnClickListener(v -> {
            boolean nextHide = !touchOverlay.isUserHiddenHud();
            touchOverlay.setUserHiddenHud(nextHide);
            ini.putInt("user_hide_hud", nextHide ? 1 : 0);
            ini.save();
            UiSfxPlayer.play(ctx, nextHide ? UiSfxPlayer.Sfx.TOGGLE_OFF : UiSfxPlayer.Sfx.TOGGLE_ON);
            syncHudToggleLabel();
        });
        backDock.addView(dockHudBtn, dockBtnLp(dp(6), 0.80f));

        TextView exitBtn = theme.dangerButton(ctx, t("SALIR", "EXIT"), false);
        exitBtn.setMinimumHeight(dp(48));
        exitBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.ALERT);
            showExitConfirm();
        });
        backDock.addView(exitBtn, dockBtnLp(dp(6), 0.72f));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        lp.width = Math.min(dp(700), Math.round(dm.widthPixels * 0.94f));
        addView(backDock, lp);
    }

    private LinearLayout.LayoutParams dockBtnLp(int leftMargin, float weight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), weight);
        lp.leftMargin = leftMargin;
        return lp;
    }

    /* ---------------- LAYER 2: SIDE-ANCHORED QUICK MENU DRAWER ---------------- */
    private void buildQuickMenuCard() {
        Context ctx = getContext();
        quickCard = new LinearLayout(ctx);
        quickCard.setOrientation(LinearLayout.VERTICAL);
        quickCard.setBackground(theme.topAccentBorderBox(ctx, theme.panel, theme.border, theme.accent, 3f));
        quickCard.setClickable(true);
        quickCard.setVisibility(GONE);

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(0, 0, 0, dp(3));

        TextView title = new TextView(ctx);
        title.setText(t("MEN\u00DA R\u00C1PIDO", "QUICK MENU"));
        title.setTextColor(theme.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        title.setTypeface(PersonaTheme.fontExtraBold(ctx));
        title.setLetterSpacing(0.06f);
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        quickSideBtn = theme.actionButton(ctx, sideLabel(), false);
        quickSideBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        quickSideBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        quickSideBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
            quickLeft = !quickLeft;
            ini.put("qm_side", quickLeft ? "left" : "right");
            ini.save();
            quickSideBtn.setText(sideLabel());
            if (quickCard.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) quickCard.getLayoutParams();
                flp.gravity = quickLeft ? Gravity.START : Gravity.END;
                quickCard.setLayoutParams(flp);
            }
            applySafeMargins();
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        sLp.rightMargin = dp(6);
        hdr.addView(quickSideBtn, sLp);

        String qBackSym = GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto"));
        TextView qResume = theme.actionButton(ctx, t("REANUDAR [" + qBackSym + "]", "RESUME [" + qBackSym + "]"), true);
        qResume.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        qResume.setPadding(dp(10), dp(4), dp(10), dp(4));
        qResume.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
            hideAll();
        });
        hdr.addView(qResume, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));
        quickCard.addView(hdr);

        quickMetaTv = new TextView(ctx);
        quickMetaTv.setText(formatTelemetry(lastDebugRaw));
        quickMetaTv.setTextColor(theme.accent2);
        quickMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        quickMetaTv.setTypeface(Typeface.MONOSPACE);
        quickMetaTv.setSingleLine(true);
        quickMetaTv.setEllipsize(TextUtils.TruncateAt.END);
        quickMetaTv.setGravity(Gravity.CENTER);
        quickMetaTv.setPadding(dp(8), dp(2), dp(8), dp(2));
        quickMetaTv.setBackground(theme.boxRounded(theme.bg, theme.border, Math.max(1, dp(1)), dp(2)));
        quickCard.addView(quickMetaTv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout tabs = new LinearLayout(ctx);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabsLp.topMargin = dp(3);
        String[] tabNames = { t("AJUSTES", "SETTINGS"), t("MANDO", "PAD"), "PERF", t("TRUCOS", "CHEATS") };
        for (int i = 0; i < 4; i++) {
            final int ti = i;
            TextView tb = new TextView(ctx);
            tb.setText(tabNames[i]);
            tb.setGravity(Gravity.CENTER);
            tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
            tb.setTypeface(PersonaTheme.fontBold(ctx));
            tb.setLetterSpacing(0.06f);
            tb.setPadding(dp(4), dp(5), dp(4), dp(5));
            tb.setClickable(true);
            tb.setFocusable(true);
            tb.setOnClickListener(v -> {
                if (quickTab != ti) {
                    quickTab = ti;
                    UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.TAB);
                    renderQuickTab();
                }
            });
            quickTabBtns[i] = tb;
            tabs.addView(tb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        quickCard.addView(tabs, tabsLp);
        quickCard.addView(theme.dividerH(ctx));

        quickBody = new FrameLayout(ctx);
        quickCard.addView(quickBody, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int qw = Math.min(dp(360), Math.round(dm.widthPixels * 0.54f));
        FrameLayout.LayoutParams qlp = new FrameLayout.LayoutParams(
            qw, ViewGroup.LayoutParams.MATCH_PARENT, quickLeft ? Gravity.START : Gravity.END);
        addView(quickCard, qlp);
    }

    private String sideLabel() {
        return quickLeft ? t("\u21C4 Der", "\u21C4 R") : t("\u21C4 Izq", "\u21C4 L");
    }

    private void renderQuickTab() {
        Context ctx = getContext();
        for (int i = 0; i < 4; i++) {
            boolean act = (i == quickTab);
            quickTabBtns[i].setTextColor(act ? theme.accent : theme.textMuted);
            quickTabBtns[i].setBackground(act
                ? theme.topAccentBorderBox(ctx, theme.panelAlt, theme.border, theme.accent, 2f)
                : null);
        }
        quickBody.removeAllViews();

        ScrollView sv = new ScrollView(ctx);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(4), 0, dp(2));

        if (quickTab == QTAB_PAD) {
            buildQuickPadPane(col);
        } else if (quickTab == QTAB_SETTINGS) {
            buildQuickSettingsPane(col);
        } else if (quickTab == QTAB_PERF) {
            buildQuickPerfPane(col);
        } else {
            buildQuickCheatsPane(col);
        }

        sv.addView(col);
        quickBody.addView(sv, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void buildQuickPadPane(LinearLayout col) {
        Context ctx = getContext();

        /* MODO TACTIL segmented row */
        TextView mLbl = new TextView(ctx);
        mLbl.setText(t("TIPO DE CONTROL T\u00C1CTIL", "TOUCH CONTROL TYPE"));
        mLbl.setTextColor(theme.textMuted);
        mLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        mLbl.setTypeface(PersonaTheme.fontBold(ctx));
        mLbl.setLetterSpacing(0.06f);
        col.addView(mLbl);

        LinearLayout seg = new LinearLayout(ctx);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = dp(4);
        int curMode = touchOverlay.getMode();
        String[] mLabels = { "CLASSIC", "DUAL \u2605", "RING", "OFF" };
        final TextView[] segBtns = new TextView[4];
        for (int i = 0; i < 4; i++) {
            final int mv = i;
            boolean sel = (curMode == i);
            TextView b = new TextView(ctx);
            b.setText(mLabels[i]);
            b.setGravity(Gravity.CENTER);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            b.setTypeface(PersonaTheme.fontBold(ctx));
            b.setTextColor(sel ? theme.accentText : theme.textMuted);
            b.setBackground(theme.focusableButtonBg(ctx,
                sel ? theme.accent : theme.panelAlt,
                sel ? theme.accent : theme.border,
                sel ? theme.ivory : theme.accent2, 2f));
            b.setPadding(dp(4), dp(4), dp(4), dp(4));
            b.setClickable(true);
            b.setFocusable(true);
            segBtns[i] = b;
            b.setOnClickListener(v -> {
                UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
                touchOverlay.setMode(mv);
                ini.putInt("pad_mode", mv);
                ini.save();
                for (int j = 0; j < 4; j++) {
                    boolean js = (j == mv);
                    segBtns[j].setTextColor(js ? theme.accentText : theme.textMuted);
                    segBtns[j].setBackground(theme.focusableButtonBg(ctx,
                        js ? theme.accent : theme.panelAlt,
                        js ? theme.accent : theme.border,
                        js ? theme.ivory : theme.accent2, 2f));
                }
                if (dockPadBtn != null) dockPadBtn.setText(t("MANDO: ", "PAD: ") + touchOverlay.getModeLabel());
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(28), 1f);
            if (i > 0) blp.leftMargin = dp(4);
            seg.addView(b, blp);
        }
        col.addView(seg, segLp);
        addSpacerDivider(col);

        /* Opacity slider */
        LinearLayout opRow = new LinearLayout(ctx);
        opRow.setOrientation(LinearLayout.HORIZONTAL);
        opRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView opLbl = rowLabel(t("OPACIDAD BOTONES", "BUTTON OPACITY"));
        opRow.addView(opLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView opVal = new TextView(ctx);
        opVal.setText(touchOverlay.getOpacityPct() + "%");
        opVal.setTextColor(theme.ivory);
        opVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        opVal.setTypeface(Typeface.MONOSPACE);
        opRow.addView(opVal);
        col.addView(opRow);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(16); // 20..100 step 5
        int curOp = Math.max(20, Math.min(100, touchOverlay.getOpacityPct()));
        sb.setProgress(Math.round((curOp - 20) / 5f));
        sb.setProgressTintList(ColorStateList.valueOf(theme.accent));
        sb.setThumbTintList(ColorStateList.valueOf(theme.accent));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 20 + progress * 5;
                opVal.setText(pct + "%");
                touchOverlay.setOpacityPct(pct);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int pct = 20 + seekBar.getProgress() * 5;
                ini.putInt("touch_opacity", pct);
                ini.save();
            }
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(1);
        sb.setPadding(dp(8), 0, dp(8), 0);
        col.addView(sb, sbLp);
        addSpacerDivider(col);

        /* Live Touch Layout Editor trigger */
        TextView editBtn = theme.actionButton(ctx,
            t("\u270E  EDITAR POSICI\u00D3N / TAMA\u00D1O (SCR / RING / CLASSIC)", "\u270E  EDIT POSITION / SIZE (SCR / RING / CLASSIC)"), false);
        editBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        editBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        editBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            hideAll();
            if (listener != null) listener.onOpenLayoutEditor();
        });
        LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(30));
        edLp.bottomMargin = dp(2);
        col.addView(editBtn, edLp);
        addSpacerDivider(col);

        /* Toggles (in-place, zero scroll reset) */
        addToggleRow(col, t("OCULTAR BOTONES HUD (\u270E/\u2715)", "HIDE HUD BUTTONS (\u270E/\u2715)"),
            touchOverlay.isPillHidden(),
            next -> {
                touchOverlay.setPillHidden(next);
                ini.putInt("pad_hide_pill", next ? 1 : 0);
                ini.save();
            });
        addSpacerDivider(col);

        addToggleRow(col, t("AUTO-OCULTAR CON MANDO", "AUTO-HIDE WITH GAMEPAD"),
            ini.getInt("pad_autohide", 1) != 0,
            next -> {
                ini.putInt("pad_autohide", next ? 1 : 0);
                ini.save();
                if (listener != null) listener.onSyncAutoHide();
            });
        addSpacerDivider(col);

        addToggleRow(col, t("M\u00C9TRICAS EN PANTALLA (HUD)", "ON-SCREEN METRICS (HUD)"),
            ini.getInt("debug_hud", 1) != 0 && !"off".equals(ini.getStr("perf_hud_style", "compact")),
            next -> {
                ini.putInt("debug_hud", next ? 1 : 0);
                if (next && "off".equals(ini.getStr("perf_hud_style", "compact"))) {
                    ini.put("perf_hud_style", "compact");
                }
                ini.save();
                touchOverlay.setDebugHudEnabled(next);
                if (listener != null) listener.onPerfHudChanged();
            });
        addSpacerDivider(col);

        addToggleRow(col, t("FMV 30 FPS SUAVE", "SMOOTH 30 FPS FMV"),
            ini.getInt("movie_30", 1) != 0,
            next -> {
                ini.putInt("movie_30", next ? 1 : 0);
                ini.save();
            });
        addSpacerDivider(col);

        TextView exitBtn = theme.dangerButton(ctx, t("SALIR AL LAUNCHER", "EXIT TO LAUNCHER"), false);
        exitBtn.setPadding(dp(12), dp(5), dp(12), dp(5));
        exitBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.ALERT);
            showExitConfirm();
        });
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(34));
        exLp.topMargin = dp(2);
        col.addView(exitBtn, exLp);
    }

    private void buildQuickSettingsPane(LinearLayout col) {
        Context ctx = getContext();
        addMiniChoiceRow(col, t("Tema men\u00FA", "Menu Theme"),
            new String[] { "MID", "VELVET", "MONO" },
            new String[] { "midnight", "velvet", "mono" }, "theme", "midnight",
            () -> {
                theme = PersonaTheme.byId(ini.getStr("theme", "midnight"));
                rebuildUi();
            });
        addMiniChoiceRow(col, t("Escala (pr\u00F3x. inicio)", "Scale (next boot)"),
            new String[] { "1x", "2x" }, new String[] { "1", "2" }, "render_scale", "1", null);
        addMiniChoiceRow(col, t("FPS objetivo (pr\u00F3x.)", "Target FPS (next)"),
            new String[] { "30", "60" }, new String[] { "30", "60" }, "frame_rate", "60", null);
        addMiniChoiceRow(col, t("FXAA 3.11 (pr\u00F3x.)", "FXAA 3.11 (next)"),
            new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "post_aa", "0", null);

        TextView note = new TextView(ctx);
        note.setText(t(
            "Los cambios de escala, FPS y FXAA se aplican al reiniciar el juego desde el launcher.",
            "Scale, FPS and FXAA changes apply on next game launch."));
        note.setTextColor(theme.textMuted);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        note.setTypeface(PersonaTheme.fontRegular(ctx));
        note.setPadding(0, dp(8), 0, 0);
        col.addView(note);

        TextView exitBtn = theme.dangerButton(ctx, t("SALIR AL LAUNCHER", "EXIT TO LAUNCHER"), false);
        exitBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.ALERT);
            showExitConfirm();
        });
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        exLp.topMargin = dp(12);
        col.addView(exitBtn, exLp);
    }

    private void buildQuickPerfPane(LinearLayout col) {
        Context ctx = getContext();

        TextView mHdr = new TextView(ctx);
        mHdr.setText(t("M\u00C9TRICAS PDG3 EN PANTALLA", "ON-SCREEN PDG3 METRICS"));
        mHdr.setTextColor(theme.accent);
        mHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        mHdr.setTypeface(PersonaTheme.fontBold(ctx));
        mHdr.setLetterSpacing(0.06f);
        col.addView(mHdr);

        addMiniChoiceRow(col, t("Estilo", "Style"),
            new String[] { "OFF", "FPS", t("COMP", "COMP"), "FULL" },
            new String[] { "off", "fps", "compact", "detailed" },
            "perf_hud_style", "compact",
            () -> {
                boolean on = !"off".equals(ini.getStr("perf_hud_style", "compact"));
                ini.putInt("debug_hud", on ? 1 : 0);
                ini.save();
                touchOverlay.setDebugHudEnabled(on);
                if (listener != null) listener.onPerfHudChanged();
            });
        addMiniChoiceRow(col, t("Posici\u00F3n", "Position"),
            new String[] { t("IZQ", "L"), t("CEN", "C"), t("DER", "R") },
            new String[] { "0", "1", "2" },
            "perf_hud_pos", "0",
            () -> {
                if (listener != null) listener.onPerfHudChanged();
            });
        addMiniChoiceRow(col, t("Tama\u00F1o", "Size"),
            new String[] { t("PEQ", "S"), "MED", t("GRA", "L") },
            new String[] { "0", "1", "2" },
            "perf_hud_size", "1",
            () -> {
                if (listener != null) listener.onPerfHudChanged();
            });

        /* Background opacity: presets + manual SeekBar */
        final TextView bgVal = new TextView(ctx);
        int curBg = Math.max(0, Math.min(100, ini.getInt("perf_hud_bg", 80)));
        bgVal.setText(curBg + "%");
        bgVal.setTextColor(theme.ivory);
        bgVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        bgVal.setTypeface(Typeface.MONOSPACE);

        final SeekBar bgBar = new SeekBar(ctx);
        bgBar.setMax(20); // 0..100 step 5
        bgBar.setProgress(Math.round(curBg / 5f));
        bgBar.setProgressTintList(ColorStateList.valueOf(theme.accent));
        bgBar.setThumbTintList(ColorStateList.valueOf(theme.accent));

        addMiniChoiceRow(col, t("Fondo", "Background"),
            new String[] { "0%", "40%", "70%", "85%" },
            new String[] { "0", "40", "70", "85" },
            "perf_hud_bg", "80",
            () -> {
                int pct = Math.max(0, Math.min(100, ini.getInt("perf_hud_bg", 80)));
                bgVal.setText(pct + "%");
                bgBar.setProgress(Math.round(pct / 5f));
                if (listener != null) listener.onPerfHudChanged();
            });

        LinearLayout bgRow = new LinearLayout(ctx);
        bgRow.setOrientation(LinearLayout.HORIZONTAL);
        bgRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView bgLbl = rowLabel(t("Opacidad fondo (Manual)", "BG Opacity (Manual)"));
        bgLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        bgRow.addView(bgLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bgRow.addView(bgVal);
        col.addView(bgRow, topLp(dp(2)));

        bgBar.setPadding(dp(8), 0, dp(8), 0);
        bgBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int pct = progress * 5;
                bgVal.setText(pct + "%");
                ini.putInt("perf_hud_bg", pct);
                if (listener != null) listener.onPerfHudChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                ini.putInt("perf_hud_bg", seekBar.getProgress() * 5);
                ini.save();
                if (listener != null) listener.onPerfHudChanged();
            }
        });
        col.addView(bgBar, topLp(dp(1)));

        /* 2-column compact metric toggles */
        LinearLayout r1 = new LinearLayout(ctx);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.addView(miniMetricChip("Frametime ms", "perf_show_frametime"), metricChipLp(0));
        r1.addView(miniMetricChip("CPU MHz/%", "perf_show_cpu"), metricChipLp(dp(4)));
        col.addView(r1, topLp(dp(4)));

        LinearLayout r2 = new LinearLayout(ctx);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        r2.addView(miniMetricChip("GPU MHz/%", "perf_show_gpu"), metricChipLp(0));
        r2.addView(miniMetricChip("RAM MB/GB", "perf_show_ram"), metricChipLp(dp(4)));
        col.addView(r2, topLp(dp(4)));

        LinearLayout r3 = new LinearLayout(ctx);
        r3.setOrientation(LinearLayout.HORIZONTAL);
        r3.addView(miniMetricChip("Temp \u00B0C", "perf_show_temp"), metricChipLp(0));
        r3.addView(miniMetricChip("Audio ms/UR", "perf_show_audio"), metricChipLp(dp(4)));
        col.addView(r3, topLp(dp(4)));

        addSpacerDivider(col);

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = rowLabel("pp4d_perf.log");
        hdr.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ref = theme.actionButton(ctx, t("REFRESCAR", "REFRESH"), false);
        ref.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        ref.setPadding(dp(10), dp(5), dp(10), dp(5));
        ref.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
            if (perfLogTv != null) perfLogTv.setText(DumpChecker.readPerfLogTail(60));
        });
        hdr.addView(ref);
        col.addView(hdr, topLp(dp(4)));

        perfLogTv = new TextView(ctx);
        perfLogTv.setText(DumpChecker.readPerfLogTail(60));
        perfLogTv.setTextColor(theme.textMuted);
        perfLogTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
        perfLogTv.setTypeface(Typeface.MONOSPACE);
        perfLogTv.setBackground(theme.boxRounded(theme.bg, theme.border, Math.max(1, dp(1)), dp(2)));
        perfLogTv.setPadding(dp(8), dp(6), dp(8), dp(6));
        col.addView(perfLogTv, topLp(dp(4)));
    }

    private LinearLayout.LayoutParams topLp(int topPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topPx;
        return lp;
    }

    private LinearLayout.LayoutParams metricChipLp(int leftPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(28), 1f);
        lp.leftMargin = leftPx;
        return lp;
    }

    private TextView miniMetricChip(final String label, final String key) {
        Context ctx = getContext();
        final boolean[] on = { ini.getInt(key, 1) != 0 };
        final TextView tv = new TextView(ctx);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        tv.setTypeface(PersonaTheme.fontBold(ctx));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setText(label + (on[0] ? ": ON" : ": OFF"));
        tv.setTextColor(on[0] ? theme.accentText : theme.textMuted);
        tv.setBackground(theme.focusableButtonBg(ctx,
            on[0] ? theme.accent : theme.panelAlt,
            on[0] ? theme.accent : theme.border,
            theme.ivory, 2f));
        tv.setOnClickListener(v -> {
            on[0] = !on[0];
            ini.putInt(key, on[0] ? 1 : 0);
            ini.save();
            UiSfxPlayer.play(ctx, on[0] ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
            tv.setText(label + (on[0] ? ": ON" : ": OFF"));
            tv.setTextColor(on[0] ? theme.accentText : theme.textMuted);
            tv.setBackground(theme.focusableButtonBg(ctx,
                on[0] ? theme.accent : theme.panelAlt,
                on[0] ? theme.accent : theme.border,
                theme.ivory, 2f));
            if (listener != null) listener.onPerfHudChanged();
        });
        return tv;
    }

    private TextView rowLabel(String s) {
        TextView tv = new TextView(getContext());
        tv.setText(s);
        tv.setTextColor(theme.text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(PersonaTheme.fontMedium(getContext()));
        return tv;
    }

    private void addSpacerDivider(LinearLayout col) {
        View d = theme.dividerH(getContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(2);
        col.addView(d, lp);
    }

    private void addToggleRow(LinearLayout col, String label, boolean initialOn, final BoolCb cb) {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 0, 0, 0);
        row.addView(rowLabel(label), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final boolean[] cur = { initialOn };
        final TextView pill = new TextView(ctx);
        pill.setText(initialOn ? "ON" : "OFF");
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        pill.setTypeface(PersonaTheme.fontBold(ctx));
        pill.setTextColor(initialOn ? Color.parseColor("#0B0A10") : theme.textMuted);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(theme.focusableButtonBg(ctx,
            initialOn ? theme.accent2 : theme.panelAlt,
            initialOn ? theme.accent2 : theme.border,
            theme.ivory, 12f));
        pill.setPadding(dp(12), dp(3), dp(12), dp(3));
        pill.setClickable(true);
        pill.setFocusable(true);
        pill.setOnClickListener(v -> {
            boolean next = !cur[0];
            cur[0] = next;
            UiSfxPlayer.play(ctx, next ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
            pill.setText(next ? "ON" : "OFF");
            pill.setTextColor(next ? Color.parseColor("#0B0A10") : theme.textMuted);
            pill.setBackground(theme.focusableButtonBg(ctx,
                next ? theme.accent2 : theme.panelAlt,
                next ? theme.accent2 : theme.border,
                theme.ivory, 12f));
            cb.onToggle(next);
        });
        row.addView(pill, new LinearLayout.LayoutParams(dp(52), dp(24)));
        col.addView(row);
    }

    private interface BoolCb {
        void onToggle(boolean val);
    }

    private void addMiniChoiceRow(LinearLayout col, String label, String[] labels, String[] vals,
                                  String key, String def, Runnable after) {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));
        row.addView(rowLabel(label), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String cur = ini.getStr(key, def);
        final TextView[] chips = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int ci = i;
            final String v = vals[i];
            boolean sel = cur.equals(v);
            TextView chip = new TextView(ctx);
            chip.setText(labels[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            chip.setTypeface(PersonaTheme.fontBold(ctx));
            chip.setTextColor(sel ? theme.accentText : theme.textMuted);
            chip.setBackground(theme.focusableButtonBg(ctx,
                sel ? theme.accent : theme.panelAlt,
                sel ? theme.accent : theme.border,
                theme.ivory, 2f));
            chip.setPadding(dp(9), dp(6), dp(9), dp(6));
            chip.setClickable(true);
            chip.setFocusable(true);
            chips[i] = chip;
            chip.setOnClickListener(view -> {
                UiSfxPlayer.play(ctx, "1".equals(v) ? UiSfxPlayer.Sfx.TOGGLE_ON
                    : ("0".equals(v) ? UiSfxPlayer.Sfx.TOGGLE_OFF : UiSfxPlayer.Sfx.MOVE));
                ini.put(key, v);
                ini.save();
                for (int j = 0; j < chips.length; j++) {
                    boolean js = (j == ci);
                    chips[j].setTextColor(js ? theme.accentText : theme.textMuted);
                    chips[j].setBackground(theme.focusableButtonBg(ctx,
                        js ? theme.accent : theme.panelAlt,
                        js ? theme.accent : theme.border,
                        theme.ivory, 2f));
                }
                if (after != null) after.run();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) clp.leftMargin = dp(4);
            row.addView(chip, clp);
        }
        col.addView(row);
        col.addView(theme.dividerH(ctx));
    }

    /* ---------------- LAYER 3: EXIT CONFIRMATION MODAL ("¿Estás seguro?") ---------------- */
    private void buildExitConfirmCard() {
        Context ctx = getContext();
        exitCard = new LinearLayout(ctx);
        exitCard.setOrientation(LinearLayout.VERTICAL);
        exitCard.setBackground(theme.topAccentBorderBox(ctx, theme.panel, theme.accent2, theme.accent, 3f));
        exitCard.setPadding(dp(22), dp(18), dp(22), dp(18));
        exitCard.setClickable(true);
        exitCard.setVisibility(GONE);

        TextView tag = new TextView(ctx);
        tag.setText(t("ATENCI\u00D3N", "WARNING"));
        tag.setTextColor(theme.accent);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tag.setTypeface(PersonaTheme.fontExtraBold(ctx));
        tag.setLetterSpacing(0.10f);
        exitCard.addView(tag);

        View line = theme.dividerH(ctx);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        llp.topMargin = dp(8);
        llp.bottomMargin = dp(12);
        exitCard.addView(line, llp);

        TextView heading = new TextView(ctx);
        heading.setText(t("\u00BFEST\u00C1S SEGURO DE SALIR?", "ARE YOU SURE YOU WANT TO EXIT?"));
        heading.setTextColor(theme.ivory);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        heading.setTypeface(PersonaTheme.fontExtraBold(ctx));
        exitCard.addView(heading);

        TextView body = new TextView(ctx);
        body.setText(t(
            "Volver\u00E1s a PP4DAndroid. El progreso que no hayas guardado se perder\u00E1.",
            "You will return to PP4DAndroid. Any unsaved progress will be lost."));
        body.setTextColor(theme.textMuted);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        body.setTypeface(PersonaTheme.fontRegular(ctx));
        body.setPadding(0, dp(6), 0, dp(16));
        exitCard.addView(body);

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        String prPref = ini.getStr("pad_prompts", "auto");
        exitCancelBtn = theme.actionButton(ctx, t("CANCELAR [" + GamepadUtils.backGlyph(prPref) + "]", "CANCEL [" + GamepadUtils.backGlyph(prPref) + "]"), false);
        exitCancelBtn.setTextColor(theme.ivory);
        exitCancelBtn.setBackground(theme.focusableButtonBg(ctx, theme.panelAlt, theme.accent2, theme.ivory, 2f));
        exitCancelBtn.setMinimumHeight(dp(46));
        exitCancelBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.BACK);
            showBackDock();
        });
        btnRow.addView(exitCancelBtn, new LinearLayout.LayoutParams(0, dp(46), 1f));

        TextView confirmBtn = theme.dangerButton(ctx, t("SALIR AL LAUNCHER [" + GamepadUtils.acceptGlyph(prPref) + "]", "EXIT TO LAUNCHER [" + GamepadUtils.acceptGlyph(prPref) + "]"), true);
        confirmBtn.setMinimumHeight(dp(46));
        confirmBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            ini.save();
            hideAll();
            if (listener != null) listener.onConfirmExit();
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, dp(46), 1.25f);
        cLp.leftMargin = dp(10);
        btnRow.addView(confirmBtn, cLp);

        exitCard.addView(btnRow);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int mw = Math.min(dp(390), Math.round(dm.widthPixels * 0.86f));
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(
            mw, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(exitCard, mlp);
    }

    private void buildQuickCheatsPane(LinearLayout col) {
        Context ctx = getContext();
        addQuickToggleRow(col, t("AUTO-30 FPS MEN\u00DAS", "AUTO-30 FPS MENUS"), "fix_menu_30", 0);
        addQuickToggleRow(col, "NO-FAIL", "cheat_nofail", 0);
        addQuickToggleRow(col, t("HYPE AL M\u00C1XIMO", "MAX HYPE (FREEZE)"), "cheat_max_hype", 0);
        addQuickToggleRow(col, t("FEVER GARANTIZADO", "GUARANTEED FEVER"), "cheat_fever", 0);
        addQuickToggleRow(col, t("GOOD = COMBO", "GOOD KEEPS COMBO"), "cheat_good_combo", 0);
        addQuickToggleRow(col, t("TODO PERFECT", "ALL PERFECT"), "cheat_all_perfect", 0);
        addQuickToggleRow(col, t("OCULTAR HUD JUEGO", "HIDE GAME HUD"), "cheat_hide_game_hud", 0);
        addQuickToggleRow(col, t("DEBUG MENU [EXP]", "DEBUG MENU [EXP]"), "cheat_debug_menu", 0);

        addQuickChoiceRow(col, t("TIMING DE NOTAS", "NOTE TIMING"),
            new String[] { "ORIG", "SIM", t("F\u00C1CIL", "EASY"), "STR" },
            new String[] { "0", "1", "2", "3" }, "cheat_timing", "0");
        addQuickChoiceRow(col, t("VEL. DE NOTAS", "NOTE SPEED"),
            new String[] { "1.0x", "0.75", "1.25", "1.5x", "2.0x" },
            new String[] { "0", "1", "2", "3", "4" }, "cheat_note_speed", "0");
        addQuickChoiceRow(col, t("VISIBILIDAD NOTAS", "NOTE VISIBILITY"),
            new String[] { "NORM", "HID", "SUD", "FADE" },
            new String[] { "0", "1", "2", "3" }, "cheat_note_vis", "0");

        TextView sHdr = new TextView(ctx);
        sHdr.setText(t("PROGRESI\u00D3N (BACKUP AUTO)", "PROGRESSION (AUTO BACKUP)"));
        sHdr.setTextColor(theme.warn);
        sHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        sHdr.setTypeface(PersonaTheme.fontBold(ctx));
        sHdr.setLetterSpacing(0.06f);
        sHdr.setPadding(0, dp(8), 0, dp(4));
        col.addView(sHdr);

        LinearLayout sRow = new LinearLayout(ctx);
        sRow.setOrientation(LinearLayout.HORIZONTAL);
        final boolean[] armMoney = { false };
        final TextView moneyBtn = theme.actionButton(ctx, "+1M P$", false);
        moneyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        moneyBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
        moneyBtn.setOnClickListener(v -> {
            if (!armMoney[0]) {
                armMoney[0] = true;
                moneyBtn.setText(t("CONFIRMAR +1M", "CONFIRM +1M"));
                UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.ALERT);
                return;
            }
            armMoney[0] = false;
            moneyBtn.setText("+1M P$");
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            if (listener != null) listener.onApplySaveCheat(1);
        });
        sRow.addView(moneyBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final boolean[] armUnlock = { false };
        final TextView unlockBtn = theme.dangerButton(ctx, t("DESBLOQUEAR TODO", "UNLOCK ALL"), false);
        unlockBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        unlockBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
        unlockBtn.setOnClickListener(v -> {
            if (!armUnlock[0]) {
                armUnlock[0] = true;
                unlockBtn.setText(t("\u00BFCONFIRMAR?", "CONFIRM?"));
                UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.ALERT);
                return;
            }
            armUnlock[0] = false;
            unlockBtn.setText(t("DESBLOQUEAR TODO", "UNLOCK ALL"));
            UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.CONFIRM);
            if (listener != null) listener.onApplySaveCheat(2);
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f);
        uLp.leftMargin = dp(6);
        sRow.addView(unlockBtn, uLp);
        col.addView(sRow);

        TextView note = new TextView(ctx);
        note.setText(t(
            "Toca 2 veces para confirmar. Se crea un backup .zip de save/ antes de modificar P$ o desbloqueos.",
            "Tap twice to confirm. A .zip backup of save/ is created before modifying P$ or unlocks."));
        note.setTextColor(theme.textMuted);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.6f);
        note.setTypeface(PersonaTheme.fontRegular(ctx));
        note.setPadding(0, dp(4), 0, dp(2));
        col.addView(note);
    }

    private void addQuickToggleRow(LinearLayout col, String label, final String key, int defVal) {
        final Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(3);

        TextView lbl = new TextView(ctx);
        lbl.setText(label);
        lbl.setTextColor(theme.ivory);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        lbl.setTypeface(PersonaTheme.fontBold(ctx));
        row.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final boolean[] on = { ini.getInt(key, defVal) != 0 };
        final TextView btn = theme.actionButton(ctx, on[0] ? "ON" : "OFF", on[0]);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
        btn.setPadding(dp(12), dp(4), dp(12), dp(4));
        btn.setOnClickListener(v -> {
            on[0] = !on[0];
            ini.putInt(key, on[0] ? 1 : 0);
            ini.save();
            btn.setText(on[0] ? "ON" : "OFF");
            btn.setTextColor(on[0] ? 0xFF0A0912 : theme.text);
            btn.setBackground(theme.focusableButtonBg(ctx, on[0] ? theme.accent : theme.panelAlt, on[0] ? theme.accent : theme.border, theme.ivory, 1.5f));
            UiSfxPlayer.play(ctx, on[0] ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
            if (listener != null) listener.onCheatsChanged();
        });
        row.addView(btn);
        col.addView(row, rlp);
    }

    private void addQuickChoiceRow(LinearLayout col, String label, String[] labels, final String[] values, final String key, String defVal) {
        final Context ctx = getContext();
        TextView lbl = new TextView(ctx);
        lbl.setText(label);
        lbl.setTextColor(theme.textMuted);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
        lbl.setTypeface(PersonaTheme.fontBold(ctx));
        lbl.setPadding(0, dp(5), 0, dp(2));
        col.addView(lbl);

        LinearLayout seg = new LinearLayout(ctx);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        String cur = ini.getStr(key, defVal);
        final TextView[] btns = new TextView[values.length];
        for (int i = 0; i < values.length; i++) {
            final int idx = i;
            boolean sel = cur.equals(values[i]);
            TextView b = new TextView(ctx);
            b.setText(labels[i]);
            b.setGravity(Gravity.CENTER);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
            b.setTypeface(PersonaTheme.fontBold(ctx));
            b.setPadding(dp(2), dp(5), dp(2), dp(5));
            b.setTextColor(sel ? 0xFF0A0912 : theme.text);
            b.setBackground(theme.focusableButtonBg(ctx, sel ? theme.accent : theme.bg, sel ? theme.accent : theme.border, theme.ivory, 1.2f));
            b.setClickable(true);
            b.setFocusable(true);
            b.setOnClickListener(v -> {
                ini.put(key, values[idx]);
                ini.save();
                for (int j = 0; j < btns.length; j++) {
                    boolean s = (j == idx);
                    btns[j].setTextColor(s ? 0xFF0A0912 : theme.text);
                    btns[j].setBackground(theme.focusableButtonBg(ctx, s ? theme.accent : theme.bg, s ? theme.accent : theme.border, theme.ivory, 1.2f));
                }
                UiSfxPlayer.play(ctx, UiSfxPlayer.Sfx.MOVE);
                if (listener != null) listener.onCheatsChanged();
            });
            btns[i] = b;
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) blp.leftMargin = dp(3);
            seg.addView(b, blp);
        }
        col.addView(seg);
    }
}
