package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

public class TouchOverlayView extends View {
    public static final int MODE_CLASSIC = 0;   /* Option 1: classic Vita gamepad */
    public static final int MODE_DUAL_AUTO = 1; /* Option 2: classic menus, ring in song */
    public static final int MODE_RING_LOCK = 2; /* Manual ring lock */
    public static final int MODE_OFF = 3;       /* Hidden (only utility buttons visible) */

    private static final int BTN_SELECT   = 0x0001;
    private static final int BTN_START    = 0x0008;
    private static final int BTN_UP       = 0x0010;
    private static final int BTN_RIGHT    = 0x0020;
    private static final int BTN_DOWN     = 0x0040;
    private static final int BTN_LEFT     = 0x0080;
    private static final int BTN_L        = 0x0100;
    private static final int BTN_R        = 0x0200;
    private static final int BTN_TRIANGLE = 0x1000;
    private static final int BTN_CIRCLE   = 0x2000;
    private static final int BTN_CROSS    = 0x4000;
    private static final int BTN_SQUARE   = 0x8000;

    private static final String PREFS_NAME = "pp4d_touch";
    private static final String KEY_MODE = "overlay_mode";
    private static final int RING_COUNT = 10;
    private static final int CLS_COUNT = 8;

    private static final String[] RING_NAMES = {
        "UP", "LEFT", "DOWN", "TRI", "CIR", "CRS", "SCR IZQ", "SCR DER", "SEL", "STA"
    };
    private static final String[] CLS_NAMES = {
        "D-PAD", "FACE", "L", "R", "SEL", "STA", "STICK IZQ", "STICK DER"
    };

    private static class Control {
        float cx, cy, r;
        int bit;
        String label;
        int accent;
        boolean isScratch;
        boolean isLeftScratch;
        boolean pressed;
        boolean rectMode;
        float hw, hh;

        Control(int bit, String label, int accent) {
            this.bit = bit;
            this.label = label;
            this.accent = accent;
        }

        boolean hit(float x, float y, float slop) {
            if (rectMode) {
                return Math.abs(x - cx) <= hw * 1.15f && Math.abs(y - cy) <= hh * 1.25f;
            }
            float dx = x - cx, dy = y - cy;
            float rr = r * slop;
            return dx * dx + dy * dy <= rr * rr;
        }
    }

    private static class Stick {
        float cx, cy, baseR, knobR;
        float kx, ky;
        int pointerId = -1;

        boolean hit(float x, float y) {
            float dx = x - cx, dy = y - cy;
            return dx * dx + dy * dy <= (baseR * 1.25f) * (baseR * 1.25f);
        }

        void reset() {
            kx = cx;
            ky = cy;
            pointerId = -1;
        }

        void update(float x, float y) {
            float dx = x - cx, dy = y - cy;
            float d = (float) Math.hypot(dx, dy);
            if (d > baseR && d > 0f) {
                dx = dx * baseR / d;
                dy = dy * baseR / d;
            }
            kx = cx + dx;
            ky = cy + dy;
        }

        int axisX() {
            if (baseR <= 0f) return 128;
            int v = Math.round(128f + ((kx - cx) / baseR) * 127f);
            return Math.max(0, Math.min(255, v));
        }

        int axisY() {
            if (baseR <= 0f) return 128;
            int v = Math.round(128f + ((ky - cy) / baseR) * 127f);
            return Math.max(0, Math.min(255, v));
        }
    }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF gameRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final RectF editToolbarRect = new RectF();
    private final RectF tbClsRect = new RectF();
    private final RectF tbRingRect = new RectF();
    private final RectF tbMinusRect = new RectF();
    private final RectF tbScaleRect = new RectF();
    private final RectF tbPlusRect = new RectF();
    private final RectF tbResetRect = new RectF();
    private final RectF tbDoneRect = new RectF();

    private final SharedPreferences prefs;
    private int mode;
    private boolean autoRingActive = false;
    private int songStreak = 0;
    private int menuStreak = 0;

    private final Control[] classicControls;
    private final Control[] ringControls;
    private final Stick leftStick = new Stick();
    private final Stick rightStick = new Stick();

    /* Per-control custom offsets (normalized) & scales */
    private final float[] ringDx = new float[RING_COUNT];
    private final float[] ringDy = new float[RING_COUNT];
    private final float[] ringSc = new float[RING_COUNT];
    private final float[] clsDx = new float[CLS_COUNT];
    private final float[] clsDy = new float[CLS_COUNT];
    private final float[] clsSc = new float[CLS_COUNT];
    private final float[] clsGrpCx = new float[CLS_COUNT];
    private final float[] clsGrpCy = new float[CLS_COUNT];
    private final float[] clsGrpR = new float[CLS_COUNT];

    /* Compact PDG3-style HUD utility buttons (auto-avoid metrics bar) */
    private float editBtnCx, editBtnCy, editBtnR;
    private float hideBtnCx, hideBtnCy, hideBtnR;
    private boolean editBtnPressed = false;
    private int editBtnPtrId = -1;
    private boolean hideBtnPressed = false;
    private int hideBtnPtrId = -1;

    /* PDG3 metrics bar bounds for automatic avoidance */
    private boolean hudVisible = false;
    private int hudPerfPos = PerfHudMonitor.POS_LEFT;
    private int hudLeftPx = 0, hudRightPx = 0, hudBottomPx = 0;

    /* Interactive Layout Editor state */
    private boolean editMode = false;
    private boolean editRing = true;
    private int editSelected = 6; // default highlights left SCR in Ring, D-PAD in Classic
    private int editDragPtrId = -1;
    private float editLastX, editLastY;
    private float lastSafeW = 1f, lastSafeH = 1f;

    private final int[] ptrControl = new int[16];
    private final int[] ptrIds = new int[16];

    public interface ModeChangeListener {
        void onModeChanged(int newMode);
    }

    public interface HideHudListener {
        void onQuickHideHud();
    }

    public interface EditModeListener {
        void onEditModeChanged(boolean editing);
    }

    private int lastMask = -1;
    private int lastLx = -1, lastLy = -1, lastRx = -1, lastRy = -1;
    private String debugText = "";
    private boolean showDebugHud = true;
    private int opacityPct = 75;
    private float opacityScale = 1.0f;
    private boolean blockedByMenu = false;
    private boolean hiddenByGamepad = false;
    private boolean hidePill = false;
    private boolean userHiddenHud = false;
    private boolean hapticEnabled = false;
    private float ringSlop = 1.22f;
    private ModeChangeListener modeChangeListener;
    private HideHudListener hideHudListener;
    private EditModeListener editModeListener;

    public void setHideHudListener(HideHudListener listener) {
        this.hideHudListener = listener;
    }

    public void setEditModeListener(EditModeListener listener) {
        this.editModeListener = listener;
    }

    public boolean isEditMode() {
        return editMode;
    }

    public void enterEditMode() {
        if (editMode) return;
        editMode = true;
        editRing = isRingActive();
        editSelected = editRing ? 6 : 0;
        editDragPtrId = -1;
        editBtnPressed = false;
        editBtnPtrId = -1;
        hideBtnPressed = false;
        hideBtnPtrId = -1;
        clearTouchesAndFlush();
        layoutAll(getWidth(), getHeight());
        invalidate();
        if (editModeListener != null) editModeListener.onEditModeChanged(true);
    }

