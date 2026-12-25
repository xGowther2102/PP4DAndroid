package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import java.io.File;
import org.libsdl.app.SDLActivity;

public class P4dActivity extends SDLActivity {
    public static native void nativeSetVirtualPad(int buttons, int lx, int ly, int rx, int ry);
    public static native int nativeGetGameplayState();
    public static native int nativeGetPresentViewport(float[] out);
    public static native String nativeGetDebugText();
    public static native Object[] nativePollTrophyToast();
    public static native void nativeAppendLog(String tag, String msg);
    public static native void nativeSetCheatConfig(int[] cfg);
    public static native int nativeApplySaveCheat(int action);

    private boolean sessionBannerLogged = false;

    private TouchOverlayView touchOverlay;
    private InGameMenuOverlay menuOverlay;
    private TextView perfHudView;
    private PerfHudMonitor perfMonitor;
    private LinearLayout trophyToastView;
    private File trophyTrpFile;
    private int insetL, insetT, insetR, insetB;
    private final Runnable hideTrophyToast = new Runnable() {
        @Override public void run() {
            if (trophyToastView != null) {
                trophyToastView.animate().alpha(0f).translationX(PersonaTheme.dp(P4dActivity.this, 36)).setDuration(240L)
                    .withEndAction(() -> { if (trophyToastView != null) trophyToastView.setVisibility(View.GONE); }).start();
            }
        }
    };
    private IniStore ini;
    private GamepadRemapper.RuntimeTable gpRemap = new GamepadRemapper.RuntimeTable();
    private InputManager inputManager;
    private boolean physicalPadConnected = false;
    private boolean exiting = false;
    private boolean backCallbackRegistered = false;
    private final InputManager.InputDeviceListener inputListener = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int deviceId) { syncGamepadAutoHide(true); }
        @Override public void onInputDeviceRemoved(int deviceId) { syncGamepadAutoHide(true); }
        @Override public void onInputDeviceChanged(int deviceId) { syncGamepadAutoHide(false); }
    };
    private final float[] presentVp = new float[8];
    private final int[] surfLoc = new int[2];
    private final int[] overlayLoc = new int[2];
    private final Handler pollHandler = new Handler(Looper.getMainLooper());
    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (touchOverlay != null) {
                syncSurfaceBounds();
                try {
                    touchOverlay.setGameplayState(nativeGetGameplayState());
                    if (nativeGetPresentViewport(presentVp) != 0) {
                        touchOverlay.setPresentViewport(presentVp);
                    }
                    String dbg = nativeGetDebugText();
                    if (!sessionBannerLogged) {
                        sessionBannerLogged = true;
                        logSessionBannerOnce();
                    }
                    touchOverlay.setDebugText(dbg);
                    if (perfMonitor != null) perfMonitor.setEngineDebugText(dbg);
                    if (menuOverlay != null && menuOverlay.isOpen()) {
                        menuOverlay.updateTelemetry(dbg);
                    }
                    pollTrophyToast();
                } catch (UnsatisfiedLinkError ignored) {
                }
            }
            pollHandler.postDelayed(this, 120);
        }
    };

    private void applyCutoutMode() {
        Window w = getWindow();
        if (w == null) return;
        WindowManager.LayoutParams lp = w.getAttributes();
        int desired = (Build.VERSION.SDK_INT >= 30)
            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (lp.layoutInDisplayCutoutMode != desired) {
            lp.layoutInDisplayCutoutMode = desired;
            w.setAttributes(lp);
        }
    }

    private void pushCheatConfigToNative() {
        try {
            if (ini != null) nativeSetCheatConfig(ini.cheatConfigArray());
        } catch (UnsatisfiedLinkError ignored) {
        }
    }

    private int safeApplySaveCheat(int action) {
        try {
            return nativeApplySaveCheat(action);
        } catch (UnsatisfiedLinkError ignored) {
            return -1;
        }
    }

    private void syncSurfaceBounds() {
        if (touchOverlay == null || mSurface == null) return;
        int sw = mSurface.getWidth();
        int sh = mSurface.getHeight();
        if (sw <= 0 || sh <= 0) return;
        mSurface.getLocationInWindow(surfLoc);
        touchOverlay.getLocationInWindow(overlayLoc);
        touchOverlay.setSurfaceBounds(
            surfLoc[0] - overlayLoc[0],
            surfLoc[1] - overlayLoc[1],
            sw,
            sh
        );
    }

    @Override
    protected String[] getLibraries() {
        return new String[] { "SDL3", "p4d" };
    }

    @Override
    protected String getMainSharedObject() {
        return "libp4d.so";
    }

    @Override
    protected String[] getArguments() {
        File root = new File(Environment.getExternalStorageDirectory(), "PP4DAndroid");
        return new String[] { root.getAbsolutePath() };
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ini = IniStore.loadDefault();
        DumpChecker.installJavaCrashHandler(this, ":game");
        ini.applyToEnvironment();
        ModManager.PreparedMods pm = ModManager.prepareMergedCache(ini);
        try {
            if (pm != null && pm.cpkPath != null) android.system.Os.setenv("RECOMP_MOD_CPK", pm.cpkPath, true);
            else android.system.Os.unsetenv("RECOMP_MOD_CPK");
            if (pm != null && pm.stringsPath != null) android.system.Os.setenv("RECOMP_MOD_STRINGS", pm.stringsPath, true);
            else android.system.Os.unsetenv("RECOMP_MOD_STRINGS");
        } catch (Exception ignored) {
        }
        UiSfxPlayer.init(this);
        UiSfxPlayer.setEnabled(this, ini.getInt("ui_sfx", 1) != 0);
        gpRemap = GamepadRemapper.loadRuntimeTable(this);
        super.onCreate(savedInstanceState);
        applyCutoutMode();
        trophyTrpFile = TrophyPackReader.findTrpFile(new File(IniStore.BASE_DIR));
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Exception ignored) {
                }
            }
        }
        touchOverlay = new TouchOverlayView(this);
        Intent in = getIntent();
        int padMode = in != null ? in.getIntExtra("pad_mode", ini.getInt("pad_mode", 1)) : ini.getInt("pad_mode", 1);
        int opacity = in != null ? in.getIntExtra("touch_opacity", ini.getInt("touch_opacity", 75)) : ini.getInt("touch_opacity", 75);
        boolean dbgHud = in != null ? in.getBooleanExtra("debug_hud", ini.getInt("debug_hud", 1) != 0) : (ini.getInt("debug_hud", 1) != 0);
        touchOverlay.applyLauncherConfig(padMode, opacity, dbgHud);
        touchOverlay.setHapticEnabled(ini.getInt("pad_haptic", 0) != 0);
        touchOverlay.setRingSlop(ini.getFloat("pad_ring_slop", 1.22f));
        touchOverlay.setPillHidden(ini.getInt("pad_hide_pill", 0) != 0);
        touchOverlay.setUserHiddenHud(ini.getInt("user_hide_hud", 0) != 0);
        touchOverlay.setHideHudListener(new TouchOverlayView.HideHudListener() {
            @Override
            public void onQuickHideHud() {
                touchOverlay.setUserHiddenHud(true);
                ini.putInt("user_hide_hud", 1);
                ini.save();
                UiSfxPlayer.play(P4dActivity.this, UiSfxPlayer.Sfx.TOGGLE_OFF);
                if (menuOverlay != null) menuOverlay.syncHudToggleLabel();
                boolean es = ini.isSpanish();
                Toast.makeText(P4dActivity.this,
                    es ? "HUD t\u00E1ctil oculto \u00B7 Pulsa Atr\u00E1s para restaurar"
                       : "Touch HUD hidden \u00B7 Press Back to restore",
                    Toast.LENGTH_SHORT).show();
            }
        });
        inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        if (inputManager != null) {
            inputManager.registerInputDeviceListener(inputListener, pollHandler);
        }
        syncGamepadAutoHide(false);
        touchOverlay.setModeChangeListener(new TouchOverlayView.ModeChangeListener() {
            @Override
            public void onModeChanged(int newMode) {
                ini.putInt("pad_mode", newMode);
                ini.save();
                if (menuOverlay != null) menuOverlay.syncPadModeLabel();
            }
        });
        menuOverlay = new InGameMenuOverlay(this, ini, touchOverlay, new InGameMenuOverlay.Listener() {
            @Override
            public void onOverlayVisibilityChanged(boolean open) {
                if (touchOverlay != null) touchOverlay.setBlockedByMenu(open);
            }

            @Override
            public void onConfirmExit() {
                exitToLauncher();
            }

            @Override
            public void onSyncAutoHide() {
                syncGamepadAutoHide(false);
            }

            @Override
            public void onPerfHudChanged() {
                applyPerfHudConfig();
        pushCheatConfigToNative();
            }

            @Override
            public void onOpenLayoutEditor() {
                if (touchOverlay != null) touchOverlay.enterEditMode();
            }

            @Override
            public void onCheatsChanged() {
                pushCheatConfigToNative();
            }

            @Override
            public void onApplySaveCheat(final int action) {
                new Thread(() -> {
                    final String bk = DumpChecker.backupSavesZip();
                    final int res = safeApplySaveCheat(action);
                    runOnUiThread(() -> {
                        boolean es = ini == null || ini.isSpanish();
                        String msg;
                        if (res == 1) {
                            msg = (action == 1 ? "+1,000,000 P$" : (es ? "Todo desbloqueado" : "Unlocked all"))
                                + (bk != null ? (es ? " (backup .zip OK)" : " (backup .zip OK)") : "");
                        } else if (res == -1) {
                            msg = es ? "Entra al men\u00FA del juego primero (save no cargado)" : "Enter the game menu first (save not loaded)";
                        } else {
                            msg = es ? "Sin cambios" : "No changes";
                        }
                        Toast.makeText(P4dActivity.this, msg, Toast.LENGTH_LONG).show();
                    });
                }).start();
            }
        });
        perfHudView = new TextView(this);
        perfHudView.setText("-- FPS");
        perfHudView.setTextColor(0xFF5CE68C);
        perfHudView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        perfHudView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        perfHudView.setSingleLine(true);
        perfHudView.setClickable(false);
        perfHudView.setFocusable(false);
        perfHudView.setPadding(PersonaTheme.dp(this, 8), PersonaTheme.dp(this, 3),
            PersonaTheme.dp(this, 8), PersonaTheme.dp(this, 3));
        perfHudView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> syncPadHudAvoidance());
        perfMonitor = new PerfHudMonitor(this, bar -> {
            if (perfHudView != null && perfHudView.getVisibility() == View.VISIBLE) {
                perfHudView.setText(bar);
                syncPadHudAvoidance();
            }
        });
        if (mLayout != null) {
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            );
            mLayout.addView(touchOverlay, lp);
            mLayout.addView(perfHudView);
            RelativeLayout.LayoutParams mlp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            );
            mLayout.addView(menuOverlay, mlp);
        }
        applyPerfHudConfig();
        pushCheatConfigToNative();
        if (Build.VERSION.SDK_INT >= 33 && !backCallbackRegistered) {
            backCallbackRegistered = true;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                new OnBackInvokedCallback() {
                    @Override
                    public void onBackInvoked() {
                        if (touchOverlay != null && touchOverlay.isEditMode()) {
                            touchOverlay.exitEditMode(true);
                            return;
                        }
                        if (menuOverlay != null) menuOverlay.handleBack();
                    }
                });
        }
        if (mSurface != null) {
            mSurface.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    syncSurfaceBounds();
                }
            });
        }
        touchOverlay.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (insets != null) {
                    DisplayCutout dc = insets.getDisplayCutout();
                    if (dc != null) {
                        insetL = dc.getSafeInsetLeft();
                        insetT = dc.getSafeInsetTop();
                        insetR = dc.getSafeInsetRight();
                        insetB = dc.getSafeInsetBottom();
                        touchOverlay.setSafeInsets(insetL, insetT, insetR, insetB);
                        if (menuOverlay != null) {
                            menuOverlay.setSafeInsets(insetL, insetT, insetR, insetB);
                        }
                    } else {
                        insetL = insetT = insetR = insetB = 0;
                        touchOverlay.setSafeInsets(0, 0, 0, 0);
                        if (menuOverlay != null) menuOverlay.setSafeInsets(0, 0, 0, 0);
                    }
                }
                applyPerfHudConfig();
        pushCheatConfigToNative();
                syncSurfaceBounds();
                return insets;
            }
        });
        touchOverlay.requestApplyInsets();
        if (getIntent() != null && getIntent().getBooleanExtra("test_trophy_toast", false)) {
            pollHandler.postDelayed(() -> showTrophyToast(0, "P", "Dancing All Night", "Obtained all trophies"), 2500);
        }
    }

    private void safeAppendLog(String tag, String msg) {
        try {
            nativeAppendLog(tag, msg);
        } catch (Throwable ignored) {
        }
    }

    private void logSessionBannerOnce() {
        String ver = BuildConfig.VERSION_NAME;
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {}
        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown";
        safeAppendLog("DIAG", "ver=" + ver + " dev=" + Build.MANUFACTURER + " " + Build.MODEL
            + " hw=" + Build.HARDWARE + " api=" + Build.VERSION.SDK_INT + " abi=" + abi
            + " locale=" + java.util.Locale.getDefault());
        if (ini != null) {
            safeAppendLog("DIAG", "ini scale=" + ini.getStr("render_scale", "1")
                + " aspect=" + ini.getStr("aspect", "fit")
                + " fps=" + ini.getStr("frame_rate", "60")
                + " movie30=" + ini.getStr("movie_30", "1")
                + " pm=" + ini.getStr("present_mode", "mailbox")
                + " fif=" + ini.getStr("frames_in_flight", "2")
                + " aniso=" + ini.getStr("anisotropy", "4")
                + " aa=" + ini.getStr("post_aa", "0")
                + " sharp=" + ini.getStr("sharpen", "0.0")
                + " abuf=" + ini.getStr("audio_buffers", "2")
                + " pad=" + ini.getStr("pad_mode", "1")
                + " prompts=" + ini.getStr("pad_prompts", "auto")
                + " lang=" + ini.getStr("lang", "auto")
                + " rootBoost=" + ini.getStr("root_kernel_boost", "0"));
        }
        java.util.List<String> pads = GamepadUtils.listConnectedControllers(false);
        safeAppendLog("INPUT", "pads=" + pads.size() + (pads.isEmpty() ? "" : (" [" + pads.get(0) + "]")));
        if (RootKernelBoost.isApplied()) {
            safeAppendLog("ROOT_BOOST", "active summary=" + RootKernelBoost.getLastSummary());
        }
    }

    private void applyPerfHudConfig() {
        if (perfHudView == null || perfMonitor == null || ini == null) return;
        perfMonitor.configure(ini);
        int st = perfMonitor.getStyle();
        boolean vis = (st != PerfHudMonitor.STYLE_OFF);
        PersonaTheme th = PersonaTheme.byId(ini.getStr("theme", "midnight"));
        int sizeIdx = Math.max(0, Math.min(2, ini.getInt("perf_hud_size", 1)));
        float sp = sizeIdx == 0 ? 8.2f : (sizeIdx == 2 ? 10.8f : 9.4f);
        perfHudView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        int bgPct = Math.max(0, Math.min(100, ini.getInt("perf_hud_bg", 80)));
        int bgAlpha = Math.round(255f * bgPct / 100f);
        if (bgAlpha > 0) {
            perfHudView.setBackground(th.topAccentBorderBox(this,
                Color.argb(bgAlpha, 11, 10, 20),
                Color.argb(Math.round(bgAlpha * 0.45f), 255, 255, 255),
                Color.argb(Math.max(bgAlpha, 200), Color.red(th.accent), Color.green(th.accent), Color.blue(th.accent)),
                2f));
        } else {
            perfHudView.setBackground(null);
        }
        perfHudView.setShadowLayer(bgAlpha < 65 ? 3.5f : 0f, 0f, 1.2f, 0xE6000000);
        int pos = Math.max(0, Math.min(2, ini.getInt("perf_hud_pos", PerfHudMonitor.POS_LEFT)));
        RelativeLayout.LayoutParams flp = new RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        flp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        flp.topMargin = Math.max(PersonaTheme.dp(this, 6), insetT + PersonaTheme.dp(this, 3));
        if (pos == PerfHudMonitor.POS_CENTER) {
            flp.addRule(RelativeLayout.CENTER_HORIZONTAL);
        } else if (pos == PerfHudMonitor.POS_RIGHT) {
            flp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
            flp.rightMargin = Math.max(PersonaTheme.dp(this, 10), insetR + PersonaTheme.dp(this, 6));
        } else {
            flp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
            flp.leftMargin = Math.max(PersonaTheme.dp(this, 10), insetL + PersonaTheme.dp(this, 6));
        }
        perfHudView.setLayoutParams(flp);
        perfHudView.setVisibility(vis ? View.VISIBLE : View.GONE);
        if (vis) perfMonitor.start();
        else perfMonitor.stop();
        perfHudView.post(this::syncPadHudAvoidance);
    }

    private void syncPadHudAvoidance() {
        if (touchOverlay == null || perfHudView == null || ini == null) return;
        boolean vis = perfHudView.getVisibility() == View.VISIBLE;
        int pos = Math.max(0, Math.min(2, ini.getInt("perf_hud_pos", PerfHudMonitor.POS_LEFT)));
        touchOverlay.setPerfHudBounds(vis, pos, perfHudView.getLeft(), perfHudView.getRight(), perfHudView.getBottom());
    }

    private void exitToLauncher() {
        if (exiting) return;
        exiting = true;
        pollHandler.removeCallbacks(pollTask);
        if (perfMonitor != null) perfMonitor.shutdown();
        safeAppendLog("LIFECYCLE", "exitToLauncher");
        if (RootKernelBoost.isApplied()) {
            RootKernelBoost.restore();
            safeAppendLog("ROOT_BOOST", "restored on exitToLauncher");
        }
        if (ini != null) ini.save();
        if (touchOverlay != null) touchOverlay.setBlockedByMenu(true);
        finish();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                Process.killProcess(Process.myPid());
            }
        }, 150);
    }

    private void syncGamepadAutoHide(boolean showToast) {
        boolean nowConnected = GamepadUtils.hasPhysicalGamepad();
        boolean changed = (nowConnected != physicalPadConnected);
        physicalPadConnected = nowConnected;
        boolean autoHide = ini != null && ini.getInt("pad_autohide", 1) != 0;
        if (touchOverlay != null) {
            touchOverlay.setHiddenByGamepad(autoHide && nowConnected);
        }
        if (changed) {
            safeAppendLog("INPUT", nowConnected ? "gamepad_connected" : "gamepad_disconnected");
        }
        if (showToast && changed && autoHide) {
            boolean es = ini == null || ini.isSpanish();
            String msg = nowConnected
                ? (es ? "Mando detectado: controles t\u00E1ctiles ocultos" : "Gamepad detected: touch controls hidden")
                : (es ? "Mando desconectado: controles t\u00E1ctiles activos" : "Gamepad disconnected: touch controls shown");
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int kc = event.getKeyCode();
        boolean fromPad = GamepadUtils.isRealGamepadEvent(event);
        if (kc == KeyEvent.KEYCODE_BUTTON_MODE) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (touchOverlay != null && touchOverlay.isEditMode()) {
                    touchOverlay.exitEditMode(true);
                } else if (menuOverlay != null) {
                    menuOverlay.handleBack();
                }
            }
            return true;
        }
        if (kc == KeyEvent.KEYCODE_BACK) {
            boolean menuOpen = menuOverlay != null && menuOverlay.isOpen();
            if (fromPad && !menuOpen) {
                int target = gpRemap != null ? gpRemap.translate(KeyEvent.KEYCODE_BUTTON_SELECT)
                    : KeyEvent.KEYCODE_BUTTON_SELECT;
                KeyEvent mapped = new KeyEvent(event.getDownTime(), event.getEventTime(),
                    event.getAction(), target, event.getRepeatCount(), event.getMetaState(),
                    event.getDeviceId(), event.getScanCode(), event.getFlags(), event.getSource());
                return super.dispatchKeyEvent(mapped);
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (touchOverlay != null && touchOverlay.isEditMode()) {
                    touchOverlay.exitEditMode(true);
                } else if (menuOverlay != null) {
                    menuOverlay.handleBack();
                }
            }
            return true;
        }
        if (fromPad && (menuOverlay == null || !menuOverlay.isOpen())
            && gpRemap != null && gpRemap.isRemapped(kc)) {
            int target = gpRemap.translate(kc);
            KeyEvent mapped = new KeyEvent(event.getDownTime(), event.getEventTime(),
                event.getAction(), target, event.getRepeatCount(), event.getMetaState(),
                event.getDeviceId(), event.getScanCode(), event.getFlags(), event.getSource());
            return super.dispatchKeyEvent(mapped);
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (touchOverlay != null && touchOverlay.isEditMode()) {
            touchOverlay.exitEditMode(true);
            return;
        }
        if (menuOverlay != null) menuOverlay.handleBack();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyCutoutMode();
            syncSurfaceBounds();
        }
    }

    private void pollTrophyToast() {
        Object[] arr;
        try {
            arr = nativePollTrophyToast();
        } catch (Throwable ignored) {
            return;
        }
        if (arr == null || arr.length < 4) return;
        int id = arr[0] instanceof Integer ? (Integer) arr[0] : -1;
        String grade = arr[1] instanceof String ? (String) arr[1] : "B";
        String name = arr[2] instanceof String ? (String) arr[2] : "";
        String detail = arr[3] instanceof String ? (String) arr[3] : "";
        safeAppendLog("TROPHY", "unlocked id=" + id + " grade=" + grade + " name=" + name);
        showTrophyToast(id, grade, name, detail);
    }

    private void showTrophyToast(int id, String grade, String name, String detail) {
        if (mLayout == null || isFinishing() || isDestroyed()) return;
        PersonaTheme th = PersonaTheme.byId(ini != null ? ini.getStr("theme", "midnight") : "midnight");
        boolean es = ini == null || ini.isSpanish();
        int dp8 = PersonaTheme.dp(this, 8);
        int dp12 = PersonaTheme.dp(this, 12);
        if (trophyToastView == null) {
            trophyToastView = new LinearLayout(this);
            trophyToastView.setOrientation(LinearLayout.HORIZONTAL);
            trophyToastView.setGravity(Gravity.CENTER_VERTICAL);
            trophyToastView.setPadding(dp12, dp8, PersonaTheme.dp(this, 14), dp8);
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
            lp.topMargin = Math.max(PersonaTheme.dp(this, 22), insetT + dp8);
            lp.rightMargin = Math.max(PersonaTheme.dp(this, 14), insetR + dp8);
            mLayout.addView(trophyToastView, lp);
        }
        trophyToastView.removeAllViews();

        int col = Color.parseColor("#D98A4E");
        String gradeLbl = es ? "BRONCE" : "BRONZE";
        if ("P".equalsIgnoreCase(grade)) {
            col = Color.parseColor("#80E8FF");
            gradeLbl = es ? "PLATINO" : "PLATINUM";
        } else if ("G".equalsIgnoreCase(grade)) {
            col = Color.parseColor("#FFE01B");
            gradeLbl = es ? "ORO" : "GOLD";
        } else if ("S".equalsIgnoreCase(grade)) {
            col = Color.parseColor("#D8DEE9");
            gradeLbl = es ? "PLATA" : "SILVER";
        }
        trophyToastView.setBackground(th.topAccentBorderBox(this, Color.parseColor("#EE100E1B"), col, col, 3f));
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TROPHY);

        byte[] png = (id >= 0 && trophyTrpFile != null) ? TrophyPackReader.readIconPng(trophyTrpFile, id) : null;
        if (png != null && png.length > 0) {
            Bitmap bmp = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (bmp != null) {
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(bmp);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    PersonaTheme.dp(this, 44), PersonaTheme.dp(this, 44));
                ilp.rightMargin = PersonaTheme.dp(this, 10);
                trophyToastView.addView(iv, ilp);
            }
        }
        LinearLayout colTxt = new LinearLayout(this);
        colTxt.setOrientation(LinearLayout.VERTICAL);
        TextView hdr = new TextView(this);
        hdr.setText((es ? "\u00A1TROFEO DESBLOQUEADO! \u00B7 " : "TROPHY UNLOCKED! \u00B7 ") + gradeLbl);
        hdr.setTextColor(col);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        hdr.setTypeface(PersonaTheme.fontExtraBold(this));
        hdr.setLetterSpacing(0.06f);
        colTxt.addView(hdr);

        TextView tName = new TextView(this);
        tName.setText(name);
        tName.setTextColor(th.ivory);
        tName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tName.setTypeface(PersonaTheme.fontBold(this));
        tName.setMaxWidth(PersonaTheme.dp(this, 240));
        colTxt.addView(tName);

        if (detail != null && !detail.isEmpty()) {
            TextView tDet = new TextView(this);
            tDet.setText(detail);
            tDet.setTextColor(th.textMuted);
            tDet.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            tDet.setTypeface(PersonaTheme.fontRegular(this));
            tDet.setMaxWidth(PersonaTheme.dp(this, 240));
            tDet.setMaxLines(2);
            colTxt.addView(tDet);
        }
        trophyToastView.addView(colTxt);
        trophyToastView.setAlpha(0f);
        trophyToastView.setTranslationX(PersonaTheme.dp(this, 42));
        trophyToastView.setVisibility(View.VISIBLE);
        trophyToastView.bringToFront();
        trophyToastView.animate().alpha(1f).translationX(0f).setDuration(260L).start();
        pollHandler.removeCallbacks(hideTrophyToast);
        pollHandler.postDelayed(hideTrophyToast, 4200L);
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyCutoutMode();
        UiSfxPlayer.setEnabled(this, ini != null && ini.getInt("ui_sfx", 1) != 0);
        gpRemap = GamepadRemapper.loadRuntimeTable(this);
        if (touchOverlay != null && ini != null) {
            touchOverlay.setHapticEnabled(ini.getInt("pad_haptic", 0) != 0);
            touchOverlay.setRingSlop(ini.getFloat("pad_ring_slop", 1.22f));
            touchOverlay.setPillHidden(ini.getInt("pad_hide_pill", 0) != 0);
            touchOverlay.setUserHiddenHud(ini.getInt("user_hide_hud", 0) != 0);
        }
        if (menuOverlay != null) menuOverlay.syncHudToggleLabel();
        syncGamepadAutoHide(false);
        applyPerfHudConfig();
        pushCheatConfigToNative();
        if (ini != null && ini.getInt("root_kernel_boost", 0) != 0) {
            RootKernelBoost.applyAsync(r -> safeAppendLog("ROOT_BOOST", "apply ok=" + r.applied + " " + r.summary));
        }
        pollHandler.removeCallbacks(pollTask);
        pollHandler.postDelayed(pollTask, 500);
    }

    @Override
    protected void onPause() {
        pollHandler.removeCallbacks(pollTask);
        if (perfMonitor != null) perfMonitor.stop();
        if (RootKernelBoost.isApplied()) {
            RootKernelBoost.restoreAsync();
            safeAppendLog("ROOT_BOOST", "restoreAsync onPause");
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (perfMonitor != null) perfMonitor.shutdown();
        if (RootKernelBoost.isApplied()) {
            RootKernelBoost.restore();
            safeAppendLog("ROOT_BOOST", "restored onDestroy");
        }
        if (inputManager != null) {
            try { inputManager.unregisterInputDeviceListener(inputListener); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }
}