    public void exitEditMode(boolean save) {
        if (!editMode) return;
        if (save) saveCustomLayouts();
        editMode = false;
        editDragPtrId = -1;
        clearTouchesAndFlush();
        layoutAll(getWidth(), getHeight());
        invalidate();
        if (editModeListener != null) editModeListener.onEditModeChanged(false);
    }

    public void resetCustomLayout(boolean ringLayout) {
        if (ringLayout) {
            for (int i = 0; i < RING_COUNT; i++) {
                ringDx[i] = 0f;
                ringDy[i] = 0f;
                ringSc[i] = 1f;
            }
        } else {
            for (int i = 0; i < CLS_COUNT; i++) {
                clsDx[i] = 0f;
                clsDy[i] = 0f;
                clsSc[i] = 1f;
            }
        }
        saveCustomLayouts();
        layoutAll(getWidth(), getHeight());
        invalidate();
    }

    public static void resetAllCustomLayouts(Context ctx) {
        if (ctx == null) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit();
        for (int i = 0; i < RING_COUNT; i++) {
            ed.remove("ring_dx_" + i).remove("ring_dy_" + i).remove("ring_sc_" + i);
        }
        for (int i = 0; i < CLS_COUNT; i++) {
            ed.remove("cls_dx_" + i).remove("cls_dy_" + i).remove("cls_sc_" + i);
        }
        ed.apply();
    }

    public static int countCustomizedControls(Context ctx) {
        if (ctx == null) return 0;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int n = 0;
        for (int i = 0; i < RING_COUNT; i++) {
            if (Math.abs(p.getFloat("ring_dx_" + i, 0f)) > 0.002f
                || Math.abs(p.getFloat("ring_dy_" + i, 0f)) > 0.002f
                || Math.abs(p.getFloat("ring_sc_" + i, 1f) - 1f) > 0.01f) n++;
        }
        for (int i = 0; i < CLS_COUNT; i++) {
            if (Math.abs(p.getFloat("cls_dx_" + i, 0f)) > 0.002f
                || Math.abs(p.getFloat("cls_dy_" + i, 0f)) > 0.002f
                || Math.abs(p.getFloat("cls_sc_" + i, 1f) - 1f) > 0.01f) n++;
        }
        return n;
    }

    private void loadCustomLayouts() {
        for (int i = 0; i < RING_COUNT; i++) {
            ringDx[i] = clamp(prefs.getFloat("ring_dx_" + i, 0f), -0.45f, 0.45f);
            ringDy[i] = clamp(prefs.getFloat("ring_dy_" + i, 0f), -0.45f, 0.45f);
            ringSc[i] = clamp(prefs.getFloat("ring_sc_" + i, 1f), 0.65f, 1.60f);
        }
        for (int i = 0; i < CLS_COUNT; i++) {
            clsDx[i] = clamp(prefs.getFloat("cls_dx_" + i, 0f), -0.45f, 0.45f);
            clsDy[i] = clamp(prefs.getFloat("cls_dy_" + i, 0f), -0.45f, 0.45f);
            clsSc[i] = clamp(prefs.getFloat("cls_sc_" + i, 1f), 0.65f, 1.60f);
        }
    }

    private void saveCustomLayouts() {
        SharedPreferences.Editor ed = prefs.edit();
        for (int i = 0; i < RING_COUNT; i++) {
            ed.putFloat("ring_dx_" + i, ringDx[i]);
            ed.putFloat("ring_dy_" + i, ringDy[i]);
            ed.putFloat("ring_sc_" + i, ringSc[i]);
        }
        for (int i = 0; i < CLS_COUNT; i++) {
            ed.putFloat("cls_dx_" + i, clsDx[i]);
            ed.putFloat("cls_dy_" + i, clsDy[i]);
            ed.putFloat("cls_sc_" + i, clsSc[i]);
        }
        ed.apply();
    }

    public void reloadCustomLayouts() {
        loadCustomLayouts();
        layoutAll(getWidth(), getHeight());
        invalidate();
    }

    public void setPerfHudBounds(boolean visible, int perfPos, int leftPx, int rightPx, int bottomPx) {
        if (hudVisible == visible && hudPerfPos == perfPos
            && Math.abs(hudLeftPx - leftPx) <= 3
            && Math.abs(hudRightPx - rightPx) <= 3
            && Math.abs(hudBottomPx - bottomPx) <= 3) {
            return;
        }
        hudVisible = visible;
        hudPerfPos = perfPos;
        hudLeftPx = leftPx;
        hudRightPx = rightPx;
        hudBottomPx = bottomPx;
        if (getWidth() > 0 && getHeight() > 0) {
            updateTopUtilityButtons(getWidth(), getHeight());
            if (editMode) layoutEditToolbar(getWidth(), getHeight());
            invalidate();
        }
    }

    public boolean isPillHidden() {
        return hidePill;
    }

    public void setPillHidden(boolean hidden) {
        if (hidePill == hidden) return;
        hidePill = hidden;
        if (hidden) {
            editBtnPressed = false;
            editBtnPtrId = -1;
            hideBtnPressed = false;
            hideBtnPtrId = -1;
        }
        invalidate();
    }

    public boolean isUserHiddenHud() {
        return userHiddenHud;
    }

    public void setUserHiddenHud(boolean hidden) {
        if (userHiddenHud == hidden) return;
        userHiddenHud = hidden;
        if (hidden) {
            editBtnPressed = false;
            editBtnPtrId = -1;
            hideBtnPressed = false;
            hideBtnPtrId = -1;
            clearTouchesAndFlush();
        }
        invalidate();
    }

    public void setHiddenByGamepad(boolean hidden) {
        if (hiddenByGamepad == hidden) return;
        hiddenByGamepad = hidden;
        if (hidden) {
            editBtnPressed = false;
            editBtnPtrId = -1;
            hideBtnPressed = false;
            hideBtnPtrId = -1;
            clearTouchesAndFlush();
        }
        invalidate();
    }

    public boolean isHiddenByGamepad() {
        return hiddenByGamepad;
    }

    public void setHapticEnabled(boolean enabled) {
        hapticEnabled = enabled;
    }

    public void setRingSlop(float slop) {
        ringSlop = Math.max(1.05f, Math.min(1.35f, slop));
    }

    public void setModeChangeListener(ModeChangeListener listener) {
        this.modeChangeListener = listener;
    }

    public int getMode() {
        return mode;
    }

    public void setMode(int newMode) {
        if (newMode < MODE_CLASSIC || newMode > MODE_OFF) return;
        mode = newMode;
        prefs.edit().putInt(KEY_MODE, mode).apply();
        songStreak = 0;
        menuStreak = 0;
        if (mode != MODE_DUAL_AUTO) autoRingActive = false;
        clearTouchesAndFlush();
        invalidate();
        if (modeChangeListener != null) modeChangeListener.onModeChanged(mode);
    }

    public int getOpacityPct() {
        return opacityPct;
    }

    public void setOpacityPct(int pct) {
        opacityPct = Math.max(20, Math.min(100, pct));
        opacityScale = Math.max(0.20f, Math.min(1.25f, opacityPct / 75f));
        invalidate();
    }

    public boolean isDebugHudEnabled() {
        return showDebugHud;
    }

    public void setDebugHudEnabled(boolean enabled) {
        showDebugHud = enabled;
        invalidate();
    }

    public String getDebugText() {
        return debugText;
    }

    public String getModeLabel() {
        switch (mode) {
            case MODE_CLASSIC:   return "CLASSIC";
            case MODE_DUAL_AUTO: return "DUAL";
            case MODE_RING_LOCK: return "RING";
            case MODE_OFF:       return "OFF";
            default:             return "DUAL";
        }
    }

    public void setBlockedByMenu(boolean blocked) {
        blockedByMenu = blocked;
        if (blocked) {
            editBtnPressed = false;
            editBtnPtrId = -1;
            hideBtnPressed = false;
            hideBtnPtrId = -1;
            clearTouchesAndFlush();
            invalidate();
        }
    }

    public void applyLauncherConfig(int defaultMode, int opacityPct, boolean debugHud) {
        if (defaultMode >= MODE_CLASSIC && defaultMode <= MODE_OFF) {
            mode = defaultMode;
            prefs.edit().putInt(KEY_MODE, mode).apply();
        }
        this.opacityPct = Math.max(20, Math.min(100, opacityPct));
        opacityScale = Math.max(0.20f, Math.min(1.25f, this.opacityPct / 75f));
        showDebugHud = debugHud;
        clearTouchesAndFlush();
        invalidate();
    }

    /* Exact SDL mSurface bounds in TouchOverlayView coordinates, window.c present_rect(),
     * and DisplayCutout safe insets for pixel-exact alignment across all Android screens. */
    private boolean hasSurfaceBounds = false;
    private float surfX = 0f, surfY = 0f, surfW = 0f, surfH = 0f;
    private boolean hasPresentVp = false;
    private float vpSrcU = 0f, vpSrcV = 0f, vpSrcW = 1f, vpSrcH = 1f;
    private float vpDstU = 0f, vpDstV = 0f, vpDstW = 1f, vpDstH = 1f;
    private int insetL = 0, insetT = 0, insetR = 0, insetB = 0;

    public void setSurfaceBounds(float x, float y, float w, float h) {
        if (w <= 0f || h <= 0f) return;
        if (hasSurfaceBounds &&
            Math.abs(x - surfX) < 0.5f && Math.abs(y - surfY) < 0.5f &&
            Math.abs(w - surfW) < 0.5f && Math.abs(h - surfH) < 0.5f) {
            return;
        }
        hasSurfaceBounds = true;
        surfX = x;
        surfY = y;
        surfW = w;
        surfH = h;
        layoutAll(getWidth(), getHeight());
        invalidate();
    }

    public void setPresentViewport(float[] vp) {
        if (vp == null || vp.length < 8) return;
        if (vp[2] <= 0.01f || vp[3] <= 0.01f || vp[6] <= 0.01f || vp[7] <= 0.01f) return;
        if (hasPresentVp &&
            Math.abs(vp[0] - vpSrcU) < 1e-4f && Math.abs(vp[1] - vpSrcV) < 1e-4f &&
            Math.abs(vp[2] - vpSrcW) < 1e-4f && Math.abs(vp[3] - vpSrcH) < 1e-4f &&
            Math.abs(vp[4] - vpDstU) < 1e-4f && Math.abs(vp[5] - vpDstV) < 1e-4f &&
            Math.abs(vp[6] - vpDstW) < 1e-4f && Math.abs(vp[7] - vpDstH) < 1e-4f) {
            return;
        }
        hasPresentVp = true;
        vpSrcU = vp[0]; vpSrcV = vp[1]; vpSrcW = vp[2]; vpSrcH = vp[3];
        vpDstU = vp[4]; vpDstV = vp[5]; vpDstW = vp[6]; vpDstH = vp[7];
        layoutAll(getWidth(), getHeight());
        invalidate();
    }

    public void setSafeInsets(int l, int t, int r, int b) {
        if (l == insetL && t == insetT && r == insetR && b == insetB) return;
        insetL = Math.max(0, l);
        insetT = Math.max(0, t);
        insetR = Math.max(0, r);
        insetB = Math.max(0, b);
        layoutAll(getWidth(), getHeight());
        invalidate();
    }

    public void setDebugText(String s) {
        debugText = (s != null) ? s : "";
    }

    public TouchOverlayView(Context ctx) {
        super(ctx);
        prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        mode = prefs.getInt(KEY_MODE, MODE_CLASSIC);
        if (mode < MODE_CLASSIC || mode > MODE_OFF) mode = MODE_CLASSIC;
        loadCustomLayouts();

        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(PersonaTheme.fontBold(ctx));

        for (int i = 0; i < ptrControl.length; i++) {
            ptrControl[i] = -1;
            ptrIds[i] = -1;
        }

        int cyan = Color.rgb(64, 224, 255);
        int pink = Color.rgb(255, 84, 184);
        int gold = Color.rgb(255, 220, 64);
        int green = Color.rgb(80, 240, 144);
        int blue = Color.rgb(110, 170, 255);
        int red = Color.rgb(255, 96, 108);
        int mag = Color.rgb(224, 110, 255);
        int gray = Color.rgb(220, 228, 240);

        classicControls = new Control[] {
            new Control(BTN_UP,       "\u25B2", cyan),
            new Control(BTN_DOWN,     "\u25BC", cyan),
            new Control(BTN_LEFT,     "\u25C0", cyan),
            new Control(BTN_RIGHT,    "\u25B6", cyan),
            new Control(BTN_TRIANGLE, "\u25B3", green),
            new Control(BTN_CIRCLE,   "\u25CB", red),
            new Control(BTN_CROSS,    "\u2715", blue),
            new Control(BTN_SQUARE,   "\u25A1", mag),
            new Control(BTN_L,        "L", gray),
            new Control(BTN_R,        "R", gray),
            new Control(BTN_SELECT,   "SEL", gray),
            new Control(BTN_START,    "STA", gray),
        };
        for (int i = 8; i <= 11; i++) classicControls[i].rectMode = true;

        Control scrL = new Control(0, "SCR", gold);
        scrL.isScratch = true;
        scrL.isLeftScratch = true;
        Control scrR = new Control(0, "SCR", gold);
        scrR.isScratch = true;
        scrR.isLeftScratch = false;
        Control rSel = new Control(BTN_SELECT, "SEL", gray);
        rSel.rectMode = true;
        Control rSta = new Control(BTN_START, "STA", gray);
        rSta.rectMode = true;

        ringControls = new Control[] {
            new Control(BTN_UP,       "\u25B2", cyan),
            new Control(BTN_LEFT,     "\u25C0", cyan),
            new Control(BTN_DOWN,     "\u25BC", cyan),
            new Control(BTN_TRIANGLE, "\u25B3", pink),
            new Control(BTN_CIRCLE,   "\u25CB", pink),
            new Control(BTN_CROSS,    "\u2715", pink),
            scrL,
            scrR,
            rSel,
            rSta,
        };
    }

    private boolean isRingActive() {
        if (mode == MODE_RING_LOCK) return true;
        if (mode == MODE_DUAL_AUTO) return autoRingActive;
        return false;
    }

    private Control[] activeControls() {
        return isRingActive() ? ringControls : classicControls;
    }

    public void setGameplayState(int state) {
        if (mode != MODE_DUAL_AUTO) return;
        if (state == 1) {
            songStreak++;
            menuStreak = 0;
            if (!autoRingActive && songStreak >= 1) {
                autoRingActive = true;
                clearTouchesAndFlush();
                invalidate();
            }
        } else {
            menuStreak++;
            songStreak = 0;
            if (autoRingActive && menuStreak >= 1) {
                autoRingActive = false;
                clearTouchesAndFlush();
                invalidate();
            }
        }
    }

    public void cycleMode() {
        setMode((mode + 1) % 4);
    }

    private void clearTouchesAndFlush() {
        for (Control c : classicControls) c.pressed = false;
        for (Control c : ringControls) c.pressed = false;
        for (int i = 0; i < ptrControl.length; i++) {
            ptrControl[i] = -1;
            ptrIds[i] = -1;
        }
        leftStick.reset();
        rightStick.reset();
        pushInput(0, 128, 128, 128, 128);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutAll(w, h);
    }

    private void updateTopUtilityButtons(int w, int h) {
        if (w <= 0 || h <= 0) return;
        float safeL = Math.min(insetL, w * 0.25f);
        float safeT = Math.min(insetT, h * 0.25f);
        float safeR = Math.max(safeL + 1f, w - Math.min(insetR, w * 0.25f));
        float safeB = Math.max(safeT + 1f, h - Math.min(insetB, h * 0.25f));
        float safeW = safeR - safeL;
        float safeH = safeB - safeT;
        float u = Math.min(safeW, safeH) / 100f;

        editBtnR = Math.max(20f, u * 3.55f);
        hideBtnR = editBtnR;
        float spacing = editBtnR * 2.55f;
        float topY = safeT + editBtnR + Math.max(8f, u * 1.4f);
        float belowHudY = Math.max(topY + editBtnR * 0.35f, (hudBottomPx > 0 ? hudBottomPx : topY + editBtnR) + editBtnR + u * 1.6f);

        float centerPairX = safeL + safeW * 0.50f;
        float halfSpan = spacing * 0.5f + editBtnR;
        float cy = topY;

        if (hudVisible) {
            if (hudPerfPos == PerfHudMonitor.POS_CENTER) {
                cy = belowHudY;
            } else if (hudPerfPos == PerfHudMonitor.POS_RIGHT) {
                float hudLeft = hudLeftPx > 0 ? hudLeftPx : (safeL + safeW * 0.50f);
                if (centerPairX + halfSpan + u * 1.8f > hudLeft) {
                    float shiftedX = hudLeft - u * 2.0f - halfSpan;
                    if (shiftedX - halfSpan < safeL + u * 1.5f) {
                        cy = belowHudY;
                    } else {
                        centerPairX = shiftedX;
                    }
                }
            } else { // POS_LEFT
                float hudRight = hudRightPx > 0 ? hudRightPx : (safeL + safeW * 0.50f);
                if (centerPairX - halfSpan - u * 1.8f < hudRight) {
                    float shiftedX = hudRight + u * 2.0f + halfSpan;
                    if (shiftedX + halfSpan > safeR - u * 1.5f) {
                        cy = belowHudY;
                    } else {
                        centerPairX = shiftedX;
                    }
                }
            }
        }
        editBtnCx = centerPairX - spacing * 0.5f;
        hideBtnCx = centerPairX + spacing * 0.5f;
        editBtnCy = cy;
        hideBtnCy = cy;
    }

    private void layoutEditToolbar(int w, int h) {
        float safeL = Math.min(insetL, w * 0.25f);
        float safeT = Math.min(insetT, h * 0.25f);
        float safeR = Math.max(safeL + 1f, w - Math.min(insetR, w * 0.25f));
        float safeW = safeR - safeL;
        float d = getResources().getDisplayMetrics().density;
        float barW = Math.min(safeW - 20f * d, 580f * d);
        float barH = Math.max(38f * d, Math.min(46f * d, h * 0.11f));
        float top = hudVisible && hudBottomPx > 0 ? (hudBottomPx + 8f * d) : (safeT + 8f * d);
        float left = safeL + (safeW - barW) * 0.5f;
        editToolbarRect.set(left, top, left + barW, top + barH);

        float pad = 5f * d;
        float ih = barH - pad * 2f;
        float x = left + pad;
        float gap = 5f * d;
        float innerW = barW - pad * 2f - gap * 6f;

        float wCls   = innerW * 0.165f;
        float wRing  = innerW * 0.185f;
        float wMinus = innerW * 0.085f;
        float wScale = innerW * 0.135f;
        float wPlus  = innerW * 0.085f;
        float wReset = innerW * 0.160f;
        float wDone  = innerW * 0.185f;

        float ty = top + pad, by = ty + ih;
        tbClsRect.set(x, ty, x + wCls, by);     x += wCls + gap;
        tbRingRect.set(x, ty, x + wRing, by);   x += wRing + gap;
        tbMinusRect.set(x, ty, x + wMinus, by); x += wMinus + gap;
        tbScaleRect.set(x, ty, x + wScale, by); x += wScale + gap;
        tbPlusRect.set(x, ty, x + wPlus, by);   x += wPlus + gap;
        tbResetRect.set(x, ty, x + wReset, by); x += wReset + gap;
        tbDoneRect.set(x, ty, x + wDone, by);
    }

    private void layoutAll(int w, int h) {
        if (w <= 0 || h <= 0) return;

        /* 1. Pixel-exact gameRect locked to SDL mSurface + window.c present_rect() */
        float sx = hasSurfaceBounds ? surfX : 0f;
        float sy = hasSurfaceBounds ? surfY : 0f;
        float sw = hasSurfaceBounds ? surfW : w;
        float sh = hasSurfaceBounds ? surfH : h;

        float srcU, srcV, srcW, srcH;
        float gx, gy, gw, gh;
        if (hasPresentVp) {
            srcU = vpSrcU; srcV = vpSrcV; srcW = vpSrcW; srcH = vpSrcH;
            gx = sx + vpDstU * sw;
            gy = sy + vpDstV * sh;
            gw = vpDstW * sw;
            gh = vpDstH * sh;
        } else {
            float aspect = 960f / 544f;
            gw = sh * aspect;
            gh = sh;
            if (gw > sw) {
                gw = sw;
                gh = sw / aspect;
            }
            gx = sx + (sw - gw) * 0.5f;
            gy = sy + (sh - gh) * 0.5f;
            srcU = 0f; srcV = 0f; srcW = 1f; srcH = 1f;
        }
        gameRect.set(gx, gy, gx + gw, gy + gh);

        /* 2. Safe screen bounds (cutout-aware) */
        float safeL = Math.min(insetL, w * 0.25f);
        float safeT = Math.min(insetT, h * 0.25f);
        float safeR = Math.max(safeL + 1f, w - Math.min(insetR, w * 0.25f));
        float safeB = Math.max(safeT + 1f, h - Math.min(insetB, h * 0.25f));
        float safeW = safeR - safeL;
        float safeH = safeB - safeT;
        lastSafeW = Math.max(1f, safeW);
        lastSafeH = Math.max(1f, safeH);
        float uiH = Math.min(safeH, Math.max(gh, safeH * 0.65f));

        /* Compact utility buttons avoiding PDG3 metrics bar */
        updateTopUtilityButtons(w, h);
        layoutEditToolbar(w, h);

        /* 3. Classic Vita gamepad layout + custom group offsets/scales */
        float btnR = uiH * 0.072f;
        float padStep = btnR * 1.92f;
        float sidePad = Math.max(uiH * 0.055f, safeW * 0.028f);

        float dpadSc = clsSc[0];
        float dpadCx = safeL + sidePad + padStep * 1.15f + clsDx[0] * safeW;
        float dpadCy = safeT + safeH * 0.62f + clsDy[0] * safeH;
        float dStep = padStep * dpadSc, dR = btnR * dpadSc;
        classicControls[0].cx = dpadCx;         classicControls[0].cy = dpadCy - dStep; classicControls[0].r = dR;
        classicControls[1].cx = dpadCx;         classicControls[1].cy = dpadCy + dStep; classicControls[1].r = dR;
        classicControls[2].cx = dpadCx - dStep; classicControls[2].cy = dpadCy;         classicControls[2].r = dR;
        classicControls[3].cx = dpadCx + dStep; classicControls[3].cy = dpadCy;         classicControls[3].r = dR;
        clsGrpCx[0] = dpadCx; clsGrpCy[0] = dpadCy; clsGrpR[0] = dStep + dR * 1.05f;

        float faceSc = clsSc[1];
        float faceCx = safeR - sidePad - padStep * 1.15f + clsDx[1] * safeW;
        float faceCy = safeT + safeH * 0.62f + clsDy[1] * safeH;
        float fStep = padStep * faceSc, fR = btnR * faceSc;
        classicControls[4].cx = faceCx;         classicControls[4].cy = faceCy - fStep; classicControls[4].r = fR;
        classicControls[5].cx = faceCx + fStep; classicControls[5].cy = faceCy;         classicControls[5].r = fR;
        classicControls[6].cx = faceCx;         classicControls[6].cy = faceCy + fStep; classicControls[6].r = fR;
        classicControls[7].cx = faceCx - fStep; classicControls[7].cy = faceCy;         classicControls[7].r = fR;
        clsGrpCx[1] = faceCx; clsGrpCy[1] = faceCy; clsGrpR[1] = fStep + fR * 1.05f;

        float shW = uiH * 0.145f, shH = uiH * 0.056f;
        classicControls[8].cx = safeL + sidePad + shW + clsDx[2] * safeW;
        classicControls[8].cy = safeT + safeH * 0.11f + clsDy[2] * safeH;
        classicControls[8].hw = shW * clsSc[2];
        classicControls[8].hh = shH * clsSc[2];
        clsGrpCx[2] = classicControls[8].cx; clsGrpCy[2] = classicControls[8].cy; clsGrpR[2] = classicControls[8].hw;

        classicControls[9].cx = safeR - sidePad - shW + clsDx[3] * safeW;
        classicControls[9].cy = safeT + safeH * 0.11f + clsDy[3] * safeH;
        classicControls[9].hw = shW * clsSc[3];
        classicControls[9].hh = shH * clsSc[3];
        clsGrpCx[3] = classicControls[9].cx; clsGrpCy[3] = classicControls[9].cy; clsGrpR[3] = classicControls[9].hw;

        float smW = uiH * 0.088f, smH = uiH * 0.044f;
        classicControls[10].cx = safeL + safeW * 0.34f + clsDx[4] * safeW;
        classicControls[10].cy = safeB - safeH * 0.10f + clsDy[4] * safeH;
        classicControls[10].hw = smW * clsSc[4];
        classicControls[10].hh = smH * clsSc[4];
        clsGrpCx[4] = classicControls[10].cx; clsGrpCy[4] = classicControls[10].cy; clsGrpR[4] = classicControls[10].hw;

        classicControls[11].cx = safeL + safeW * 0.66f + clsDx[5] * safeW;
        classicControls[11].cy = safeB - safeH * 0.10f + clsDy[5] * safeH;
        classicControls[11].hw = smW * clsSc[5];
        classicControls[11].hh = smH * clsSc[5];
        clsGrpCx[5] = classicControls[11].cx; clsGrpCy[5] = classicControls[11].cy; clsGrpR[5] = classicControls[11].hw;

        float defLsCx = Math.min(safeL + sidePad + padStep * 2.93f, safeL + safeW * 0.38f);
        float defRsCx = Math.max(safeR - sidePad - padStep * 2.93f, safeL + safeW * 0.62f);

        leftStick.baseR = uiH * 0.098f * clsSc[6];
        leftStick.knobR = uiH * 0.047f * clsSc[6];
        leftStick.cx = defLsCx + clsDx[6] * safeW;
        leftStick.cy = safeT + safeH * 0.42f + clsDy[6] * safeH;
        leftStick.reset();
        clsGrpCx[6] = leftStick.cx; clsGrpCy[6] = leftStick.cy; clsGrpR[6] = leftStick.baseR;

        rightStick.baseR = uiH * 0.098f * clsSc[7];
        rightStick.knobR = uiH * 0.047f * clsSc[7];
        rightStick.cx = defRsCx + clsDx[7] * safeW;
        rightStick.cy = safeT + safeH * 0.42f + clsDy[7] * safeH;
        rightStick.reset();
        clsGrpCx[7] = rightStick.cx; clsGrpCy[7] = rightStick.cy; clsGrpR[7] = rightStick.baseR;

        /* 4. Rhythm Ring layout (960x544 base + custom per-control offsets/scales, incl. SCR) */
        float scaleX = gw / (960f * srcW);
        float scaleY = gh / (544f * srcH);
        float scaleU = Math.min(scaleX, scaleY);
        float rr = 50f * scaleU;

        float[][] basePts = {
            {102f, 88f}, {60f, 272f}, {102f, 456f},
            {858f, 88f}, {900f, 272f}, {858f, 456f}
        };
        for (int i = 0; i < 6; i++) {
            ringControls[i].cx = gx + ((basePts[i][0] / 960f - srcU) / srcW) * gw + ringDx[i] * gw;
            ringControls[i].cy = gy + ((basePts[i][1] / 544f - srcV) / srcH) * gh + ringDy[i] * gh;
            ringControls[i].r = rr * ringSc[i];
        }

        float scrR = 44f * scaleU;
        ringControls[6].cx = gx + ((240f / 960f - srcU) / srcW) * gw + ringDx[6] * gw;
        ringControls[6].cy = gy + ((244f / 544f - srcV) / srcH) * gh + ringDy[6] * gh;
        ringControls[6].r = scrR * ringSc[6];

        ringControls[7].cx = gx + ((720f / 960f - srcU) / srcW) * gw + ringDx[7] * gw;
        ringControls[7].cy = gy + ((244f / 544f - srcV) / srcH) * gh + ringDy[7] * gh;
        ringControls[7].r = scrR * ringSc[7];

        float leftBar = gx - safeL;
        float rightBar = safeR - (gx + gw);
        float minBar = Math.min(leftBar, rightBar);
        float rSmW = smW * 0.9f;
        float rSmH = smH;
        float selCx, staCx;
        if (minBar >= smW * 1.5f) {
            rSmW = Math.min(rSmW, minBar * 0.44f);
            selCx = safeL + leftBar * 0.5f;
            staCx = gx + gw + rightBar * 0.5f;
        } else {
            selCx = Math.max(safeL + rSmW * 1.15f, gx + gw * 0.22f);
            staCx = Math.min(safeR - rSmW * 1.15f, gx + gw * 0.78f);
        }
        float rTopY = Math.max(safeT + rSmH * 1.35f, safeT + uiH * 0.085f);
        ringControls[8].cx = selCx + ringDx[8] * gw;
        ringControls[8].cy = rTopY + ringDy[8] * gh;
        ringControls[8].hw = rSmW * ringSc[8];
        ringControls[8].hh = rSmH * ringSc[8];

        ringControls[9].cx = staCx + ringDx[9] * gw;
        ringControls[9].cy = rTopY + ringDy[9] * gh;
        ringControls[9].hw = rSmW * ringSc[9];
        ringControls[9].hh = rSmH * ringSc[9];
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float h = getHeight();
        if (h <= 0f) return;

        Paint.FontMetrics fm;
        if (!editMode) {
            /* Draw compact PDG3-style utility buttons (auto-shifted around metrics bar) */
            boolean drawUtil = !hiddenByGamepad && !userHiddenHud && !hidePill;
            if (drawUtil) {
                strokePaint.setStrokeWidth(Math.max(2f, h * 0.0028f));

                fillPaint.setColor(Color.argb(editBtnPressed ? 215 : 130, 20, 24, 38));
                strokePaint.setColor(editBtnPressed ? Color.argb(255, 255, 224, 27) : Color.argb(175, 110, 220, 255));
                canvas.drawCircle(editBtnCx, editBtnCy, editBtnR, fillPaint);
                canvas.drawCircle(editBtnCx, editBtnCy, editBtnR, strokePaint);
                textPaint.setTextSize(editBtnR * 0.92f);
                textPaint.setColor(Color.argb(240, 255, 255, 255));
                fm = textPaint.getFontMetrics();
                canvas.drawText("\u270E", editBtnCx, editBtnCy - (fm.ascent + fm.descent) * 0.5f, textPaint);

                fillPaint.setColor(Color.argb(hideBtnPressed ? 215 : 130, 34, 22, 32));
                strokePaint.setColor(hideBtnPressed ? Color.argb(255, 255, 110, 130) : Color.argb(175, 255, 150, 165));
                canvas.drawCircle(hideBtnCx, hideBtnCy, hideBtnR, fillPaint);
                canvas.drawCircle(hideBtnCx, hideBtnCy, hideBtnR, strokePaint);
                textPaint.setTextSize(hideBtnR * 0.88f);
                textPaint.setColor(Color.argb(240, 255, 230, 235));
                fm = textPaint.getFontMetrics();
                canvas.drawText("\u2715", hideBtnCx, hideBtnCy - (fm.ascent + fm.descent) * 0.5f, textPaint);
            }
            if (hiddenByGamepad || userHiddenHud || mode == MODE_OFF) return;
        } else {
            /* Subtle dark scrim in Edit Mode so control borders & toolbar pop cleanly */
            fillPaint.setColor(Color.argb(80, 7, 6, 12));
            canvas.drawRect(0, 0, getWidth(), getHeight(), fillPaint);
        }

        boolean ring = editMode ? editRing : isRingActive();
        Control[] ctrls = ring ? ringControls : classicControls;
        int fillAlphaBase = editMode ? 90 : Math.max(10, Math.min(220, Math.round((ring ? 36 : 68) * opacityScale)));
        int fillAlphaHit = Math.max(60, Math.min(255, Math.round((ring ? 165 : 190) * opacityScale)));
        int strokeAlpha = editMode ? 225 : Math.max(40, Math.min(255, Math.round((ring ? 185 : 175) * opacityScale)));
        strokePaint.setStrokeWidth(Math.max(3f, h * 0.0045f));

        for (int i = 0; i < ctrls.length; i++) {
            Control c = ctrls[i];
            int cr = Color.red(c.accent), cg = Color.green(c.accent), cb = Color.blue(c.accent);
            fillPaint.setColor(Color.argb(c.pressed ? fillAlphaHit : fillAlphaBase, cr / 4, cg / 4, cb / 4));
            strokePaint.setColor(Color.argb(c.pressed ? 255 : strokeAlpha, cr, cg, cb));
            if (c.rectMode) {
                tmpRect.set(c.cx - c.hw, c.cy - c.hh, c.cx + c.hw, c.cy + c.hh);
                float rad = c.hh * 0.65f;
                canvas.drawRoundRect(tmpRect, rad, rad, fillPaint);
                canvas.drawRoundRect(tmpRect, rad, rad, strokePaint);
                textPaint.setTextSize(c.hh * 0.95f);
            } else {
                canvas.drawCircle(c.cx, c.cy, c.r, fillPaint);
                canvas.drawCircle(c.cx, c.cy, c.r, strokePaint);
                textPaint.setTextSize(c.r * (c.isScratch ? 0.54f : 0.72f));
            }
            textPaint.setColor(Color.argb(c.pressed ? 255 : (ring ? 215 : 230), 255, 255, 255));
            fm = textPaint.getFontMetrics();
            canvas.drawText(c.label, c.cx, c.cy - (fm.ascent + fm.descent) * 0.5f, textPaint);
        }

        if (!ring) {
            drawStick(canvas, leftStick, h);
            drawStick(canvas, rightStick, h);
        }

        if (editMode) {
            drawEditHighlightsAndToolbar(canvas, ring);
        }
    }

    private void drawEditHighlightsAndToolbar(Canvas canvas, boolean ring) {
        int gold = Color.rgb(255, 224, 27);
        strokePaint.setStrokeWidth(Math.max(3f, getHeight() * 0.0042f));
        if (ring) {
            Control sel = ringControls[Math.max(0, Math.min(RING_COUNT - 1, editSelected))];
            strokePaint.setColor(gold);
            if (sel.rectMode) {
                tmpRect.set(sel.cx - sel.hw - 5f, sel.cy - sel.hh - 5f, sel.cx + sel.hw + 5f, sel.cy + sel.hh + 5f);
                canvas.drawRoundRect(tmpRect, sel.hh * 0.7f, sel.hh * 0.7f, strokePaint);
            } else {
                canvas.drawCircle(sel.cx, sel.cy, sel.r + 6f, strokePaint);
            }
            canvas.drawLine(sel.cx - 10f, sel.cy, sel.cx + 10f, sel.cy, strokePaint);
            canvas.drawLine(sel.cx, sel.cy - 10f, sel.cx, sel.cy + 10f, strokePaint);
        } else {
            int gi = Math.max(0, Math.min(CLS_COUNT - 1, editSelected));
            strokePaint.setColor(gold);
            if (gi >= 2 && gi <= 5) {
                Control sel = classicControls[gi + 6];
                tmpRect.set(sel.cx - sel.hw - 5f, sel.cy - sel.hh - 5f, sel.cx + sel.hw + 5f, sel.cy + sel.hh + 5f);
                canvas.drawRoundRect(tmpRect, sel.hh * 0.7f, sel.hh * 0.7f, strokePaint);
            } else {
                canvas.drawCircle(clsGrpCx[gi], clsGrpCy[gi], clsGrpR[gi] + 6f, strokePaint);
            }
            canvas.drawLine(clsGrpCx[gi] - 10f, clsGrpCy[gi], clsGrpCx[gi] + 10f, clsGrpCy[gi], strokePaint);
            canvas.drawLine(clsGrpCx[gi], clsGrpCy[gi] - 10f, clsGrpCx[gi], clsGrpCy[gi] + 10f, strokePaint);
        }

        /* Floating toolbar */
        float d = getResources().getDisplayMetrics().density;
        fillPaint.setColor(Color.argb(235, 13, 12, 22));
        strokePaint.setColor(gold);
        strokePaint.setStrokeWidth(Math.max(2f, 1.5f * d));
        canvas.drawRoundRect(editToolbarRect, 4f * d, 4f * d, fillPaint);
        canvas.drawRoundRect(editToolbarRect, 4f * d, 4f * d, strokePaint);

        float curSc = ring ? ringSc[editSelected] : clsSc[editSelected];
        String scTxt = Math.round(curSc * 100f) + "%";
        drawTbPill(canvas, tbClsRect,  "CLASSIC",   !ring, false, d);
        drawTbPill(canvas, tbRingRect, "DUAL RING", ring,  false, d);
        drawTbPill(canvas, tbMinusRect, "-",        false, false, d);
        drawTbPill(canvas, tbScaleRect, scTxt,      false, false, d);
        drawTbPill(canvas, tbPlusRect,  "+",        false, false, d);
        drawTbPill(canvas, tbResetRect, "RESET",    false, true,  d);
        drawTbPill(canvas, tbDoneRect,  "LISTO",    true,  false, d);

        /* Subtle selected control hint right below toolbar */
        String name = ring ? RING_NAMES[editSelected] : CLS_NAMES[editSelected];
        String hint = "EDIT: " + name + "  \u00B7  " + scTxt + "  \u00B7  ARRASTRA PARA MOVER";
        textPaint.setTextSize(Math.max(10f * d, 9.5f * getResources().getDisplayMetrics().scaledDensity));
        float hw = textPaint.measureText(hint) * 0.5f + 10f * d;
        float hy = editToolbarRect.bottom + 14f * d;
        tmpRect.set(editToolbarRect.centerX() - hw, hy - 9f * d, editToolbarRect.centerX() + hw, hy + 9f * d);
        fillPaint.setColor(Color.argb(200, 12, 12, 22));
        canvas.drawRoundRect(tmpRect, 3f * d, 3f * d, fillPaint);
        textPaint.setColor(gold);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(hint, editToolbarRect.centerX(), tmpRect.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint);
    }

    private void drawTbPill(Canvas canvas, RectF r, String txt, boolean active, boolean danger, float d) {
        int bg = active ? Color.rgb(255, 224, 27) : (danger ? Color.rgb(72, 24, 34) : Color.rgb(30, 28, 44));
        int bdr = active ? Color.rgb(255, 224, 27) : (danger ? Color.rgb(255, 96, 108) : Color.rgb(88, 84, 118));
        int fg = active ? Color.rgb(16, 14, 22) : Color.WHITE;
        fillPaint.setColor(bg);
        strokePaint.setColor(bdr);
        strokePaint.setStrokeWidth(Math.max(1f, d));
        canvas.drawRoundRect(r, 3f * d, 3f * d, fillPaint);
        canvas.drawRoundRect(r, 3f * d, 3f * d, strokePaint);
        textPaint.setTextSize(Math.max(9.5f * d, r.height() * 0.38f));
        textPaint.setColor(fg);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(txt, r.centerX(), r.centerY() - (fm.ascent + fm.descent) * 0.5f, textPaint);
    }

    private void drawStick(Canvas canvas, Stick s, float h) {
        fillPaint.setColor(Color.argb(editMode ? 90 : 46, 20, 26, 40));
        canvas.drawCircle(s.cx, s.cy, s.baseR, fillPaint);
        strokePaint.setStrokeWidth(Math.max(2.5f, h * 0.0038f));
        strokePaint.setColor(Color.argb(editMode ? 220 : 120, 180, 200, 230));
        canvas.drawCircle(s.cx, s.cy, s.baseR, strokePaint);
        fillPaint.setColor(Color.argb(s.pointerId >= 0 ? 185 : 95, 160, 205, 255));
        canvas.drawCircle(s.kx, s.ky, s.knobR, fillPaint);
    }

    private int hitControl(Control[] ctrls, float x, float y) {
        float slop = isRingActive() ? ringSlop : 1.22f;
        for (int i = 0; i < ctrls.length; i++) {
            if (ctrls[i].hit(x, y, slop)) return i;
        }
        return -1;
    }

    private int hitClassicGroup(float x, float y) {
        for (int i = 0; i < CLS_COUNT; i++) {
            if (i >= 2 && i <= 5) {
                if (classicControls[i + 6].hit(x, y, 1.3f)) return i;
            } else {
                float dx = x - clsGrpCx[i], dy = y - clsGrpCy[i];
                if (dx * dx + dy * dy <= (clsGrpR[i] * 1.15f) * (clsGrpR[i] * 1.15f)) return i;
            }
        }
        return -1;
    }

    private boolean hitCircle(float x, float y, float cx, float cy, float r) {
        float dx = x - cx, dy = y - cy;
        float rr = r * 1.25f;
        return dx * dx + dy * dy <= rr * rr;
    }

    private boolean handleEditTouch(MotionEvent ev) {
        int action = ev.getActionMasked();
        int idx = ev.getActionIndex();
        float x = ev.getX(idx), y = ev.getY(idx);
        int pid = ev.getPointerId(idx);

        if (action == MotionEvent.ACTION_DOWN) {
            if (tbClsRect.contains(x, y)) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.MOVE);
                editRing = false;
                editSelected = 0;
                invalidate();
                return true;
            }
            if (tbRingRect.contains(x, y)) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.MOVE);
                editRing = true;
                editSelected = 6;
                invalidate();
                return true;
            }
            if (tbMinusRect.contains(x, y)) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.MOVE);
                stepSelectedScale(-0.10f);
                return true;
            }
            if (tbPlusRect.contains(x, y)) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.MOVE);
                stepSelectedScale(0.10f);
                return true;
            }
            if (tbScaleRect.contains(x, y)) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.MOVE);
                if (editRing) ringSc[editSelected] = 1f;
                else clsSc[editSelected] = 1f;
                saveCustomLayouts();
                layoutAll(getWidth(), getHeight());
                invalidate();
                return true;
            }
            if (tbResetRect.contains(x, y)) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.ALERT);
                resetCustomLayout(editRing);
                return true;
            }
            if (tbDoneRect.contains(x, y)) {
                UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
                exitEditMode(true);
                return true;
            }

            if (editRing) {
                int hit = -1;
                for (int i = 0; i < RING_COUNT; i++) {
                    if (ringControls[i].hit(x, y, 1.30f)) { hit = i; break; }
                }
                if (hit >= 0) {
                    editSelected = hit;
                    editDragPtrId = pid;
                    editLastX = x;
                    editLastY = y;
                    invalidate();
                }
            } else {
                int hit = hitClassicGroup(x, y);
                if (hit >= 0) {
                    editSelected = hit;
                    editDragPtrId = pid;
                    editLastX = x;
                    editLastY = y;
                    invalidate();
                }
            }
            return true;
        } else if (action == MotionEvent.ACTION_MOVE && editDragPtrId != -1) {
            int pIdx = ev.findPointerIndex(editDragPtrId);
            if (pIdx >= 0) {
                float mx = ev.getX(pIdx), my = ev.getY(pIdx);
                float dx = mx - editLastX, dy = my - editLastY;
                editLastX = mx;
                editLastY = my;
                if (editRing) {
                    float gw = Math.max(1f, gameRect.width());
                    float gh = Math.max(1f, gameRect.height());
                    ringDx[editSelected] = clamp(ringDx[editSelected] + dx / gw, -0.45f, 0.45f);
                    ringDy[editSelected] = clamp(ringDy[editSelected] + dy / gh, -0.45f, 0.45f);
                } else {
                    clsDx[editSelected] = clamp(clsDx[editSelected] + dx / lastSafeW, -0.45f, 0.45f);
                    clsDy[editSelected] = clamp(clsDy[editSelected] + dy / lastSafeH, -0.45f, 0.45f);
                }
                layoutAll(getWidth(), getHeight());
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (editDragPtrId != -1) {
                saveCustomLayouts();
                editDragPtrId = -1;
            }
            return true;
        }
        return true;
    }

    private void stepSelectedScale(float delta) {
        if (editRing) {
            ringSc[editSelected] = clamp(ringSc[editSelected] + delta, 0.65f, 1.60f);
        } else {
            clsSc[editSelected] = clamp(clsSc[editSelected] + delta, 0.65f, 1.60f);
        }
        saveCustomLayouts();
        layoutAll(getWidth(), getHeight());
        invalidate();
    }

    private int slotForPointer(int pid) {
        for (int i = 0; i < ptrIds.length; i++) {
            if (ptrIds[i] == pid) return i;
        }
        return -1;
    }

    private int freeSlot() {
        for (int i = 0; i < ptrIds.length; i++) {
            if (ptrIds[i] == -1) return i;
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (blockedByMenu) return false;
        if (editMode) return handleEditTouch(ev);
        if (hiddenByGamepad || userHiddenHud) return false;

        int action = ev.getActionMasked();
        int idx = ev.getActionIndex();
        boolean ring = isRingActive();
        Control[] ctrls = activeControls();
        boolean utilVisible = !hidePill;
        boolean consumed = false;
        boolean dirty = false;

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int pid = ev.getPointerId(idx);
            float x = ev.getX(idx), y = ev.getY(idx);
            if (utilVisible && hitCircle(x, y, hideBtnCx, hideBtnCy, hideBtnR)) {
                hideBtnPressed = true;
                hideBtnPtrId = pid;
                consumed = true;
                dirty = true;
            } else if (utilVisible && hitCircle(x, y, editBtnCx, editBtnCy, editBtnR)) {
                editBtnPressed = true;
                editBtnPtrId = pid;
                consumed = true;
                dirty = true;
            } else if (mode != MODE_OFF) {
                int ci = hitControl(ctrls, x, y);
                if (ci >= 0) {
                    int sl = freeSlot();
                    if (sl >= 0) {
                        ptrIds[sl] = pid;
                        ptrControl[sl] = ci;
                    }
                    ctrls[ci].pressed = true;
                    if (hapticEnabled) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY,
                            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    }
                    consumed = true;
                    dirty = true;
                } else if (!ring && leftStick.pointerId == -1 && leftStick.hit(x, y)) {
                    leftStick.pointerId = pid;
                    leftStick.update(x, y);
                    consumed = true;
                    dirty = true;
                } else if (!ring && rightStick.pointerId == -1 && rightStick.hit(x, y)) {
                    rightStick.pointerId = pid;
                    rightStick.update(x, y);
                    consumed = true;
                    dirty = true;
                }
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            int n = ev.getPointerCount();
            for (int i = 0; i < n; i++) {
                int pid = ev.getPointerId(i);
                float x = ev.getX(i), y = ev.getY(i);
                if (pid == editBtnPtrId || pid == hideBtnPtrId) {
                    consumed = true;
                    continue;
                }
                if (mode == MODE_OFF) continue;
                if (!ring && pid == leftStick.pointerId) {
                    leftStick.update(x, y);
                    consumed = true;
                    dirty = true;
                    continue;
                }
                if (!ring && pid == rightStick.pointerId) {
                    rightStick.update(x, y);
                    consumed = true;
                    dirty = true;
                    continue;
                }
                int sl = slotForPointer(pid);
                if (sl >= 0) {
                    consumed = true;
                    int ci = hitControl(ctrls, x, y);
                    if (ci != ptrControl[sl]) {
                        ptrControl[sl] = ci;
                        dirty = true;
                    }
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            int pid = ev.getPointerId(idx);
            if (pid == hideBtnPtrId) {
                float x = ev.getX(idx), y = ev.getY(idx);
                hideBtnPressed = false;
                hideBtnPtrId = -1;
                if (utilVisible && hitCircle(x, y, hideBtnCx, hideBtnCy, hideBtnR) && hideHudListener != null) {
                    hideHudListener.onQuickHideHud();
                } else {
                    invalidate();
                }
                return true;
            }
            if (pid == editBtnPtrId) {
                float x = ev.getX(idx), y = ev.getY(idx);
                editBtnPressed = false;
                editBtnPtrId = -1;
                if (utilVisible && hitCircle(x, y, editBtnCx, editBtnCy, editBtnR)) {
                    UiSfxPlayer.play(getContext(), UiSfxPlayer.Sfx.CONFIRM);
                    enterEditMode();
                } else {
                    invalidate();
                }
                return true;
            }
            if (!ring && pid == leftStick.pointerId) {
                leftStick.reset();
                consumed = true;
                dirty = true;
            } else if (!ring && pid == rightStick.pointerId) {
                rightStick.reset();
                consumed = true;
                dirty = true;
            } else {
                int sl = slotForPointer(pid);
                if (sl >= 0) {
                    ptrIds[sl] = -1;
                    ptrControl[sl] = -1;
                    consumed = true;
                    dirty = true;
                }
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            editBtnPressed = false;
            editBtnPtrId = -1;
            hideBtnPressed = false;
            hideBtnPtrId = -1;
            clearTouchesAndFlush();
            invalidate();
            return true;
        }

        if (dirty) {
            recomputeAndPush();
            invalidate();
        }
        return consumed;
    }

    private void recomputeAndPush() {
        Control[] ctrls = activeControls();
        for (Control c : ctrls) c.pressed = false;
        int mask = 0;
        int lx = 128, ly = 128, rx = 128, ry = 128;
        boolean ring = isRingActive();

        for (int i = 0; i < ptrIds.length; i++) {
            int ci = ptrControl[i];
            if (ptrIds[i] != -1 && ci >= 0 && ci < ctrls.length) {
                Control c = ctrls[ci];
                c.pressed = true;
                if (c.isScratch) {
                    if (c.isLeftScratch) lx = 255;
                    else rx = 255;
                } else {
                    mask |= c.bit;
                }
            }
        }
        if (!ring) {
            lx = leftStick.axisX();
            ly = leftStick.axisY();
            rx = rightStick.axisX();
            ry = rightStick.axisY();
        }
        pushInput(mask, lx, ly, rx, ry);
    }

    private void pushInput(int mask, int lx, int ly, int rx, int ry) {
        if (mask == lastMask && lx == lastLx && ly == lastLy && rx == lastRx && ry == lastRy) return;
        lastMask = mask;
        lastLx = lx;
        lastLy = ly;
        lastRx = rx;
        lastRy = ry;
        try {
            P4dActivity.nativeSetVirtualPad(mask, lx, ly, rx, ry);
        } catch (UnsatisfiedLinkError ignored) {
        }
    }
}
