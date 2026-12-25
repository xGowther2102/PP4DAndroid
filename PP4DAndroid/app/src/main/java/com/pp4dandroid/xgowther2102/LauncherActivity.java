package com.pp4dandroid.xgowther2102;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.input.InputManager;
import android.util.SparseArray;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LauncherActivity extends Activity {
    private static final int TAB_PLAY = 0;
    private static final int TAB_SETTINGS = 1;
    private static final int TAB_PAD = 2;
    private static final int TAB_TROPHIES = 3;
    private static final int TAB_FILES = 4;
    private static final int TAB_INFO = 5;
    private static final int REQ_IMPORT_MOD_ZIP = 4110;

    private IniStore ini;
    private PersonaTheme theme;
    private int currentTab = TAB_PLAY;
    private int settingsCat = 0;
    private int filesCat = 0;
    private int infoCat = 0;
    private int insetL, insetT, insetR, insetB;
    private String lastPerfLog = "";

    private FrameLayout outerRoot;
    private LinearLayout rootLayout;
    private LinearLayout topBar;
    private FrameLayout contentFrame;
    private FrameLayout modalOverlay;
    private SetupWizardOverlay wizardOverlay;
    private VerifyAssistantOverlay verifyOverlay;
    private TextView[] tabViews = new TextView[6];
    private TrophyPackReader.PackSummary trophyPack;
    private final SparseArray<Bitmap> trophyIconCache = new SparseArray<>();
    private Bitmap trophyGameIcon;
    private int trophyFilter = 0; // 0=ALL, 1=UNLOCKED, 2=LOCKED, 3=RARE(P/G)
    private boolean trophyShowHidden = false;
    private LinearLayout trophyListCol;
    private TextView[] trophyFilterChips = new TextView[4];
    private int trophyScrollY = 0;
    private ScrollView trophyScrollView;
    private LinearLayout modsListCol;
    private TextView modsCountTv;
    private LinearLayout toastPreviewView;
    private TextView statusPill;
    private TextView quickPlayBtn;
    private TextView topL1Btn;
    private TextView topR1Btn;
    private TextView heroPlayBtn;
    private boolean heroAllReady = false;
    private PadPreviewView padPreview;
    private LinearLayout padListCol;
    private LinearLayout padRemapCol;
    private TextView padNinBtn;
    private TextView padPreviewInfoTv;
    private TextView[] settingsRailViews = new TextView[6];
    private LinearLayout settingsDetailCol;
    private TextView[] filesRailViews = new TextView[3];
    private LinearLayout filesDetailCol;
    private TextView[] infoRailViews = new TextView[8];
    private LinearLayout infoDetailCol;
    private LinearLayout glossaryListCol;
    private TextView[] glossaryChips = new TextView[5];
    private int glossaryCat = 0;
    private int remapCaptureGameKey = 0;
    private int stickLastDir = 0;
    private long stickNextRepeatMs = 0L;
    private boolean importInProgress = false;
    private int padScrollY = 0, settingsScrollY = 0, filesScrollY = 0, infoScrollY = 0;
    private ScrollView padScrollView, settingsScrollView, filesScrollView, infoScrollView;
    private UpdateChecker.Result lastUpdateResult = null;
    private boolean updateChecking = false;
    private boolean updateCheckedOnBoot = false;
    private boolean updateDownloadCancelled = false;
    private boolean updateModalShown = false;
    private int quickOnboardScrollY = 0;
    private ScrollView quickOnboardSv;
    private TextView bgmPlayBtn;
    private RhythmEqualizerView eqView;
    private InputManager inputManager;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final InputManager.InputDeviceListener inputListener = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int deviceId) { onControllersChanged(); }
        @Override public void onInputDeviceRemoved(int deviceId) { onControllersChanged(); }
        @Override public void onInputDeviceChanged(int deviceId) { onControllersChanged(); }
    };

    private void onControllersChanged() {
        updatePromptBadgesInPlace();
        if (currentTab == TAB_PAD) {
            refreshPadListInPlace();
        } else if (currentTab == TAB_INFO && infoCat == 4 && infoDetailCol != null) {
            populateInfoDetail();
        }
        if (verifyOverlay != null && verifyOverlay.isOpen()) {
            verifyOverlay.refresh();
        }
        if (wizardOverlay != null && wizardOverlay.isOpen()) {
            wizardOverlay.refresh();
        }
    }

    private void updatePromptBadgesInPlace() {
        String pref = ini != null ? ini.getStr("pad_prompts", "auto") : "auto";
        if (topL1Btn != null) topL1Btn.setText(GamepadUtils.l1Glyph(pref));
        if (topR1Btn != null) topR1Btn.setText(GamepadUtils.r1Glyph(pref));
        if (heroPlayBtn != null) {
            String acc = GamepadUtils.acceptGlyph(pref);
            heroPlayBtn.setText(heroAllReady
                ? t("\u25B6  JUGAR AHORA  [" + acc + "]", "\u25B6  PLAY NOW  [" + acc + "]")
                : t("ASISTENTE SETUP", "SETUP WIZARD"));
        }
        if (currentTab == TAB_PAD) {
            refreshPadBindingsInPlace();
        }
    }

    private boolean es() {
        return ini == null || ini.isSpanish();
    }

    private String t(String esText, String enText) {
        return es() ? esText : enText;
    }

    private int dp(float v) {
        return PersonaTheme.dp(this, v);
    }

    private int selectedTile = 0;
    private boolean backCallbackRegistered = false;
    private static final int REQ_NOTIF_PERM = 5001;

    private String getAppVersion() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return (v != null && !v.isEmpty()) ? v : "0.2.0-alpha";
        } catch (Exception e) {
            return "0.2.0-alpha";
        }
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir: " + url, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ini = IniStore.loadDefault();
        DumpChecker.installJavaCrashHandler(this, "launcher");
        theme = PersonaTheme.byId(ini.getStr("theme", "midnight"));
        UpdateNotifier.ensureChannel(this, es());
        UiSfxPlayer.init(this);
        UiSfxPlayer.setEnabled(this, ini.getInt("ui_sfx", 1) != 0);
        MenuBgmPlayer.syncFromIni(this, ini);
        MenuBgmPlayer.setListener(playing -> {
            if (bgmPlayBtn != null) bgmPlayBtn.setText(playing ? "\u23F8" : "\u25B6");
            if (eqView != null) eqView.setPlaying(playing);
        });
        if (getIntent() != null && getIntent().getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATES, false)) {
            currentTab = TAB_INFO;
            infoCat = 2;
        }
        applyFullscreenAndCutout();
        if (Build.VERSION.SDK_INT >= 33 && !backCallbackRegistered) {
            backCallbackRegistered = true;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                new OnBackInvokedCallback() {
                    @Override
                    public void onBackInvoked() {
                        handleLauncherBack();
                    }
                });
        }
        inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        if (inputManager != null) {
            inputManager.registerInputDeviceListener(inputListener, uiHandler);
        }
        buildUi();
        if (ini.getInt("quick_onboard_ver", 0) < 1) {
            uiHandler.post(() -> showQuickOnboardModal(false));
        } else if (ini.getInt("quick_welcome_ver", 0) < 1) {
            uiHandler.post(() -> showWelcomeIntroModal(false));
        } else {
            uiHandler.post(this::maybeShowNotificationOptInModal);
        }
        if (!updateCheckedOnBoot && ini.getInt("upd_autocheck", 1) != 0) {
            updateCheckedOnBoot = true;
            runUpdateCheck(false);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF_PERM) {
            boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                UpdateNotifier.ensureChannel(this, es());
                Toast.makeText(this,
                    t("Avisos de actualizaci\u00F3n activados", "Update notifications enabled"),
                    Toast.LENGTH_SHORT).show();
                if (lastUpdateResult != null && lastUpdateResult.ok && lastUpdateResult.updateAvailable
                    && ini.getInt("upd_notify", 1) != 0) {
                    UpdateNotifier.postUpdateNotification(this, lastUpdateResult, es());
                }
            } else {
                Toast.makeText(this,
                    t("Notificaciones denegadas (puedes activarlas luego en INFO)", "Notifications denied (enable later in INFO)"),
                    Toast.LENGTH_SHORT).show();
            }
            if (currentTab == TAB_INFO && infoCat == 2 && infoDetailCol != null) {
                populateInfoDetail();
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATES, false)) {
            infoCat = 2;
            infoScrollY = 0;
            selectTab(TAB_INFO);
        }
    }

    private void handleLauncherBack() {
        if (modalOverlay != null && modalOverlay.getVisibility() == View.VISIBLE) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
            return;
        }
        if (verifyOverlay != null && verifyOverlay.isOpen()) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            verifyOverlay.close();
            return;
        }
        if (wizardOverlay != null && wizardOverlay.isOpen()) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            wizardOverlay.close();
            return;
        }
        if (currentTab != TAB_PLAY) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            selectTab(TAB_PLAY);
        } else {
            finish();
        }
    }

    @Override
    protected void onPause() {
        saveActiveScroll();
        MenuBgmPlayer.pause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        MenuBgmPlayer.setListener(null);
        if (inputManager != null) {
            try { inputManager.unregisterInputDeviceListener(inputListener); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleLauncherBack();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyFullscreenAndCutout();
        ini = IniStore.loadDefault();
        theme = PersonaTheme.byId(ini.getStr("theme", "midnight"));
        UiSfxPlayer.setEnabled(this, ini.getInt("ui_sfx", 1) != 0);
        MenuBgmPlayer.syncFromIni(this, ini);
        MenuBgmPlayer.startOrResume(this);
        buildUi();
        String lastErr = DumpChecker.consumeLastLaunchError();
        if (lastErr != null && !lastErr.isEmpty()) {
            showLaunchErrorModal(lastErr);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyFullscreenAndCutout();
    }

    @SuppressWarnings("deprecation")
    private void applyFullscreenAndCutout() {
        Window w = getWindow();
        if (w == null) return;
        w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        WindowManager.LayoutParams lp = w.getAttributes();
        int desired = (Build.VERSION.SDK_INT >= 30)
            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (lp.layoutInDisplayCutoutMode != desired) {
            lp.layoutInDisplayCutoutMode = desired;
            w.setAttributes(lp);
        }
        w.getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (remapCaptureGameKey != 0 && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            int kc = event.getKeyCode();
            if (kc == KeyEvent.KEYCODE_BACK && !GamepadUtils.isRealGamepadEvent(event)) {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
                closeModal();
                return true;
            }
            if (kc == KeyEvent.KEYCODE_BACK && GamepadUtils.isRealGamepadEvent(event)) {
                kc = KeyEvent.KEYCODE_BUTTON_SELECT;
            }
            if (GamepadRemapper.isSupportedButtonKey(kc)) {
                GamepadRemapper.assignPhysicalToAction(this, remapCaptureGameKey, kc);
                String style = GamepadUtils.resolvePromptStyle(ini.getStr("pad_prompts", "auto"));
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TROPHY);
                Toast.makeText(this,
                    t("Asignado: ", "Bound: ") + GamepadRemapper.keyLabel(kc, style),
                    Toast.LENGTH_SHORT).show();
                closeModal();
                if (currentTab == TAB_PAD) refreshPadBindingsInPlace();
                return true;
            }
        }
        if (remapCaptureGameKey == 0 && event.getAction() == KeyEvent.ACTION_DOWN) {
            int kc = event.getKeyCode();
            View overlay = (modalOverlay != null && modalOverlay.getVisibility() == View.VISIBLE)
                ? modalOverlay
                : ((verifyOverlay != null && verifyOverlay.isOpen())
                    ? verifyOverlay
                    : ((wizardOverlay != null && wizardOverlay.isOpen()) ? wizardOverlay : null));
            if (overlay != null) {
                if (kc == KeyEvent.KEYCODE_BUTTON_B) {
                    handleLauncherBack();
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_A || kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) {
                    View f = getCurrentFocus();
                    if (f != null && isDescendantOf(f, overlay)) {
                        f.performClick();
                    } else {
                        focusFirstIn(overlay);
                    }
                    return true;
                }
                if (kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_DPAD_DOWN
                    || kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    View f = getCurrentFocus();
                    if (f == null || !isDescendantOf(f, overlay)) {
                        focusFirstIn(overlay);
                        return true;
                    }
                    boolean handled = super.dispatchKeyEvent(event);
                    View nf = getCurrentFocus();
                    if (nf == null || !isDescendantOf(nf, overlay)) {
                        f.requestFocus();
                    }
                    return handled || true;
                }
                if (kc == KeyEvent.KEYCODE_BUTTON_L1 || kc == KeyEvent.KEYCODE_BUTTON_R1
                    || kc == KeyEvent.KEYCODE_BUTTON_L2 || kc == KeyEvent.KEYCODE_BUTTON_R2
                    || kc == KeyEvent.KEYCODE_BUTTON_START) {
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }

            if (kc == KeyEvent.KEYCODE_BUTTON_L1) {
                selectTab((currentTab + 5) % 6);
                return true;
            }
            if (kc == KeyEvent.KEYCODE_BUTTON_R1) {
                selectTab((currentTab + 1) % 6);
                return true;
            }
            if (kc == KeyEvent.KEYCODE_BUTTON_L2 || kc == KeyEvent.KEYCODE_BUTTON_R2) {
                int step = (kc == KeyEvent.KEYCODE_BUTTON_R2) ? 1 : -1;
                if (currentTab == TAB_SETTINGS) {
                    settingsCat = (settingsCat + step + 6) % 6;
                    settingsScrollY = 0;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    updateSettingsRailStyles();
                    populateSettingsDetail();
                    animateSubPaneEnter(settingsDetailCol);
                    if (settingsScrollView != null) settingsScrollView.scrollTo(0, 0);
                    return true;
                } else if (currentTab == TAB_FILES) {
                    filesCat = (filesCat + step + 3) % 3;
                    filesScrollY = 0;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    updateFilesRailStyles();
                    populateFilesDetail();
                    animateSubPaneEnter(filesDetailCol);
                    if (filesScrollView != null) filesScrollView.scrollTo(0, 0);
                    return true;
                } else if (currentTab == TAB_INFO) {
                    infoCat = (infoCat + step + 8) % 8;
                    infoScrollY = 0;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    updateInfoRailStyles();
                    populateInfoDetail();
                    animateSubPaneEnter(infoDetailCol);
                    if (infoScrollView != null) infoScrollView.scrollTo(0, 0);
                    return true;
                } else if (currentTab == TAB_TROPHIES) {
                    trophyFilter = (trophyFilter + step + 4) % 4;
                    trophyScrollY = 0;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    refreshTrophyListInPlace();
                    animateSubPaneEnter(trophyListCol);
                    if (trophyScrollView != null) trophyScrollView.scrollTo(0, 0);
                    return true;
                }
            }
            if (kc == KeyEvent.KEYCODE_BUTTON_B && currentTab != TAB_PLAY) {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
                selectTab(TAB_PLAY);
                return true;
            }
            if (kc == KeyEvent.KEYCODE_BUTTON_START) {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                launchGame();
                return true;
            }
            if (contentFrame != null) {
                View f = getCurrentFocus();
                if (kc == KeyEvent.KEYCODE_BUTTON_A || kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER) {
                    if (f != null && isDescendantOf(f, contentFrame)) {
                        if (!(f instanceof SeekBar)) {
                            f.performClick();
                            return true;
                        }
                    } else if (currentTab == TAB_PLAY && heroPlayBtn != null) {
                        heroPlayBtn.requestFocus();
                        return true;
                    } else {
                        focusFirstIn(contentFrame);
                        return true;
                    }
                }
                if ((kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT)
                    && f instanceof SeekBar) {
                    SeekBar sb = (SeekBar) f;
                    int nextP = sb.getProgress() + (kc == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                    sb.setProgress(Math.max(0, Math.min(sb.getMax(), nextP)));
                    return true;
                }
                if ((kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_DPAD_DOWN
                    || kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT)
                    && (f == null || !isDescendantOf(f, contentFrame))) {
                    if (currentTab == TAB_PLAY && heroPlayBtn != null) heroPlayBtn.requestFocus();
                    else focusFirstIn(contentFrame);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (remapCaptureGameKey == 0 && event != null
            && (event.getSource() & (InputDevice.SOURCE_JOYSTICK | InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_DPAD)) != 0
            && event.getAction() == MotionEvent.ACTION_MOVE) {
            float lx = event.getAxisValue(MotionEvent.AXIS_X);
            float ly = event.getAxisValue(MotionEvent.AXIS_Y);
            float hx = event.getAxisValue(MotionEvent.AXIS_HAT_X);
            float hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
            float ax = Math.abs(hx) > Math.abs(lx) ? hx : lx;
            float ay = Math.abs(hy) > Math.abs(ly) ? hy : ly;
            boolean consumed = false;
            float mag = Math.max(Math.abs(ax), Math.abs(ay));
            if (mag >= 0.55f) {
                int dir = (Math.abs(ax) >= Math.abs(ay))
                    ? (ax < 0f ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT)
                    : (ay < 0f ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_DOWN);
                long now = SystemClock.uptimeMillis();
                if (dir != stickLastDir) {
                    stickLastDir = dir;
                    stickNextRepeatMs = now + 280L;
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, dir, 0));
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, dir, 0));
                } else if (now >= stickNextRepeatMs) {
                    stickNextRepeatMs = now + 120L;
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, dir, 0));
                    dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, dir, 0));
                }
                consumed = true;
            } else if (mag < 0.35f) {
                stickLastDir = 0;
            }
            float ry = event.getAxisValue(MotionEvent.AXIS_RZ);
            if (Math.abs(ry) < 0.2f) ry = event.getAxisValue(MotionEvent.AXIS_RY);
            if (Math.abs(ry) >= 0.35f) {
                scrollActivePaneBy((int) (ry * dp(24)));
                consumed = true;
            }
            if (consumed) return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }

    private boolean isDescendantOf(View child, View ancestor) {
        if (child == null || ancestor == null) return false;
        android.view.ViewParent p = child.getParent();
        while (p != null) {
            if (p == ancestor) return true;
            p = p.getParent();
        }
        return child == ancestor;
    }

    private boolean focusFirstIn(View root) {
        if (root == null || root.getVisibility() != View.VISIBLE) return false;
        if (root.isFocusable() && root.isClickable()) return root.requestFocus();
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (focusFirstIn(vg.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private void scrollActivePaneBy(int dy) {
        ScrollView sv = null;
        if (currentTab == TAB_SETTINGS) sv = settingsScrollView;
        else if (currentTab == TAB_PAD) sv = padScrollView;
        else if (currentTab == TAB_TROPHIES) sv = trophyScrollView;
        else if (currentTab == TAB_FILES) sv = filesScrollView;
        else if (currentTab == TAB_INFO) sv = infoScrollView;
        if (sv != null) sv.smoothScrollBy(0, dy);
    }

    private void buildUi() {
        saveActiveScroll();
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(theme.bg);
        rootLayout.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (insets != null) {
                    DisplayCutout dc = insets.getDisplayCutout();
                    if (dc != null) {
                        insetL = dc.getSafeInsetLeft();
                        insetT = dc.getSafeInsetTop();
                        insetR = dc.getSafeInsetRight();
                        insetB = dc.getSafeInsetBottom();
                    } else {
                        insetL = insetT = insetR = insetB = 0;
                    }
                    if (topBar != null) {
                        topBar.setPadding(Math.max(dp(10), insetL), Math.max(0, insetT / 2),
                            Math.max(dp(10), insetR), 0);
                    }
                    if (contentFrame != null) {
                        applyContentPadding();
                    }
                    if (wizardOverlay != null) {
                        wizardOverlay.setSafeInsets(insetL, insetT, insetR, insetB);
                    }
                    if (verifyOverlay != null) {
                        verifyOverlay.setSafeInsets(insetL, insetT, insetR, insetB);
                    }
                }
                return insets;
            }
        });

        /* Top Bar (46dp, PDG3/PREO style) */
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(theme.panel);
        topBar.setPadding(Math.max(dp(10), insetL), 0, Math.max(dp(10), insetR), 0);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        rootLayout.addView(topBar, tbLp);

        TextView brand = new TextView(this);
        brand.setText("P4D");
        brand.setTextColor(theme.accent);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        brand.setTypeface(PersonaTheme.fontExtraBold(this));
        brand.setLetterSpacing(0.10f);
        brand.setPadding(dp(2), 0, dp(10), 0);
        topBar.addView(brand);

        String promptPref = ini.getStr("pad_prompts", "auto");
        topL1Btn = theme.badge(this, GamepadUtils.l1Glyph(promptPref), theme.panelAlt, theme.textMuted, theme.border);
        topL1Btn.setOnClickListener(v -> selectTab((currentTab + 5) % 6));
        topBar.addView(topL1Btn);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabRow.setPadding(dp(6), 0, dp(6), 0);

        String[] names = {
            t("JUGAR", "PLAY"),
            t("AJUSTES", "SETTINGS"),
            t("MANDO", "PAD"),
            t("LOGROS", "TROPHIES"),
            t("ARCHIVOS", "FILES"),
            "INFO"
        };
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(names[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f);
            tv.setTypeface(PersonaTheme.fontBold(this));
            tv.setLetterSpacing(0.06f);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(10), dp(8), dp(10), dp(8));
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> selectTab(idx));
            tabViews[i] = tv;
            tabRow.addView(tv);
        }
        hsv.addView(tabRow);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(hsv, hsvLp);

        topR1Btn = theme.badge(this, GamepadUtils.r1Glyph(promptPref), theme.panelAlt, theme.textMuted, theme.border);
        topR1Btn.setOnClickListener(v -> selectTab((currentTab + 1) % 6));
        topBar.addView(topR1Btn);

        DumpChecker dc = DumpChecker.inspect();
        statusPill = theme.badge(this,
            dc.allReady ? t("\u25CF LISTO", "\u25CF READY") : (dc.hasAnyWarn ? "\u25CF WARN" : t("\u25CF SETUP", "\u25CF SETUP")),
            dc.allReady ? Color.parseColor("#112D20") : Color.parseColor("#3B2B0C"),
            dc.allReady ? theme.ok : theme.warn,
            dc.allReady ? Color.parseColor("#235D41") : Color.parseColor("#735318"));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.leftMargin = dp(8);
        topBar.addView(statusPill, spLp);

        quickPlayBtn = theme.actionButton(this, t("JUGAR", "PLAY"), true);
        LinearLayout.LayoutParams qpLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qpLp.leftMargin = dp(8);
        quickPlayBtn.setPadding(dp(14), dp(6), dp(14), dp(6));
        quickPlayBtn.setOnClickListener(v -> launchGame());
        topBar.addView(quickPlayBtn, qpLp);

        rootLayout.addView(theme.dividerH(this));

        contentFrame = new FrameLayout(this);
        rootLayout.addView(contentFrame, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        outerRoot = new FrameLayout(this);
        outerRoot.setBackgroundColor(theme.bg);
        outerRoot.addView(rootLayout, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        wizardOverlay = new SetupWizardOverlay(this, new SetupWizardOverlay.Callbacks() {
            @Override public void onRequestStoragePerm() { requestStoragePermission(); }
            @Override public void onCreateFolders() {
                boolean ok = DumpChecker.ensureFolderTree();
                Toast.makeText(LauncherActivity.this,
                    ok ? t("Carpetas creadas en /sdcard/PP4DAndroid/", "Folders created under /sdcard/PP4DAndroid/")
                       : t("Error creando carpetas (verifica permiso)", "Failed creating folders (check permission)"),
                    Toast.LENGTH_SHORT).show();
            }
            @Override public void onImportFile(int reqCode) { startImportPicker(reqCode); }
            @Override public void onImportFolder() { startFolderPicker(); }
            @Override public void onImportPup() { startImportPicker(SetupWizardOverlay.REQ_IMPORT_PUP); }
            @Override public void onRunDeepVerify() { showDeepVerifyModal(); }
            @Override public void onLaunchGame() { launchGame(); }
            @Override public boolean isSpanish() { return es(); }
            @Override public PersonaTheme getTheme() { return theme; }
            @Override public String getPromptPref() { return ini != null ? ini.getStr("pad_prompts", "auto") : "auto"; }
        });
        wizardOverlay.setSafeInsets(insetL, insetT, insetR, insetB);
        outerRoot.addView(wizardOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        verifyOverlay = new VerifyAssistantOverlay(this, new VerifyAssistantOverlay.Callbacks() {
            @Override public void onRequestStoragePerm() { requestStoragePermission(); }
            @Override public void onAutoFixMisplaced() {
                new Thread(() -> {
                    final int moved = DumpChecker.autoFixMisplacedFiles();
                    runOnUiThread(() -> {
                        UiSfxPlayer.play(LauncherActivity.this, moved > 0 ? UiSfxPlayer.Sfx.CONFIRM : UiSfxPlayer.Sfx.ALERT);
                        Toast.makeText(LauncherActivity.this,
                            moved > 0
                                ? t("Se movieron " + moved + " archivo(s) a su ruta correcta.",
                                    "Moved " + moved + " file(s) to their proper path.")
                                : t("No se pudieron mover archivos (verifica que est\u00E9n descifrados).",
                                    "No files could be moved (ensure they are decrypted)."),
                            Toast.LENGTH_LONG).show();
                        rebuildUiPreservingOverlays(true, false, 0);
                    });
                }).start();
            }
            @Override public void onImportFolder() { startFolderPicker(); }
            @Override public void onImportFile(int reqCode) { startImportPicker(reqCode); }
            @Override public void onImportPup() { startImportPicker(SetupWizardOverlay.REQ_IMPORT_PUP); }
            @Override public void onExportDiagnostics() {
                String out = DumpChecker.exportLogBundleZip(LauncherActivity.this);
                UiSfxPlayer.play(LauncherActivity.this, out != null ? UiSfxPlayer.Sfx.CONFIRM : UiSfxPlayer.Sfx.ALERT);
                Toast.makeText(LauncherActivity.this,
                    out != null ? ("OK: " + out) : t("Error exportando logs", "Failed exporting logs"),
                    Toast.LENGTH_LONG).show();
            }
            @Override public void onLaunchGame() { launchGame(); }
            @Override public boolean isSpanish() { return es(); }
            @Override public PersonaTheme getTheme() { return theme; }
            @Override public String getPromptPref() { return ini != null ? ini.getStr("pad_prompts", "auto") : "auto"; }
        });
        verifyOverlay.setSafeInsets(insetL, insetT, insetR, insetB);
        outerRoot.addView(verifyOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        modalOverlay = new FrameLayout(this);
        modalOverlay.setBackgroundColor(Color.parseColor("#CC07060C"));
        modalOverlay.setVisibility(View.GONE);
        modalOverlay.setClickable(true);
        modalOverlay.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        outerRoot.addView(modalOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(outerRoot);
        rootLayout.requestApplyInsets();
        selectTab(currentTab);
    }

    private int modalSeq = 0;
    private static final DecelerateInterpolator UI_DECEL = new DecelerateInterpolator(1.7f);

    private void animateTabEnter(View v, int dir) {
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationX(dir >= 0 ? dp(22) : -dp(22));
        v.animate().alpha(1f).translationX(0f).setDuration(200L).setInterpolator(UI_DECEL).start();
    }

    private void animateSubPaneEnter(View v) {
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(dp(12));
        v.animate().alpha(1f).translationY(0f).setDuration(170L).setInterpolator(UI_DECEL).start();
    }

    private void closeModal() {
        remapCaptureGameKey = 0;
        if (modalOverlay == null) return;
        final int seq = ++modalSeq;
        if (modalOverlay.getVisibility() != View.VISIBLE) {
            modalOverlay.removeAllViews();
            return;
        }
        modalOverlay.animate().cancel();
        if (modalOverlay.getChildCount() > 0) {
            View child = modalOverlay.getChildAt(0);
            child.animate().cancel();
            child.animate().scaleX(0.96f).scaleY(0.96f).translationY(dp(10))
                .setDuration(140L).setInterpolator(UI_DECEL).start();
        }
        modalOverlay.animate().alpha(0f).setDuration(140L).setInterpolator(UI_DECEL)
            .withEndAction(() -> {
                if (modalSeq != seq || modalOverlay == null) return;
                modalOverlay.removeAllViews();
                modalOverlay.setVisibility(View.GONE);
                modalOverlay.setAlpha(1f);
            }).start();
    }

    private void showModalCard(LinearLayout card, int maxWidthDp) {
        if (modalOverlay == null) return;
        modalSeq++;
        modalOverlay.animate().cancel();
        modalOverlay.removeAllViews();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int mw = Math.min(dp(maxWidthDp), Math.round(dm.widthPixels * 0.88f));
        int mh = ViewGroup.LayoutParams.WRAP_CONTENT;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(mw, mh, Gravity.CENTER);
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(12);
        card.setClickable(true);
        modalOverlay.addView(card, lp);
        modalOverlay.setAlpha(0f);
        modalOverlay.setVisibility(View.VISIBLE);
        modalOverlay.bringToFront();
        modalOverlay.animate().alpha(1f).setDuration(160L).setInterpolator(UI_DECEL).start();
        card.setAlpha(0f);
        card.setScaleX(0.94f);
        card.setScaleY(0.94f);
        card.setTranslationY(dp(14));
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setDuration(200L).setInterpolator(UI_DECEL).start();
        card.post(() -> focusFirstIn(card));
    }

    private void startImportPicker(int reqCode) {
        if (importInProgress) {
            Toast.makeText(this, t("Importaci\u00F3n en curso...", "Import already running..."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, reqCode);
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void startFolderPicker() {
        if (importInProgress) {
            Toast.makeText(this, t("Importaci\u00F3n en curso...", "Import already running..."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, SetupWizardOverlay.REQ_IMPORT_FOLDER);
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void rebuildUiPreservingOverlays(boolean wasVerify, boolean wasWiz, int wizStep) {
        buildUi();
        if (wasVerify && verifyOverlay != null) {
            verifyOverlay.open();
        } else if (wasWiz && wizardOverlay != null) {
            wizardOverlay.open(wizStep);
        }
    }

    private void showFolderImportSummaryModal(DumpChecker.FolderImportResult res) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int acc = res.skippedEncrypted > 0 ? theme.warn : (res.copiedFiles > 0 ? theme.ok : theme.accent);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, acc, 3f));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView title = new TextView(this);
        title.setText(t("RESUMEN DE IMPORTACI\u00D3N DE CARPETA", "FOLDER IMPORT SUMMARY"));
        title.setTextColor(acc);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        StringBuilder sb = new StringBuilder();
        sb.append(t("EN_CLARO copiados: ", "Plaintext (EN_CLARO) copied: ")).append(res.copiedFiles)
            .append(" (").append(t("total en claro: ", "total plaintext: ")).append(res.plaintextCount).append(")")
            .append("\n").append(t("DLCs copiados: ", "DLCs copied: ")).append(res.copiedDlcs)
            .append("\n").append(t("CIFRADO omitidos: ", "Encrypted (CIFRADO) skipped: ")).append(res.skippedEncrypted);
        if (res.routedToPatch) {
            sb.append("\n").append(t("Overlay v1.01 enrutado a patch/PCSE00764/", "v1.01 overlay routed to patch/PCSE00764/"));
        }
        if (!res.errorMsg.isEmpty()) {
            sb.append("\nError: ").append(res.errorMsg);
        }
        if (res.skippedEncrypted > 0 || res.hasPfsContainer) {
            sb.append("\n\n").append(DumpChecker.buildEncryptedGuideText(
                res.skippedNames, res.hasPfsContainer, es()));
        }
        card.addView(noteText(sb.toString()), topMarginLp(6));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);
        TextView verifyBtn = theme.actionButton(this, t("REVERIFICAR", "RE-VERIFY"), false);
        verifyBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            closeModal();
            if (verifyOverlay != null) verifyOverlay.open();
        });
        btnRow.addView(verifyBtn);
        TextView close = theme.actionButton(this, t("ACEPTAR", "OK"), true);
        close.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            closeModal();
        });
        addBtnWithMargin(btnRow, close, dp(8));
        card.addView(btnRow, topMarginLp(10));
        showModalCard(card, 520);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (requestCode == SetupWizardOverlay.REQ_IMPORT_FOLDER) {
            final boolean wasVerify = verifyOverlay != null && verifyOverlay.isOpen();
            final boolean wasWiz = wizardOverlay != null && wizardOverlay.isOpen();
            final int wizStep = wasWiz ? wizardOverlay.getStep() : 0;
            importInProgress = true;
            Toast.makeText(this, t("Escaneando e importando carpeta...", "Scanning & importing folder..."), Toast.LENGTH_LONG).show();
            new Thread(() -> {
                final DumpChecker.FolderImportResult res =
                    DumpChecker.importFolderFromTreeUri(LauncherActivity.this, uri, es());
                runOnUiThread(() -> {
                    importInProgress = false;
                    UiSfxPlayer.play(LauncherActivity.this,
                        res.skippedEncrypted > 0 ? UiSfxPlayer.Sfx.ALERT : UiSfxPlayer.Sfx.CONFIRM);
                    rebuildUiPreservingOverlays(wasVerify, wasWiz, wizStep);
                    showFolderImportSummaryModal(res);
                });
            }).start();
            return;
        }
        if (requestCode == SetupWizardOverlay.REQ_IMPORT_PUP) {
            startPupExtraction(uri);
            return;
        }
        if (requestCode == REQ_IMPORT_MOD_ZIP) {
            new Thread(() -> {
                final String imported = ModManager.importModZip(LauncherActivity.this, uri, ini);
                runOnUiThread(() -> {
                    UiSfxPlayer.play(LauncherActivity.this, imported != null ? UiSfxPlayer.Sfx.CONFIRM : UiSfxPlayer.Sfx.ALERT);
                    Toast.makeText(LauncherActivity.this,
                        imported != null
                            ? (t("Mod importado y activado: ", "Mod imported & enabled: ") + imported)
                            : t("Error: archivo .zip inv\u00E1lido o inseguro", "Error: invalid or unsafe .zip"),
                        Toast.LENGTH_LONG).show();
                    if (currentTab == TAB_FILES && filesCat == 1) refreshModsCardInPlace();
                });
            }).start();
            return;
        }
        String relTarget;
        switch (requestCode) {
            case SetupWizardOverlay.REQ_IMPORT_EBOOT:     relTarget = "PCSE00764/eboot.bin"; break;
            case SetupWizardOverlay.REQ_IMPORT_CPK:       relTarget = "PCSE00764/data/data.cpk"; break;
            case SetupWizardOverlay.REQ_IMPORT_PATCH_CPK: relTarget = "PCSE00764/data/patch.cpk"; break;
            case SetupWizardOverlay.REQ_IMPORT_VITA_CPK:  relTarget = "PCSE00764/data/vita.cpk"; break;
            case SetupWizardOverlay.REQ_IMPORT_PARAM_SFO: relTarget = "PCSE00764/sce_sys/param.sfo"; break;
            case SetupWizardOverlay.REQ_IMPORT_LIBC:      relTarget = "PCSE00764/sce_module/libc.suprx"; break;
            case SetupWizardOverlay.REQ_IMPORT_LIBFIOS2:  relTarget = "PCSE00764/sce_module/libfios2.suprx"; break;
            case SetupWizardOverlay.REQ_IMPORT_GXM:       relTarget = "fw374/libgxm_es4.suprx.elf"; break;
            case SetupWizardOverlay.REQ_IMPORT_GPU:       relTarget = "fw374/libgpu_es4.suprx.elf"; break;
            default: return;
        }
        final String target = relTarget;
        final boolean wasVerify = verifyOverlay != null && verifyOverlay.isOpen();
        final boolean wasWiz = wizardOverlay != null && wizardOverlay.isOpen();
        final int wizStep = wasWiz ? wizardOverlay.getStep() : 0;
        importInProgress = true;
        Toast.makeText(this, t("Copiando ", "Importing ") + target + "...", Toast.LENGTH_LONG).show();
        new Thread(() -> {
            final String res = DumpChecker.importUriToTarget(LauncherActivity.this, uri, target);
            runOnUiThread(() -> {
                importInProgress = false;
                Toast.makeText(LauncherActivity.this,
                    res != null ? (t("Importado: ", "Imported: ") + res)
                                : t("Error al importar archivo", "Failed to import file"),
                    Toast.LENGTH_LONG).show();
                rebuildUiPreservingOverlays(wasVerify, wasWiz, wizStep);
            });
        }).start();
    }

    private void applyContentPadding() {
        if (contentFrame == null) return;
        if (currentTab == TAB_PLAY) {
            contentFrame.setPadding(0, 0, 0, 0);
        } else {
            contentFrame.setPadding(Math.max(dp(12), insetL), dp(10),
                Math.max(dp(12), insetR), Math.max(dp(10), insetB / 2));
        }
    }

    private void saveActiveScroll() {
        if (currentTab == TAB_PAD && padScrollView != null) padScrollY = padScrollView.getScrollY();
        else if (currentTab == TAB_SETTINGS && settingsScrollView != null) settingsScrollY = settingsScrollView.getScrollY();
        else if (currentTab == TAB_TROPHIES && trophyScrollView != null) trophyScrollY = trophyScrollView.getScrollY();
        else if (currentTab == TAB_FILES && filesScrollView != null) filesScrollY = filesScrollView.getScrollY();
        else if (currentTab == TAB_INFO && infoScrollView != null) infoScrollY = infoScrollView.getScrollY();
    }

    private void selectTab(int tab) {
        saveActiveScroll();
        int prevTab = currentTab;
        boolean changedTab = (prevTab != tab);
        if (changedTab) UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TAB);
        currentTab = tab;
        applyContentPadding();
        for (int i = 0; i < 6; i++) {
            boolean act = (i == tab);
            tabViews[i].setTextColor(act ? theme.accent : theme.textMuted);
            tabViews[i].setBackground(act
                ? theme.topAccentBorderBox(this, theme.panelAlt, theme.accent, theme.accent, 2f)
                : null);
        }
        if (lastUpdateResult != null && lastUpdateResult.ok && lastUpdateResult.updateAvailable) {
            tabViews[TAB_INFO].setText("INFO \u25CF");
        } else {
            tabViews[TAB_INFO].setText("INFO");
        }
        contentFrame.removeAllViews();
        View tabView;
        switch (tab) {
            case TAB_PLAY:     tabView = buildPlayTab(); break;
            case TAB_SETTINGS: tabView = buildSettingsTab(); break;
            case TAB_PAD:      tabView = buildPadTab(); break;
            case TAB_TROPHIES: tabView = buildTrophiesTab(); break;
            case TAB_FILES:    tabView = buildFilesTab(); break;
            case TAB_INFO:     tabView = buildInfoTab(); break;
            default:           tabView = buildPlayTab(); break;
        }
        contentFrame.addView(tabView);
        if (changedTab) {
            animateTabEnter(tabView, tab >= prevTab ? 1 : -1);
        }
        contentFrame.post(() -> {
            if (modalOverlay != null && modalOverlay.getVisibility() == View.VISIBLE) return;
            if (verifyOverlay != null && verifyOverlay.isOpen()) return;
            if (wizardOverlay != null && wizardOverlay.isOpen()) return;
            if (currentTab == TAB_PLAY && heroPlayBtn != null) heroPlayBtn.requestFocus();
            else focusFirstIn(contentFrame);
        });
    }

    private void launchGame() {
        DumpChecker dc = DumpChecker.inspect();
        if (!dc.allReady) {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
            if (dc.hasAnyWarn) {
                showDeepVerifyModal();
            } else if (wizardOverlay != null) {
                wizardOverlay.openAtFirstMissing();
            } else {
                selectTab(TAB_FILES);
            }
            return;
        }
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.LAUNCH);
        MenuBgmPlayer.pause();
        ini.save();
        SharedPreferences prefs = getSharedPreferences("pp4d_touch", MODE_PRIVATE);
        prefs.edit().putInt("mode", ini.getInt("pad_mode", 1)).apply();
        Intent intent = new Intent(this, P4dActivity.class);
        intent.putExtra("pad_mode", ini.getInt("pad_mode", 1));
        intent.putExtra("touch_opacity", ini.getInt("touch_opacity", 75));
        intent.putExtra("debug_hud", ini.getInt("debug_hud", 1) != 0);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30) {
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
    }

    /* ---------------- TAB 0: JUGAR (Propuesta B "split" + Híbrido "hero") ---------------- */
    private View buildPlayTab() {
        final DumpChecker dc = DumpChecker.inspect();
        final boolean isHybrid = "hero".equals(ini.getStr("home_style", "split"));
        final int safeL = Math.max(dp(16), insetL);
        final int safeR = Math.max(dp(16), insetR);
        final int safeB = Math.max(dp(8), insetB / 2);

        FrameLayout stage = new FrameLayout(this);
        stage.setBackgroundColor(theme.bg);

        /* Layer 0: Key art backdrop + directional scrims */
        if (isHybrid) {
            ImageView bg = new ImageView(this);
            bg.setImageResource(R.drawable.p4d_hero);
            bg.setScaleType(ImageView.ScaleType.MATRIX);
            bg.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int vw = r - l, vh = b - t;
                if (vw <= 0 || vh <= 0 || bg.getDrawable() == null) return;
                int dw = bg.getDrawable().getIntrinsicWidth();
                int dh = bg.getDrawable().getIntrinsicHeight();
                if (dw <= 0 || dh <= 0) return;
                float scale = (float) vh / dh;
                float drawW = dw * scale;
                if (drawW < vw * 0.62f) {
                    scale = (vw * 0.62f) / dw;
                    drawW = dw * scale;
                }
                float dx = vw - drawW;
                float dy = (vh - dh * scale) * 0.5f;
                Matrix m = new Matrix();
                m.setScale(scale, scale);
                m.postTranslate(dx, dy);
                bg.setImageMatrix(m);
            });
            stage.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            int rgb = theme.bg & 0x00FFFFFF;
            View hScrim = new View(this);
            GradientDrawable hGrad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] { 0xFA000000 | rgb, 0xEC000000 | rgb, 0xCC000000 | rgb, 0x3A000000 | rgb, 0x08000000 | rgb });
            hScrim.setBackground(hGrad);
            stage.addView(hScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            View bScrim = new View(this);
            GradientDrawable bGrad = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] { 0xF5000000 | rgb, 0x60000000 | rgb, 0x00000000 | rgb });
            bScrim.setBackground(bGrad);
            stage.addView(bScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            ImageView bg = new ImageView(this);
            bg.setImageResource(R.drawable.p4d_hero);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            bg.setAlpha(0.20f);
            stage.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            int rgb = theme.bg & 0x00FFFFFF;
            View scrim = new View(this);
            GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { 0xD0000000 | rgb, 0xAA000000 | rgb, 0xF2000000 | rgb });
            scrim.setBackground(grad);
            stage.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        /* Layer 1: Foreground non-scrolling console layout */
        LinearLayout fg = new LinearLayout(this);
        fg.setOrientation(LinearLayout.VERTICAL);

        LinearLayout heroRow = new LinearLayout(this);
        heroRow.setOrientation(LinearLayout.HORIZONTAL);
        heroRow.setGravity(Gravity.CENTER_VERTICAL);
        heroRow.setPadding(safeL, dp(8), safeR, dp(8));

        /* Left Editorial Column */
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView readyBadge = theme.badge(this,
            dc.allReady ? t("LISTO", "READY") : (dc.hasAnyWarn ? "WARN" : t("SETUP", "SETUP")),
            dc.allReady ? Color.parseColor("#112D20") : Color.parseColor("#3B2B0C"),
            dc.allReady ? theme.ok : theme.warn,
            dc.allReady ? Color.parseColor("#235D41") : Color.parseColor("#735318"));
        badgeRow.addView(readyBadge);

        TextView idBadge = theme.badge(this, dc.isV101 ? "PCSE00764 v1.01" : "PCSE00764 v1.00", theme.panelAlt, theme.text, theme.border);
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ibLp.leftMargin = dp(6);
        badgeRow.addView(idBadge, ibLp);

        boolean fwOk = dc.hasGxm && dc.hasGpu;
        TextView fwBadge = theme.badge(this,
            fwOk ? "FW 3.74 OK" : t("FW FALTA", "FW MISSING"),
            theme.panelAlt, fwOk ? theme.accent2 : theme.warn, theme.border);
        LinearLayout.LayoutParams fwLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fwLp.leftMargin = dp(6);
        badgeRow.addView(fwBadge, fwLp);
        left.addView(badgeRow);

        TextView title = new TextView(this);
        title.setText("Persona 4: Dancing All Night");
        title.setTextColor(theme.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, isHybrid ? 20f : 18.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(0f, 0.94f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(4);
        left.addView(title, titleLp);

        TextView sub = new TextView(this);
        sub.setText(t(
            "Port nativo ARM64 con Vulkan directo, shaders precompilados y control Dual Ring.",
            "Native ARM64 port with direct Vulkan, precompiled shaders and Dual Ring touch."));
        sub.setTextColor(theme.textMuted);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
        sub.setTypeface(PersonaTheme.fontRegular(this));
        sub.setMaxLines(1);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        left.addView(sub, subLp);

        /* Music Mini-Player ("SNOWFLAKES - Narasaki Remix") */
        LinearLayout player = new LinearLayout(this);
        player.setOrientation(LinearLayout.HORIZONTAL);
        player.setGravity(Gravity.CENTER_VERTICAL);
        player.setBackground(theme.boxRounded(Color.parseColor("#EE0E0D16"), theme.border, Math.max(1, dp(1)), dp(2)));
        player.setPadding(dp(6), dp(5), dp(6), dp(5));
        LinearLayout.LayoutParams plLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        plLp.topMargin = dp(7);

        ImageView cover = new ImageView(this);
        cover.setImageResource(R.drawable.bgm_snowflakes);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(theme.box(Color.BLACK, theme.border, Math.max(1, dp(1))));
        player.addView(cover, new LinearLayout.LayoutParams(dp(66), dp(40)));

        LinearLayout trackInfo = new LinearLayout(this);
        trackInfo.setOrientation(LinearLayout.VERTICAL);
        trackInfo.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tiLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tiLp.leftMargin = dp(8);
        tiLp.rightMargin = dp(6);

        TextView trackTitle = new TextView(this);
        trackTitle.setText("SNOWFLAKES - Narasaki Remix");
        trackTitle.setTextColor(theme.ivory);
        trackTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f);
        trackTitle.setTypeface(PersonaTheme.fontBold(this));
        trackTitle.setSingleLine(true);
        trackTitle.setEllipsize(TextUtils.TruncateAt.END);
        trackInfo.addView(trackTitle);

        TextView trackCredits = new TextView(this);
        trackCredits.setText("Vocals: Shihoko Hirata \u00B7 Lyrics: Benjamin Franklin\nMusic: NARASAKI");
        trackCredits.setTextColor(theme.textMuted);
        trackCredits.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.2f);
        trackCredits.setTypeface(PersonaTheme.fontRegular(this));
        trackCredits.setLineSpacing(0f, 1.0f);
        trackCredits.setMaxLines(2);
        trackCredits.setEllipsize(TextUtils.TruncateAt.END);
        trackInfo.addView(trackCredits);
        player.addView(trackInfo, tiLp);

        boolean bgmPlaying = MenuBgmPlayer.isPlaying();
        eqView = new RhythmEqualizerView(this, theme);
        eqView.setBarsOnly(true);
        eqView.setPlaying(bgmPlaying);
        LinearLayout.LayoutParams eqLp = new LinearLayout.LayoutParams(dp(36), dp(24));
        eqLp.rightMargin = dp(6);
        player.addView(eqView, eqLp);

        bgmPlayBtn = new TextView(this);
        bgmPlayBtn.setText(bgmPlaying ? "\u23F8" : "\u25B6");
        bgmPlayBtn.setGravity(Gravity.CENTER);
        bgmPlayBtn.setTextColor(theme.accentText);
        bgmPlayBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bgmPlayBtn.setTypeface(PersonaTheme.fontBold(this));
        bgmPlayBtn.setBackground(theme.focusableButtonBg(this, theme.accent, theme.accent, theme.ivory, 2f));
        bgmPlayBtn.setClickable(true);
        bgmPlayBtn.setFocusable(true);
        bgmPlayBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
            boolean wasEnabled = MenuBgmPlayer.isEnabled(this);
            MenuBgmPlayer.togglePlayPause(this);
            if (!wasEnabled) {
                ini.putInt("bgm_enabled", 1);
                ini.save();
            }
            boolean nowPlaying = MenuBgmPlayer.isPlaying();
            bgmPlayBtn.setText(nowPlaying ? "\u23F8" : "\u25B6");
            if (eqView != null) eqView.setPlaying(nowPlaying);
        });
        player.addView(bgmPlayBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));
        left.addView(player, plLp);

        LinearLayout ctaRow = new LinearLayout(this);
        ctaRow.setOrientation(LinearLayout.HORIZONTAL);
        ctaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ctaRowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctaRowLp.topMargin = dp(8);

        String acceptSym = GamepadUtils.acceptGlyph(ini.getStr("pad_prompts", "auto"));
        heroAllReady = dc.allReady;
        TextView playBtn = theme.actionButton(this,
            dc.allReady ? t("\u25B6  JUGAR AHORA  [" + acceptSym + "]", "\u25B6  PLAY NOW  [" + acceptSym + "]")
                        : t("ASISTENTE SETUP", "SETUP WIZARD"), true);
        heroPlayBtn = playBtn;
        playBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        playBtn.setMinHeight(dp(42));
        playBtn.setPadding(dp(18), dp(9), dp(18), dp(9));
        playBtn.setOnClickListener(v -> launchGame());
        ctaRow.addView(playBtn, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)));

        TextView padBtn = theme.actionButton(this,
            isHybrid ? t("AJUSTAR MANDO", "CONFIGURE PAD") : t("PERFIL MANDO", "PAD PROFILE"), false);
        padBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        padBtn.setBackground(theme.focusableButtonBg(this, Color.parseColor("#CC14121A"), theme.accent2, theme.ivory, 2f));
        padBtn.setPadding(dp(15), dp(9), dp(15), dp(9));
        padBtn.setOnClickListener(v -> selectTab(TAB_PAD));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        pbLp.leftMargin = dp(10);
        ctaRow.addView(padBtn, pbLp);
        left.addView(ctaRow, ctaRowLp);

        /* Plain borderless telemetry strip right below JUGAR AHORA (user-marked red zone) */
        int fps = ini.getInt("frame_rate", 60);
        int scale = ini.getInt("render_scale", 1);
        int padMode = ini.getInt("pad_mode", 1);
        String padShort = padMode == 1 ? "DUAL RING" : padModeName(padMode);
        TextView telemetryLine = new TextView(this);
        telemetryLine.setText("VULKAN  \u00B7  " + fps + " FPS  \u00B7  " + padShort + "  \u00B7  " + dc.recipeLines + " SHADERS");
        telemetryLine.setTextColor(Color.parseColor("#C2BED4"));
        telemetryLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        telemetryLine.setTypeface(Typeface.MONOSPACE);
        telemetryLine.setSingleLine(true);
        telemetryLine.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlLp.topMargin = dp(9);
        left.addView(telemetryLine, tlLp);

        if (isHybrid) {
            heroRow.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f));
            View spacer = new View(this);
            heroRow.addView(spacer, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.9f));
        } else {
            heroRow.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.12f));

            /* Right Framed Key Art Showcase (uncropped 16:9) */
            LinearLayout cardWrap = new LinearLayout(this);
            cardWrap.setOrientation(LinearLayout.VERTICAL);
            cardWrap.setGravity(Gravity.CENTER);

            DisplayMetrics dm = getResources().getDisplayMetrics();
            int estCardW = Math.min(dp(370), Math.round((dm.widthPixels - safeL - safeR - dp(18)) * 0.44f));
            int estHeroH = Math.max(dp(150), dm.heightPixels - dp(46 + 1 + 64 + 16));
            int maxImgH = Math.max(dp(110), estHeroH - dp(24));
            int imgW = estCardW - dp(4);
            int imgH = Math.round(imgW * 9f / 16f);
            if (imgH > maxImgH) {
                imgH = maxImgH;
                imgW = Math.round(imgH * 16f / 9f);
            }

            LinearLayout artFrame = new LinearLayout(this);
            artFrame.setOrientation(LinearLayout.VERTICAL);
            artFrame.setBackground(theme.topAccentBorderBox(this, Color.parseColor("#0A0910"), theme.accent2, theme.accent, 3f));
            artFrame.setPadding(dp(2), dp(3), dp(2), dp(2));

            ImageView poster = new ImageView(this);
            poster.setImageResource(R.drawable.p4d_hero);
            poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
            artFrame.addView(poster, new LinearLayout.LayoutParams(imgW, imgH));

            TextView caption = new TextView(this);
            caption.setText("MIDNIGHT STAGE \u00B7 " + IniStore.BASE_DIR);
            caption.setTextColor(theme.textMuted);
            caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
            caption.setTypeface(Typeface.MONOSPACE);
            caption.setSingleLine(true);
            caption.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            caption.setBackgroundColor(Color.parseColor("#E00B0A10"));
            caption.setPadding(dp(8), dp(4), dp(8), dp(4));
            artFrame.addView(caption, new LinearLayout.LayoutParams(imgW, ViewGroup.LayoutParams.WRAP_CONTENT));

            cardWrap.addView(artFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams cwLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.96f);
            cwLp.leftMargin = dp(16);
            heroRow.addView(cardWrap, cwLp);
        }

        fg.addView(heroRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        fg.addView(theme.dividerH(this));

        /* Lower 5-Tile Horizontal Console Strip */
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setBackgroundColor(Color.parseColor("#EE0D0C14"));
        strip.setPadding(safeL, dp(7), safeR, Math.max(dp(7), safeB));

        String padVal = padMode == 1 ? "DUAL (RING)" : padModeName(padMode);
        String vidVal = fps + " FPS \u00B7 " + scale + ".0x";
        String datVal = dc.allReady ? ("PCSE00764 " + (dc.isV101 ? "v1.01" : "v1.00") + " OK")
            : (dc.hasAnyWarn ? t("REVISAR DUMP", "CHECK DUMP") : t("FALTAN DATOS", "MISSING FILES"));

        strip.addView(homeTile(0, t("MANDO", "PAD"), padVal, theme.accent,
            () -> selectTab(TAB_PAD)), tileLp(0, dp(4)));
        strip.addView(homeTile(1, t("VIDEO", "VIDEO"), vidVal, theme.accent2,
            () -> { settingsCat = 0; selectTab(TAB_SETTINGS); }), tileLp(dp(4), dp(4)));
        strip.addView(homeTile(2, t("DATOS", "DATA"), datVal, dc.allReady ? theme.ok : theme.warn,
            () -> selectTab(TAB_FILES)), tileLp(dp(4), dp(4)));
        strip.addView(homeTile(3, "SAVES", "BACKUP ZIP", theme.accent2,
            () -> selectTab(TAB_FILES)), tileLp(dp(4), dp(4)));
        strip.addView(homeTile(4, "PERF LOG", t("VER", "VIEW"), theme.accent,
            () -> { lastPerfLog = DumpChecker.readPerfLogTail(120); selectTab(TAB_FILES); }), tileLp(dp(4), 0));

        fg.addView(strip, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        stage.addView(fg, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        playBtn.requestFocus();
        return stage;
    }

    private LinearLayout.LayoutParams tileLp(int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = left;
        lp.rightMargin = right;
        return lp;
    }

    private View homeTile(final int idx, String label, String val, int accentCol, Runnable onClick) {
        boolean focused = (selectedTile == idx);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setMinimumHeight(dp(50));
        box.setBackground(theme.topAccentBorderBox(this,
            focused ? theme.panelAlt : theme.panel,
            focused ? theme.accent : theme.border, accentCol, 2.5f));
        box.setPadding(dp(10), dp(7), dp(8), dp(7));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnFocusChangeListener((v, hasFocus) -> {
            v.setBackground(theme.topAccentBorderBox(this,
                hasFocus ? theme.panelAlt : theme.panel,
                hasFocus ? theme.accent : theme.border, accentCol, 2.5f));
        });

        TextView k = new TextView(this);
        k.setText(label);
        k.setTextColor(theme.textMuted);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        k.setTypeface(PersonaTheme.fontMedium(this));
        k.setLetterSpacing(0.08f);
        k.setSingleLine(true);
        box.addView(k);

        TextView v = new TextView(this);
        v.setText(val);
        v.setTextColor(theme.ivory);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        v.setTypeface(PersonaTheme.fontBold(this));
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setPadding(0, dp(2), 0, 0);
        box.addView(v);

        box.setOnClickListener(view -> {
            selectedTile = idx;
            onClick.run();
        });
        return box;
    }

    /* ---------------- TAB 1: AJUSTES (Master-Detail, zero flicker) ---------------- */
    private View buildSettingsTab() {
        String[] cats = {
            t("GR\u00C1FICOS", "GRAPHICS"),
            t("RENDIMIENTO", "PERFORMANCE"),
            "AUDIO",
            t("M\u00C9TRICAS", "METRICS"),
            t("TRUCOS", "CHEATS"),
            t("SISTEMA", "SYSTEM")
        };
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackground(theme.box(theme.panel, theme.border, Math.max(1, dp(1))));
        rail.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (int i = 0; i < cats.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(cats[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tv.setTypeface(PersonaTheme.fontBold(this));
            tv.setLetterSpacing(0.06f);
            tv.setPadding(dp(10), dp(10), dp(10), dp(10));
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> {
                if (settingsCat != idx) {
                    settingsCat = idx;
                    settingsScrollY = 0;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    updateSettingsRailStyles();
                    populateSettingsDetail();
                    animateSubPaneEnter(settingsDetailCol);
                    if (settingsScrollView != null) settingsScrollView.scrollTo(0, 0);
                }
            });
            settingsRailViews[i] = tv;
            rail.addView(tv);
        }
        updateSettingsRailStyles();
        root.addView(rail, new LinearLayout.LayoutParams(dp(148), ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView sv = new ScrollView(this);
        settingsScrollView = sv;
        settingsDetailCol = new LinearLayout(this);
        settingsDetailCol.setOrientation(LinearLayout.VERTICAL);
        settingsDetailCol.setBackground(theme.box(theme.panel, theme.border, Math.max(1, dp(1))));
        settingsDetailCol.setPadding(dp(14), dp(10), dp(14), dp(14));
        populateSettingsDetail();

        sv.addView(settingsDetailCol);
        final int targetSy = settingsScrollY;
        if (targetSy > 0) sv.post(() -> sv.scrollTo(0, targetSy));
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        svLp.leftMargin = dp(10);
        root.addView(sv, svLp);
        return root;
    }

    private void updateSettingsRailStyles() {
        for (int i = 0; i < settingsRailViews.length; i++) {
            TextView tv = settingsRailViews[i];
            if (tv == null) continue;
            boolean act = (i == settingsCat);
            tv.setTextColor(act ? theme.accent : theme.textMuted);
            tv.setBackground(act ? theme.box(theme.panelAlt, theme.accent, Math.max(1, dp(1))) : null);
        }
    }

    private void populateSettingsDetail() {
        if (settingsDetailCol == null) return;
        LinearLayout detail = settingsDetailCol;
        detail.removeAllViews();

        if (settingsCat == 0) {
            addGlossaryBar(detail, 1);
            detail.addView(theme.sectionHeader(this, t("RESOLUCI\u00D3N Y ESCALA", "RESOLUTION & SCALE")));
            addChoiceRow(detail, t("Escala de renderizado", "Render Scale"),
                t("Define la nitidez del juego. 1x (960\u00D7544 original) da los mejores FPS; 2x (1920\u00D71088) se ve m\u00E1s fino pero pide m\u00E1s GPU.",
                  "Controls sharpness. 1x (native 960\u00D7544) gives best FPS; 2x (1920\u00D71088) looks sharper with heavier GPU load."),
                new String[] { "1x", "2x" }, new String[] { "1", "2" }, "render_scale", "1", null);
            addChoiceRow(detail, t("Relaci\u00F3n de aspecto", "Aspect Ratio"),
                t("C\u00F3mo se ajusta la imagen a tu pantalla. Usa FIT (16:9 exacto) para Dual Ring; STRETCH estira; FILL recorta bordes.",
                  "How the image fits your screen. Use FIT (true 16:9) for Dual Ring; STRETCH widens; FILL crops edges."),
                new String[] { "FIT", "STRETCH", "FILL" }, new String[] { "fit", "stretch", "fill" }, "aspect", "fit", null);
            detail.addView(theme.sectionHeader(this, t("POST-PROCESADO Y TEXTURAS", "POST-PROCESSING & TEXTURES")));
            addChoiceRow(detail, "FXAA 3.11",
                t("Suaviza bordes dentados. D\u00E9jalo en OFF para mantener 60 FPS; act\u00EDvalo solo si te sobra potencia.",
                  "Smooths jagged edges. Keep OFF for steady 60 FPS; enable only with extra GPU headroom."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "post_aa", "0", null);
            addChoiceRow(detail, "CAS Sharpen",
                t("Aumenta la nitidez de la imagen final. OFF por defecto para no cargar la GPU.",
                  "Adds final contrast sharpening. OFF by default to avoid extra GPU cost."),
                new String[] { "OFF", "0.25", "0.50", "0.75" }, new String[] { "0.0", "0.25", "0.50", "0.75" }, "sharpen", "0.0", null);
            addChoiceRow(detail, t("Filtrado anisotr\u00F3pico", "Anisotropy"),
                t("Evita que suelos y escenarios se vean borrosos de lejos. 4x es el equilibrio ideal en celular.",
                  "Keeps floors and stages sharp at angles. 4x is the ideal mobile balance."),
                new String[] { "1x", "4x", "8x", "16x" }, new String[] { "1", "4", "8", "16" }, "anisotropy", "4", null);
            addChoiceRow(detail, "FB Fetch Blit (Vulkan)",
                t("Forma en que se mezclan efectos de luz en Vulkan. Deja COPY (recomendado en Adreno); prueba BLIT si ves fallos visuales.",
                  "How Vulkan resolves lighting/blend effects. Keep COPY (best on Adreno); try BLIT if you see glitches."),
                new String[] { "COPY", "BLIT" }, new String[] { "0", "1" }, "gpu_fetch_blit", "0", null);
            addChoiceRow(detail, t("Decodificar BC en CPU", "CPU BC Fallback"),
                t("Compatibilidad para GPUs viejas. Activa ON solo si ves texturas negras o rotas (en Adreno deja OFF).",
                  "Compatibility mode for older GPUs. Turn ON only if textures look black or garbled (keep OFF on Adreno)."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "gpu_no_bc", "0", null);
        } else if (settingsCat == 1) {
            addGlossaryBar(detail, 2);
            detail.addView(theme.sectionHeader(this, t("VELOCIDAD Y PRESENTACI\u00D3N", "FRAMERATE & PRESENTATION")));
            addChoiceRow(detail, t("FPS objetivo", "Target FPS"),
                t("Fluidez m\u00E1xima (original: 30 FPS). Usa 60 para mayor suavidad; baja a 30 para ahorrar bater\u00EDa y calor.",
                  "Maximum smoothness (PS Vita original: 30 FPS). Pick 60 for smoother play; 30 saves heat and battery."),
                new String[] { "30", "60" }, new String[] { "30", "60" }, "frame_rate", "60", null);
            addChoiceRow(detail, t("Auto 30 FPS en FMVs", "Auto FMV 30 FPS"),
                t("Baja a 30 FPS solo durante videos H.264 para que el audio coincida exacto. D\u00E9jalo en ON.",
                  "Drops to 30 FPS only during H.264 cutscenes for exact audio sync. Keep ON."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "movie_30", "1", null);
            addChoiceRow(detail, "Frames in Flight",
                t("Cu\u00E1ntos fotogramas prepara el CPU antes de mostrarlos. 2 = ideal; 1 = respuesta r\u00E1pida; 3 = menos tirones.",
                  "How many frames the CPU prepares ahead. 2 = balanced; 1 = lowest lag; 3 = smoother throughput."),
                new String[] { "1", "2", "3" }, new String[] { "1", "2", "3" }, "frames_in_flight", "2", null);
            addChoiceRow(detail, "Present Mode",
                t("MAILBOX = fluido sin cortes (recomendado). FIFO = V-Sync estable. IMMEDIATE = m\u00E1s r\u00E1pido pero puede cortar la imagen.",
                  "MAILBOX = smooth no tearing (recommended). FIFO = strict V-Sync. IMMEDIATE = fastest, may tear."),
                new String[] { "MAILBOX", "FIFO", "IMMEDIATE" },
                new String[] { "mailbox", "fifo", "immediate" }, "present_mode", "mailbox", null);
            addChoiceRow(detail, t("Compilaci\u00F3n async shaders", "Async Shader Build"),
                t("Prepara efectos visuales en segundo plano y los guarda en cach\u00E9 (SPIR-V) para evitar tirones. Recomendado: ON.",
                  "Builds visual effects in the background and caches them (SPIR-V) to prevent stutters. Recommended: ON."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "gpu_async", "1", null);
            detail.addView(noteText(t(
                "Tip: Para jugar estable, empieza con 1x, 60 FPS, MAILBOX, Frames=2 y FXAA/Sharpen en OFF.",
                "Tip: For stable play, start with 1x, 60 FPS, MAILBOX, Frames=2, and FXAA/Sharpen OFF.")));

            detail.addView(theme.sectionHeader(this, t("KERNEL BOOST CON ROOT [EXPERIMENTAL]", "ROOT KERNEL BOOST [EXPERIMENTAL]")));
            LinearLayout rootCard = filesCard(theme.warn);
            TextView expWarn = new TextView(this);
            expWarn.setText(t(
                "EXPERIMENTAL \u00B7 Solo para celulares con root (su). Mientras juegas ajusta temporalmente l\u00EDmites t\u00E9rmicos y frecuencias de CPU/GPU Adreno para sostener FPS. Al pausar o salir restaura autom\u00E1ticamente todos los valores originales.",
                "EXPERIMENTAL \u00B7 Rooted devices only (su). Temporarily raises thermal limits and CPU/Adreno GPU clocks while playing to sustain FPS. Automatically restores every original value on pause or exit."));
            expWarn.setTextColor(theme.warn);
            expWarn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
            expWarn.setTypeface(PersonaTheme.fontMedium(this));
            expWarn.setPadding(0, 0, 0, dp(6));
            rootCard.addView(expWarn);

            addChoiceRow(rootCard, t("Root Kernel Boost (EXPERIMENTAL)", "Root Kernel Boost (EXPERIMENTAL)"),
                t("Apagado por defecto. Act\u00EDvalo solo si tienes root y quieres probar m\u00E1s estabilidad (puede calentar m\u00E1s el equipo).",
                  "OFF by default. Enable only if rooted and testing extra stability (may increase heat)."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "root_kernel_boost", "0", null);

            LinearLayout rRow = new LinearLayout(this);
            rRow.setOrientation(LinearLayout.HORIZONTAL);
            rRow.setGravity(Gravity.CENTER_VERTICAL);
            final TextView rootStatus = new TextView(this);
            rootStatus.setText(t("Estado: ", "Status: ") + RootKernelBoost.getLastSummary());
            rootStatus.setTextColor(theme.textMuted);
            rootStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            rootStatus.setTypeface(Typeface.MONOSPACE);

            TextView probeBtn = theme.actionButton(this, t("PROBAR ROOT (su)", "TEST ROOT (su)"), false);
            probeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            probeBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
            probeBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                rootStatus.setText(t("Comprobando root...", "Checking root..."));
                rootStatus.setTextColor(theme.accent2);
                new Thread(() -> {
                    final RootKernelBoost.Result r = RootKernelBoost.probeRoot();
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        String msg = r.available
                            ? ("ROOT OK: " + r.summary)
                            : t("Sin acceso root (su no disponible)", "No root access (su unavailable)");
                        rootStatus.setText(msg);
                        rootStatus.setTextColor(r.available ? theme.ok : theme.warn);
                        Toast.makeText(LauncherActivity.this, msg, Toast.LENGTH_SHORT).show();
                    });
                }, "pp4d-root-probe").start();
            });
            rRow.addView(probeBtn);
            LinearLayout.LayoutParams rslp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rslp.leftMargin = dp(10);
            rRow.addView(rootStatus, rslp);
            rootCard.addView(rRow, topMarginLp(6));
            detail.addView(rootCard, topMarginLp(4));
        } else if (settingsCat == 2) {
            addGlossaryBar(detail, 4);
            detail.addView(theme.sectionHeader(this, t("AUDIO Y SINCRONIZACI\u00D3N", "AUDIO & SYNC")));
            addChoiceRow(detail, t("Volumen maestro", "Master Volume"),
                t("Controla el volumen general dentro del juego (no cambia la m\u00FAsica del launcher).",
                  "Sets overall in-game volume (does not change launcher music)."),
                new String[] { "0%", "50%", "75%", "100%" },
                new String[] { "0.0", "0.50", "0.75", "1.0" }, "volume", "1.0", null);
            addChoiceRow(detail, t("Cola de buffers (AAudio)", "Audio Queue Buffers"),
                t("Colch\u00F3n de audio antes de sonar. Deja 2 (~66 ms, 0 cortes); sube a 3\u20134 si el sonido se corta o truena.",
                  "Audio safety buffer. Keep 2 (~66 ms, 0 dropouts); raise to 3\u20134 if sound crackles."),
                new String[] { "1", "2", "3", "4" }, new String[] { "1", "2", "3", "4" }, "audio_buffers", "2", null);
            addChoiceRow(detail, t("Ajuste A/V (ms)", "A/V Sync Trim (ms)"),
                t("Corrige desfase entre m\u00FAsica y notas (muy \u00FAtil con aud\u00EDfonos Bluetooth). 0 = sin cambio.",
                  "Fixes audio-vs-note delay (especially on Bluetooth earbuds). 0 = default."),
                new String[] { "-40", "-20", "0", "+20", "+40" },
                new String[] { "-40", "-20", "0", "20", "40" }, "audio_sync_trim_ms", "0", null);
        } else if (settingsCat == 3) {
            addGlossaryBar(detail, 2);
            detail.addView(theme.sectionHeader(this, t("M\u00C9TRICAS EN PANTALLA (ESTILO PDG3)", "ON-SCREEN METRICS (PDG3 STYLE)")));
            addChoiceRow(detail, t("Estilo", "Style"),
                t("Elige cu\u00E1nta info mostrar arriba durante el juego. OFF = oculta (0 carga); FPS = solo cuadros/s; COMP/FULL a\u00F1aden CPU, GPU, RAM, \u00B0C y Audio.",
                  "Pick how much live info shows while playing. OFF = hidden (0 overhead); FPS = framerate only; COMP/FULL add CPU, GPU, RAM, \u00B0C & Audio."),
                new String[] { "OFF", "FPS", "COMP", "FULL" },
                new String[] { "off", "fps", "compact", "detailed" }, "perf_hud_style", "compact",
                () -> {
                    boolean on = !"off".equals(ini.getStr("perf_hud_style", "compact"));
                    ini.putInt("debug_hud", on ? 1 : 0);
                    ini.save();
                });
            addChoiceRow(detail, t("Posici\u00F3n", "Position"),
                t("D\u00F3nde colocar la barra de m\u00E9tricas. Los botones \u270E/\u2715 se apartan solos para no taparla.",
                  "Where to place the metrics bar. The \u270E/\u2715 HUD buttons shift automatically to avoid overlap."),
                new String[] { t("IZQ", "LEFT"), t("CENTRO", "CENTER"), t("DER", "RIGHT") },
                new String[] { "0", "1", "2" }, "perf_hud_pos", "0", null);
            addChoiceRow(detail, t("Tama\u00F1o de texto", "Text Size"),
                t("Hace la barra m\u00E1s peque\u00F1a o m\u00E1s f\u00E1cil de leer seg\u00FAn tu pantalla.",
                  "Makes the metrics bar more compact or easier to read."),
                new String[] { t("PEQ", "SMALL"), "MED", t("GRA", "LARGE") },
                new String[] { "0", "1", "2" }, "perf_hud_size", "1", null);

            detail.addView(theme.sectionHeader(this, t("TRANSPARENCIA Y FONDO", "TRANSPARENCY & BACKGROUND")));
            final TextView mBgVal = new TextView(this);
            int curMbg = Math.max(0, Math.min(100, ini.getInt("perf_hud_bg", 80)));
            mBgVal.setText(curMbg + "%");
            mBgVal.setTextColor(theme.accent);
            mBgVal.setTypeface(Typeface.MONOSPACE);
            mBgVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);

            final SeekBar mBgBar = new SeekBar(this);
            mBgBar.setMax(20); // 0..100 step 5
            mBgBar.setProgress(Math.round(curMbg / 5f));
            mBgBar.setProgressTintList(ColorStateList.valueOf(theme.accent));
            mBgBar.setThumbTintList(ColorStateList.valueOf(theme.accent));

            addChoiceRow(detail, t("Preajustes de fondo", "Background Presets"),
                t("0% deja solo letras con sombra legible; 85% fondo s\u00F3lido oscuro.",
                  "0% shows shadowed text only; 85% solid dark backdrop."),
                new String[] { "0%", "40%", "70%", "85%" },
                new String[] { "0", "40", "70", "85" }, "perf_hud_bg", "80",
                () -> {
                    int pct = Math.max(0, Math.min(100, ini.getInt("perf_hud_bg", 80)));
                    mBgVal.setText(pct + "%");
                    mBgBar.setProgress(Math.round(pct / 5f));
                });

            LinearLayout mBgRow = new LinearLayout(this);
            mBgRow.setOrientation(LinearLayout.HORIZONTAL);
            mBgRow.setGravity(Gravity.CENTER_VERTICAL);
            mBgRow.setPadding(0, dp(6), 0, dp(2));
            TextView mBgLbl = new TextView(this);
            mBgLbl.setText(t("Opacidad fondo (Manual)", "BG Opacity (Manual)"));
            mBgLbl.setTextColor(theme.text);
            mBgLbl.setTypeface(PersonaTheme.fontMedium(this));
            mBgLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            mBgRow.addView(mBgLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            mBgRow.addView(mBgVal);
            detail.addView(mBgRow);

            mBgBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                    int pct = p * 5;
                    mBgVal.setText(pct + "%");
                    if (u) {
                        ini.putInt("perf_hud_bg", pct);
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar sb) {}
                @Override public void onStopTrackingTouch(SeekBar sb) {
                    ini.putInt("perf_hud_bg", sb.getProgress() * 5);
                    ini.save();
                }
            });
            detail.addView(mBgBar);
            detail.addView(theme.dividerH(this));

            detail.addView(theme.sectionHeader(this, t("ELEMENTOS VISIBLES", "VISIBLE ELEMENTS")));
            addChoiceRow(detail, "Frametime (ms)",
                t("Muestra cu\u00E1nto tarda cada cuadro en dibujarse (16.6 ms = 60 FPS; 33.3 ms = 30 FPS).",
                  "Time spent per frame (16.6 ms = 60 FPS; 33.3 ms = 30 FPS)."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "perf_show_frametime", "1", null);
            addChoiceRow(detail, "CPU (MHz / %)",
                t("Velocidad y uso del procesador mientras juegas.",
                  "Processor clock speed and usage % while playing."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "perf_show_cpu", "1", null);
            addChoiceRow(detail, "GPU (MHz / %)",
                t("Velocidad y carga del chip gr\u00E1fico (Adreno/Mali).",
                  "Graphics chip clock and load % (Adreno/Mali)."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "perf_show_gpu", "1", null);
            addChoiceRow(detail, "RAM (App / Sistema)",
                t("Cu\u00E1nta memoria usa el juego frente al total de tu equipo.",
                  "How much memory the game uses vs. total device RAM."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "perf_show_ram", "1", null);
            addChoiceRow(detail, t("Temperatura (\u00B0C)", "Temperature (\u00B0C)"),
                t("Calor del dispositivo con color de alerta si se calienta de m\u00E1s.",
                  "Device temperature with amber/red warning when running hot."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "perf_show_temp", "1", null);
            addChoiceRow(detail, "Audio (Cola ms / UR)",
                t("Retraso del buffer de audio y cortes (UR debe mantenerse en 0).",
                  "Audio buffer delay and dropouts (UR should stay at 0)."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "perf_show_audio", "1", null);
        } else if (settingsCat == 4) {
            addGlossaryBar(detail, 5);
            detail.addView(theme.sectionHeader(this, t("TRUCOS Y PARCHES EN VIVO", "CHEATS & LIVE PATCHES")));
            detail.addView(noteText(t(
                "Son temporales (en RAM): no modifican tus archivos ni tu partida guardada. Tambi\u00E9n puedes prenderlos o apagarlos en plena canci\u00F3n desde Quick Menu \u2192 TRUCOS.",
                "These run in memory only and never alter your game files or saves. You can also toggle them mid-song from Quick Menu \u2192 CHEATS.")));
            addChoiceRow(detail, t("Auto-30 FPS en Men\u00FAs", "Auto-30 FPS in Menus"),
                t("Recomendado: ON. Mantiene 60 FPS en baile 3D y baja a 30 en men\u00FAs/resultados para que no se aceleren al doble.",
                  "Recommended: ON. Keeps 60 FPS in 3D songs and uses 30 FPS in menus/results to avoid 2x menu speed."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "fix_menu_30", "0", null);
            addChoiceRow(detail, "No-Fail",
                t("Evita perder la canci\u00F3n aunque falles muchas notas o el p\u00FAblico baje al m\u00EDnimo.",
                  "Stops songs from failing even if you miss notes or Hype hits minimum."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "cheat_nofail", "0", null);
            addChoiceRow(detail, t("Hype al M\u00E1ximo (Freeze)", "Max Hype (Freeze)"),
                t("Mantiene la barra del p\u00FAblico siempre llena para asegurar superar la etapa.",
                  "Keeps the Audience/Hype bar full to guarantee a clear."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "cheat_max_hype", "0", null);
            addChoiceRow(detail, t("Fever Garantizado", "Guaranteed Fever"),
                t("Mantiene activos los 3 anillos de Fever para activar el modo Fever con facilidad y sumar m\u00E1s Hype.",
                  "Keeps all 3 Fever rings active so Fever triggers easily and boosts Hype."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "cheat_fever", "0", null);
            addChoiceRow(detail, t("Good mantiene Combo", "Good Keeps Combo"),
                t("Las notas GOOD ya no rompen tu racha de combo (ideal para jugar c\u00F3modo en pantalla t\u00E1ctil).",
                  "GOOD notes no longer break your combo (great for relaxed touch play)."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "cheat_good_combo", "0", null);
            addChoiceRow(detail, t("Todo Perfect (No-Miss)", "All Perfect (No-Miss)"),
                t("Convierte cada golpe (e incluso fallos) en PERFECT antes de sumar puntaje y combo.",
                  "Turns every hit (and miss) into PERFECT before scoring and combo count."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "cheat_all_perfect", "0", null);
            addChoiceRow(detail, t("Timing de Notas", "Note Timing"),
                t("Cambia qu\u00E9 tan estricto es el margen de tiempo: Sim\u00E9trico (\u00B166ms), F\u00E1cil (+50% m\u00E1s amplio) o Estricto (-25%).",
                  "Adjusts hit window timing: Symmetric (\u00B166ms), Easy (+50% wider) or Strict (-25% tighter)."),
                new String[] { "ORIG", t("SIM\u00C9TRICO", "SYMMETRIC"), t("F\u00C1CIL +50%", "EASY +50%"), t("ESTRICTO", "STRICT") },
                new String[] { "0", "1", "2", "3" }, "cheat_timing", "0", null);
            addChoiceRow(detail, t("Velocidad de Notas", "Note Speed"),
                t("Acelera o frena qu\u00E9 tan r\u00E1pido viajan las notas sin desfasar la m\u00FAsica ni el timing.",
                  "Speeds up or slows down approaching notes without shifting audio or timing."),
                new String[] { "1.0x", "0.75x", "1.25x", "1.50x", "2.00x" },
                new String[] { "0", "1", "2", "3", "4" }, "cheat_note_speed", "0", null);
            addChoiceRow(detail, t("Visibilidad de Notas", "Note Visibility"),
                t("Retos visuales opcionales: las notas se ocultan (HIDDEN), aparecen tarde (SUDDEN) o se desvanecen (FADE).",
                  "Optional visual challenges: hide early (HIDDEN), pop in late (SUDDEN), or fade out (FADE)."),
                new String[] { "NORMAL", "HIDDEN", "SUDDEN", "FADE" },
                new String[] { "0", "1", "2", "3" }, "cheat_note_vis", "0", null);
            addChoiceRow(detail, t("Ocultar HUD del Juego", "Hide Game HUD"),
                t("Esconde los marcadores nativos del juego en canciones para tomar capturas limpias.",
                  "Hides built-in game counters during songs for clean screenshots."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "cheat_hide_game_hud", "0", null);

            detail.addView(theme.sectionHeader(this, t("EXPERIMENTAL Y PROGRESI\u00D3N", "EXPERIMENTAL & PROGRESSION")));
            addChoiceRow(detail, t("Men\u00FA Debug Oculto [EXP]", "Hidden Debug Menu [EXP]"),
                t("Activa el men\u00FA interno original de pruebas del juego. D\u00E9jalo en OFF salvo que quieras curiosear o depurar.",
                  "Enables the game's original hidden test menu. Keep OFF unless exploring or debugging."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "cheat_debug_menu", "0", null);
            detail.addView(noteText(t(
                "C\u00F3mo usar extras de guardado: estando en el men\u00FA del juego abre Quick Menu \u2192 TRUCOS para sumar +1M P$ o Desbloquear Todo (canciones, All Night, trajes, accesorios y personajes). Antes hace un respaldo .zip autom\u00E1tico en savedata/.",
                "How to use save helpers: while in the game menu open Quick Menu \u2192 CHEATS to add +1M P$ or Unlock All (songs, All Night, costumes, accessories & characters). An automatic .zip backup is saved first in savedata/.")));
        } else {
            detail.addView(theme.sectionHeader(this, t("INTERFAZ Y DIAGN\u00D3STICO", "UI & DIAGNOSTICS")));
            addChoiceRow(detail, t("Idioma / Language", "Language"),
                t("AUTO detecta el idioma de tu celular. Puedes fijar ES o EN manualmente si prefieres.",
                  "AUTO detects your phone language. Or choose ES / EN manually."),
                new String[] { "AUTO", "ES", "EN" }, new String[] { "auto", "es", "en" }, "lang", "auto", () -> buildUi());
            addChoiceRow(detail, t("Tema visual", "Theme"),
                t("Cambia los colores del launcher y el men\u00FA r\u00E1pido (Midnight, Velvet o Mono).",
                  "Changes launcher and quick menu colors (Midnight, Velvet or Mono)."),
                new String[] { "MIDNIGHT", "VELVET", "MONO" },
                new String[] { "midnight", "velvet", "mono" }, "theme", "midnight",
                () -> { theme = PersonaTheme.byId(ini.getStr("theme", "midnight")); buildUi(); });
            addChoiceRow(detail, t("Estilo de inicio", "Home Layout"),
                t("Estilo A: arte 16:9 enmarcado. Estilo B: fondo panor\u00E1mico a pantalla completa.",
                  "Style A: framed 16:9 artwork. Style B: full-bleed widescreen backdrop."),
                new String[] { t("ESTILO A", "STYLE A"), t("ESTILO B", "STYLE B") },
                new String[] { "split", "hero" }, "home_style", "split", null);
            addChoiceRow(detail, t("M\u00FAsica de fondo (BGM)", "Background Music (BGM)"),
                t("Activa o apaga la canci\u00F3n SNOWFLAKES - Narasaki Remix en el launcher (se pausa al jugar).",
                  "Turns SNOWFLAKES - Narasaki Remix on/off inside the launcher (pauses while playing)."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "bgm_enabled", "1",
                () -> MenuBgmPlayer.setEnabled(this, ini.getInt("bgm_enabled", 1) != 0));
            /* BGM volume slider */
            LinearLayout bVolRow = new LinearLayout(this);
            bVolRow.setOrientation(LinearLayout.HORIZONTAL);
            bVolRow.setGravity(Gravity.CENTER_VERTICAL);
            bVolRow.setPadding(0, dp(6), 0, dp(2));
            TextView bVolLbl = new TextView(this);
            bVolLbl.setText(t("Volumen m\u00FAsica (BGM)", "BGM Volume"));
            bVolLbl.setTextColor(theme.text);
            bVolLbl.setTypeface(PersonaTheme.fontMedium(this));
            bVolLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            bVolRow.addView(bVolLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView bVolVal = new TextView(this);
            bVolVal.setText(ini.getInt("bgm_vol", 60) + "%");
            bVolVal.setTextColor(theme.accent);
            bVolVal.setTypeface(Typeface.MONOSPACE);
            bVolVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            bVolRow.addView(bVolVal);
            detail.addView(bVolRow);
            SeekBar bVolBar = new SeekBar(this);
            bVolBar.setMax(20);
            int curBv = Math.max(0, Math.min(100, ini.getInt("bgm_vol", 60)));
            bVolBar.setProgress(Math.round(curBv / 5f));
            bVolBar.setProgressTintList(ColorStateList.valueOf(theme.accent));
            bVolBar.setThumbTintList(ColorStateList.valueOf(theme.accent));
            bVolBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                    int pct = p * 5;
                    bVolVal.setText(pct + "%");
                    MenuBgmPlayer.setVolumePercent(LauncherActivity.this, pct);
                }
                @Override public void onStartTrackingTouch(SeekBar sb) {}
                @Override public void onStopTrackingTouch(SeekBar sb) {
                    ini.putInt("bgm_vol", sb.getProgress() * 5);
                    ini.save();
                }
            });
            detail.addView(bVolBar);
            detail.addView(theme.dividerH(this));

            addChoiceRow(detail, t("Sonidos de men\u00FA (SFX)", "Menu Sound Effects (SFX)"),
                t("Efectos t\u00E1ctiles en launcher, asistente y men\u00FA r\u00E1pido dentro del juego.",
                  "UI sound effects across launcher, wizard and in-game quick menu."),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "ui_sfx", "1",
                () -> {
                    boolean en = ini.getInt("ui_sfx", 1) != 0;
                    UiSfxPlayer.setEnabled(this, en);
                    if (en) UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_ON);
                });
            addChoiceRow(detail, "Hitch Log (ms)",
                t("Guarda en pp4d_perf.log cualquier fotograma que supere este umbral.",
                  "Logs frames slower than this threshold to pp4d_perf.log."),
                new String[] { "OFF", "35", "45", "60" }, new String[] { "0", "35", "45", "60" }, "hitch_log_ms", "45", null);

            LinearLayout sysBtns = new LinearLayout(this);
            sysBtns.setOrientation(LinearLayout.HORIZONTAL);
            TextView onbBtn = theme.actionButton(this, t("AJUSTES R\u00C1PIDOS", "QUICK SETUP"), false);
            onbBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                showQuickOnboardModal(true);
            });
            sysBtns.addView(onbBtn);

            TextView welBtn = theme.actionButton(this, t("BIENVENIDA", "WELCOME"), false);
            welBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                showWelcomeIntroModal(true);
            });
            addBtnWithMargin(sysBtns, welBtn, dp(8));

            TextView resetBtn = theme.actionButton(this, t("RESTAURAR AJUSTES", "RESET DEFAULTS"), false);
            resetBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                ini.resetDefaultsPreserveUi();
                Toast.makeText(this, t("Ajustes restaurados", "Defaults restored"), Toast.LENGTH_SHORT).show();
                populateSettingsDetail();
            });
            addBtnWithMargin(sysBtns, resetBtn, dp(8));
            detail.addView(sysBtns, topMarginLp(12));
        }
    }

    private void addGlossaryBar(LinearLayout parent, final int cat) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(theme.topAccentBorderBox(this, theme.panelAlt, theme.border, theme.accent2, 2f));
        bar.setPadding(dp(10), dp(7), dp(10), dp(7));
        TextView hint = new TextView(this);
        hint.setText(t("\u00BFDudas sobre estas opciones o su impacto en FPS?",
            "Unsure what an option does or its FPS impact?"));
        hint.setTextColor(theme.textMuted);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        hint.setTypeface(PersonaTheme.fontRegular(this));
        bar.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = theme.actionButton(this, t("? VER GLOSARIO", "? GLOSSARY"), false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        btn.setPadding(dp(10), dp(5), dp(10), dp(5));
        btn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            showGlossaryModal(cat);
        });
        bar.addView(btn);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(4);
        parent.addView(bar, blp);
    }

    private void addChoiceRow(LinearLayout parent, String label, String[] labels, String[] vals,
                              String key, String def, Runnable afterChange) {
        addChoiceRow(parent, label, null, labels, vals, key, def, afterChange);
    }

    private void addChoiceRow(LinearLayout parent, String label, String desc, String[] labels, String[] vals,
                              String key, String def, Runnable afterChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        LinearLayout lblCol = new LinearLayout(this);
        lblCol.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(theme.text);
        tv.setTypeface(PersonaTheme.fontMedium(this));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.8f);
        lblCol.addView(tv);
        if (desc != null && !desc.isEmpty()) {
            TextView dv = new TextView(this);
            dv.setText(desc);
            dv.setTextColor(theme.textMuted);
            dv.setTypeface(PersonaTheme.fontRegular(this));
            dv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
            dv.setPadding(0, dp(1), dp(8), 0);
            lblCol.addView(dv);
        }
        row.addView(lblCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String cur = ini.getStr(key, def);
        LinearLayout grp = new LinearLayout(this);
        grp.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] chips = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int ci = i;
            final String val = vals[i];
            boolean sel = cur.equals(val);
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            chip.setTypeface(PersonaTheme.fontBold(this));
            chip.setTextColor(sel ? theme.accentText : theme.textMuted);
            chip.setBackground(theme.focusableButtonBg(this,
                sel ? theme.accent : theme.panelAlt,
                sel ? theme.accent : theme.border,
                sel ? theme.ivory : theme.accent2, 2f));
            chip.setPadding(dp(10), dp(6), dp(10), dp(6));
            chip.setClickable(true);
            chip.setFocusable(true);
            chips[i] = chip;
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) cLp.leftMargin = dp(4);
            chip.setOnClickListener(v -> {
                String prev = ini.getStr(key, def);
                if (!"ui_sfx".equals(key) && !val.equals(prev)) {
                    boolean isToggle = (vals.length == 2 && ("0".equals(vals[0]) || "1".equals(vals[0])));
                    if (isToggle) {
                        UiSfxPlayer.play(this, "1".equals(val) ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
                    } else {
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    }
                }
                ini.put(key, val);
                ini.save();
                for (int j = 0; j < chips.length; j++) {
                    boolean js = (j == ci);
                    chips[j].setTextColor(js ? theme.accentText : theme.textMuted);
                    chips[j].setBackground(theme.focusableButtonBg(this,
                        js ? theme.accent : theme.panelAlt,
                        js ? theme.accent : theme.border,
                        js ? theme.ivory : theme.accent2, 2f));
                }
                if (afterChange != null) afterChange.run();
            });
            grp.addView(chip, cLp);
        }
        row.addView(grp);
        parent.addView(row);
        parent.addView(theme.dividerH(this));
    }

    private TextView noteText(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(theme.textMuted);
        tv.setTypeface(PersonaTheme.fontRegular(this));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setPadding(0, dp(10), 0, 0);
        return tv;
    }

    private String padModeName(int m) {
        switch (m) {
            case 0: return "CLASSIC";
            case 1: return "DUAL AUTO";
            case 2: return "RING";
            case 3: return "OFF";
            default: return "DUAL AUTO";
        }
    }

    /* ---------------- TAB 2: MANDO (PDG3Android-grade hub, zero flicker) ---------------- */
    private View buildPadTab() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);

        ScrollView leftScroll = new ScrollView(this);
        padScrollView = leftScroll;
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackground(theme.box(theme.panel, theme.border, Math.max(1, dp(1))));
        left.setPadding(dp(12), dp(8), dp(12), dp(12));

        /* 1. Connected Hardware Gamepads */
        left.addView(theme.sectionHeader(this, t("MANDOS F\u00CDSICOS DETECTADOS", "DETECTED PHYSICAL GAMEPADS")));
        padListCol = new LinearLayout(this);
        padListCol.setOrientation(LinearLayout.VERTICAL);
        left.addView(padListCol);
        refreshPadListInPlace();
        left.addView(noteText(t(
            "Soporta Xbox, DualShock 4, DualSense, Switch Pro, GameSir, 8BitDo, Backbone, Kishi, Gulikit, Flydigi, Razer y m\u00E1s. Ignora uinput/huella/sensores.",
            "Supports Xbox, DualShock 4, DualSense, Switch Pro, GameSir, 8BitDo, Backbone, Kishi, Gulikit, Flydigi, Razer & more. Filters uinput/sensors.")));

        /* 2. Touch & Haptic */
        addGlossaryBar(left, 3);
        left.addView(theme.sectionHeader(this, t("CONTROL T\u00C1CTIL Y RING 960\u00D7544", "TOUCH & 960\u00D7544 RING")));
        addChoiceRow(left, t("Modo inicial", "Default Mode"),
            t("DUAL alterna autom\u00E1ticamente entre mando cl\u00E1sico y anillo 960\u00D7544 en canci\u00F3n.",
              "DUAL auto-switches between classic pad and 960\u00D7544 ring during songs."),
            new String[] { "CLASSIC", "DUAL", "RING", "OFF" },
            new String[] { "0", "1", "2", "3" }, "pad_mode", "1",
            () -> {
                if (padPreview != null) padPreview.update(theme, ini.getInt("pad_mode", 1), ini.getInt("touch_opacity", 75));
                updatePadPreviewInfo();
            });

        /* Opacity SeekBar */
        LinearLayout opRow = new LinearLayout(this);
        opRow.setOrientation(LinearLayout.HORIZONTAL);
        opRow.setGravity(Gravity.CENTER_VERTICAL);
        opRow.setPadding(0, dp(6), 0, dp(2));
        TextView opLbl = new TextView(this);
        opLbl.setText(t("Opacidad t\u00E1ctil", "Touch Opacity"));
        opLbl.setTextColor(theme.text);
        opLbl.setTypeface(PersonaTheme.fontMedium(this));
        opLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        opRow.addView(opLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView opVal = new TextView(this);
        opVal.setText(ini.getInt("touch_opacity", 75) + "%");
        opVal.setTextColor(theme.accent);
        opVal.setTypeface(Typeface.MONOSPACE);
        opVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        opRow.addView(opVal);
        left.addView(opRow);

        SeekBar opBar = new SeekBar(this);
        opBar.setMax(16); // 20..100 step 5
        int curOp = Math.max(20, Math.min(100, ini.getInt("touch_opacity", 75)));
        opBar.setProgress(Math.round((curOp - 20) / 5f));
        opBar.setProgressTintList(ColorStateList.valueOf(theme.accent));
        opBar.setThumbTintList(ColorStateList.valueOf(theme.accent));
        opBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int pct = 20 + progress * 5;
                opVal.setText(pct + "%");
                if (padPreview != null) padPreview.update(theme, ini.getInt("pad_mode", 1), pct);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                ini.putInt("touch_opacity", 20 + sb.getProgress() * 5);
                ini.save();
            }
        });
        left.addView(opBar);
        left.addView(theme.dividerH(this));

        addChoiceRow(left, t("Auto-ocultar con mando f\u00EDsico", "Auto-hide on gamepad"),
            t("Esconde los controles t\u00E1ctiles al detectar un mando Bluetooth/USB.",
              "Hides touch controls automatically when a physical gamepad connects."),
            new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "pad_autohide", "1", null);
        addChoiceRow(left, t("Ocultar botones HUD (\u270E / \u2715)", "Hide HUD Buttons (\u270E / \u2715)"),
            t("Quita los botones compactos Editar (\u270E) y Ocultar (\u2715) en partida. El tipo de control sigue en Men\u00FA R\u00E1pido.",
              "Hides the compact Edit (\u270E) and Quick-Hide (\u2715) HUD buttons in-game. Touch mode stays in Quick Menu."),
            new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "pad_hide_pill", "0", null);
        addChoiceRow(left, t("Vibraci\u00F3n t\u00E1ctil", "Touch Haptic"),
            t("Respuesta h\u00E1ptica breve al pulsar botones en pantalla.",
              "Short haptic tick when pressing on-screen touch buttons."),
            new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "pad_haptic", "0", null);
        addChoiceRow(left, t("Tolerancia anillo (Slop)", "Ring Hit Slop"),
            t("Ampl\u00EDa el \u00E1rea t\u00E1ctil de los 6 c\u00EDrculos del modo Ring.",
              "Expands touch hitbox around the 6 Ring targets."),
            new String[] { "1.05x", "1.22x", "1.35x" }, new String[] { "1.05", "1.22", "1.35" }, "pad_ring_slop", "1.22", null);

        LinearLayout touchEditRow = new LinearLayout(this);
        touchEditRow.setOrientation(LinearLayout.HORIZONTAL);
        touchEditRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView customCountTv = new TextView(this);
        customCountTv.setText(t("Ajustados: ", "Custom: ") + TouchOverlayView.countCustomizedControls(this));
        customCountTv.setTextColor(theme.textMuted);
        customCountTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        customCountTv.setTypeface(Typeface.MONOSPACE);
        TextView resetLayoutsBtn = theme.actionButton(this, t("RESTAURAR LAYOUTS T\u00C1CTILES", "RESET TOUCH LAYOUTS"), false);
        resetLayoutsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        resetLayoutsBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        resetLayoutsBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
            TouchOverlayView.resetAllCustomLayouts(this);
            customCountTv.setText(t("Ajustados: 0", "Custom: 0"));
            Toast.makeText(this, t("Layouts SCR, Ring y Classic restaurados", "SCR, Ring & Classic layouts reset"),
                Toast.LENGTH_SHORT).show();
        });
        touchEditRow.addView(resetLayoutsBtn);
        LinearLayout.LayoutParams cclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cclp.leftMargin = dp(8);
        touchEditRow.addView(customCountTv, cclp);
        left.addView(touchEditRow, topMarginLp(6));
        left.addView(noteText(t(
            "En partida toca \u270E (o Men\u00FA R\u00E1pido \u2192 MANDO \u2192 Editar) para arrastrar y escalar SCR, Ring y Classic.",
            "In-game tap \u270E (or Quick Menu \u2192 PAD \u2192 Edit) to drag & resize SCR, Ring and Classic.")));

        /* 3. Physical Gamepad Options */
        left.addView(theme.sectionHeader(this, t("AJUSTES DE MANDO F\u00CDSICO", "PHYSICAL GAMEPAD OPTIONS")));
        addChoiceRow(left, t("Iconos / Prompts", "Button Glyphs"),
            t("S\u00EDmbolos mostrados en botones y remapeo del launcher.",
              "Button glyph family shown across launcher and remapper."),
            new String[] { "AUTO", "PS", "XBOX", "SWITCH" },
            new String[] { "auto", "ps", "xbox", "switch" }, "pad_prompts", "auto",
            this::updatePromptBadgesInPlace);
        addChoiceRow(left, t("Zona muerta stick (Deadzone)", "Stick Deadzone"),
            t("Ignora micro-movimientos o drift de los sticks anal\u00F3gicos.",
              "Filters small resting drift on analog sticks."),
            new String[] { "0%", "10%", "15%", "20%", "30%" },
            new String[] { "0.00", "0.10", "0.15", "0.20", "0.30" }, "stick_deadzone", "0.15",
            this::updatePadPreviewInfo);

        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = dp(8);
        boolean ninSwap = GamepadRemapper.isNintendoSwapped(this);
        padNinBtn = theme.actionButton(this,
            ninSwap ? t("NINTENDO A\u2194B [ON]", "NINTENDO A\u2194B [ON]")
                    : t("NINTENDO A\u2194B / X\u2194Y", "NINTENDO A\u2194B / X\u2194Y"), ninSwap);
        padNinBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        padNinBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
        padNinBtn.setOnClickListener(v -> {
            GamepadRemapper.applyNintendoSwap(this);
            boolean on = GamepadRemapper.isNintendoSwapped(this);
            UiSfxPlayer.play(this, on ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
            refreshPadBindingsInPlace();
        });
        presetRow.addView(padNinBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));

        TextView resetGpBtn = theme.actionButton(this, t("RESTAURAR MAPEO", "RESET BINDINGS"), false);
        resetGpBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        resetGpBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
        resetGpBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
            GamepadRemapper.resetAll(this);
            Toast.makeText(this, t("Mapeo restaurado", "Bindings reset"), Toast.LENGTH_SHORT).show();
            refreshPadBindingsInPlace();
        });
        LinearLayout.LayoutParams rgpLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rgpLp.leftMargin = dp(6);
        presetRow.addView(resetGpBtn, rgpLp);
        left.addView(presetRow, prLp);

        /* 4. 12-Button Remapper Grid (in-place container) */
        left.addView(theme.sectionHeader(this, t("REMAPEO (12 BOTONES) \u2014 TOCA PARA ASIGNAR", "REMAP (12 BUTTONS) \u2014 TAP TO BIND")));
        padRemapCol = new LinearLayout(this);
        padRemapCol.setOrientation(LinearLayout.VERTICAL);
        left.addView(padRemapCol);
        left.addView(noteText(t(
            "Fix PDG3: KEYCODE_BACK de mandos Bluetooth se env\u00EDa como SELECT dentro del juego; el gesto Back del m\u00F3vil abre el Back Dock.",
            "PDG3 fix: Bluetooth controller KEYCODE_BACK maps to SELECT in-game; phone Back gesture opens the Back Dock.")));

        leftScroll.addView(left);
        final int targetPy = padScrollY;
        if (targetPy > 0) leftScroll.post(() -> leftScroll.scrollTo(0, targetPy));
        root.addView(leftScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.32f));

        /* Right Live Preview */
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(theme.box(theme.panel, theme.border, Math.max(1, dp(1))));
        right.setPadding(dp(8), dp(6), dp(8), dp(8));
        right.addView(theme.sectionHeader(this, t("VISTA PREVIA 960\u00D7544", "960\u00D7544 PREVIEW")));
        padPreview = new PadPreviewView(this, theme, ini.getInt("pad_mode", 1), ini.getInt("touch_opacity", 75));
        right.addView(padPreview, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        padPreviewInfoTv = new TextView(this);
        padPreviewInfoTv.setTextColor(theme.accent2);
        padPreviewInfoTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        padPreviewInfoTv.setTypeface(Typeface.MONOSPACE);
        padPreviewInfoTv.setPadding(dp(4), dp(6), dp(4), dp(2));
        right.addView(padPreviewInfoTv);

        refreshPadBindingsInPlace();

        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.92f);
        rLp.leftMargin = dp(10);
        root.addView(right, rLp);
        return root;
    }

    private void refreshPadListInPlace() {
        if (padListCol == null) return;
        padListCol.removeAllViews();
        List<String> pads = GamepadUtils.listConnectedControllers(es());
        if (pads.isEmpty()) {
            padListCol.addView(checkRow(t("Ning\u00FAn mando f\u00EDsico (filtro anti-OEM activo)", "No physical gamepad (OEM filter active)"), false));
        } else {
            for (String p : pads) padListCol.addView(checkRow(p, true));
        }
    }

    private void updatePadPreviewInfo() {
        if (padPreviewInfoTv == null) return;
        int customBinds = GamepadRemapper.countCustomBindings(this);
        padPreviewInfoTv.setText(t(
            "Mapeos activos: " + customBinds + " \u00B7 Deadzone: " + ini.getStr("stick_deadzone", "0.15")
                + " \u00B7 DUAL: DanceProcess st=11",
            "Active remaps: " + customBinds + " \u00B7 Deadzone: " + ini.getStr("stick_deadzone", "0.15")
                + " \u00B7 DUAL: DanceProcess st=11"));
    }

    private void refreshPadBindingsInPlace() {
        String promptStyle = GamepadUtils.resolvePromptStyle(ini.getStr("pad_prompts", "auto"));
        if (padNinBtn != null) {
            boolean ninSwap = GamepadRemapper.isNintendoSwapped(this);
            padNinBtn.setText(ninSwap
                ? t("NINTENDO A\u2194B [ON]", "NINTENDO A\u2194B [ON]")
                : t("NINTENDO A\u2194B / X\u2194Y", "NINTENDO A\u2194B / X\u2194Y"));
            padNinBtn.setTextColor(ninSwap ? theme.accentText : theme.text);
            padNinBtn.setBackground(theme.focusableButtonBg(this,
                ninSwap ? theme.accent : theme.panelAlt,
                ninSwap ? theme.accent : theme.border,
                ninSwap ? theme.ivory : theme.accent2, 2f));
        }
        if (padRemapCol != null) {
            padRemapCol.removeAllViews();
            for (int i = 0; i < GamepadRemapper.SLOTS.length; i += 2) {
                LinearLayout pair = new LinearLayout(this);
                pair.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                plp.topMargin = dp(5);
                pair.addView(remapSlotChip(GamepadRemapper.SLOTS[i], promptStyle),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (i + 1 < GamepadRemapper.SLOTS.length) {
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    rlp.leftMargin = dp(6);
                    pair.addView(remapSlotChip(GamepadRemapper.SLOTS[i + 1], promptStyle), rlp);
                }
                padRemapCol.addView(pair, plp);
            }
        }
        updatePadPreviewInfo();
    }

    private View remapSlotChip(final GamepadRemapper.ActionSlot slot, String promptStyle) {
        int phys = GamepadRemapper.getPhysicalForAction(this, slot.gameKeyCode);
        boolean modified = (phys != slot.gameKeyCode);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(theme.focusableButtonBg(this, theme.panelAlt,
            modified ? theme.accent : theme.border, theme.accent2, 2f));
        row.setPadding(dp(8), dp(6), dp(8), dp(6));
        row.setClickable(true);
        row.setFocusable(true);

        TextView lbl = new TextView(this);
        lbl.setText(es() ? slot.labelEs : slot.labelEn);
        lbl.setTextColor(theme.text);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        lbl.setTypeface(PersonaTheme.fontMedium(this));
        lbl.setSingleLine(true);
        lbl.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView bind = theme.badge(this, GamepadRemapper.keyLabel(phys, promptStyle),
            modified ? theme.accent : theme.bg, modified ? theme.accentText : theme.accent2,
            modified ? theme.accent : theme.border);
        row.addView(bind);

        row.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            showRemapCaptureModal(slot);
        });
        return row;
    }

    private void showRemapCaptureModal(final GamepadRemapper.ActionSlot slot) {
        remapCaptureGameKey = slot.gameKeyCode;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(20), dp(16), dp(20), dp(16));

        TextView hdr = new TextView(this);
        hdr.setText(t("ASIGNAR BOT\u00D3N F\u00CDSICO", "BIND PHYSICAL BUTTON"));
        hdr.setTextColor(theme.accent);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hdr.setTypeface(PersonaTheme.fontExtraBold(this));
        hdr.setLetterSpacing(0.08f);
        card.addView(hdr);

        TextView msg = new TextView(this);
        msg.setText(t("Pulsa un bot\u00F3n del mando para:\n", "Press any gamepad button for:\n")
            + (es() ? slot.labelEs : slot.labelEn));
        msg.setTextColor(theme.ivory);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        msg.setTypeface(PersonaTheme.fontBold(this));
        msg.setPadding(0, dp(10), 0, dp(14));
        card.addView(msg);

        TextView cancel = theme.actionButton(this,
            t("CANCELAR [" + GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto")) + "]",
              "CANCEL [" + GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto")) + "]"), false);
        cancel.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        card.addView(cancel);

        showModalCard(card, 380);
    }

    /* ---------------- TAB 4: ARCHIVOS (Master-Detail 3 cols: DATOS Y FW / MODS / SAVES Y LOGS) ---------------- */
    private View buildFilesTab() {
        String[] cats = {
            t("DATOS Y FW", "DATA & FW"),
            "MODS (.ZIP)",
            t("SAVES Y LOGS", "SAVES & LOGS")
        };
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackground(theme.box(theme.panel, theme.border, Math.max(1, dp(1))));
        rail.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (int i = 0; i < cats.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(cats[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tv.setTypeface(PersonaTheme.fontBold(this));
            tv.setLetterSpacing(0.06f);
            tv.setPadding(dp(10), dp(10), dp(10), dp(10));
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> {
                if (filesCat != idx) {
                    filesCat = idx;
                    filesScrollY = 0;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    updateFilesRailStyles();
                    populateFilesDetail();
                    animateSubPaneEnter(filesDetailCol);
                    if (filesScrollView != null) filesScrollView.scrollTo(0, 0);
                }
            });
            filesRailViews[i] = tv;
            rail.addView(tv);
        }
        updateFilesRailStyles();
        root.addView(rail, new LinearLayout.LayoutParams(dp(148), ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView sv = new ScrollView(this);
        filesScrollView = sv;
        filesDetailCol = new LinearLayout(this);
        filesDetailCol.setOrientation(LinearLayout.VERTICAL);
        populateFilesDetail();

        sv.addView(filesDetailCol);
        final int targetFy = filesScrollY;
        if (targetFy > 0) sv.post(() -> sv.scrollTo(0, targetFy));
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        svLp.leftMargin = dp(10);
        root.addView(sv, svLp);
        return root;
    }

    private void updateFilesRailStyles() {
        for (int i = 0; i < filesRailViews.length; i++) {
            TextView tv = filesRailViews[i];
            if (tv == null) continue;
            boolean act = (i == filesCat);
            tv.setTextColor(act ? theme.accent : theme.textMuted);
            tv.setBackground(act ? theme.box(theme.panelAlt, theme.accent, Math.max(1, dp(1))) : null);
        }
    }

    private void populateFilesDetail() {
        if (filesDetailCol == null) return;
        LinearLayout detail = filesDetailCol;
        detail.removeAllViews();
        final DumpChecker dc = DumpChecker.inspect();

        if (filesCat == 0) {
            LinearLayout hdr = new LinearLayout(this);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setGravity(Gravity.CENTER_VERTICAL);
            hdr.setBackground(theme.topAccentBox(this, theme.panel, dc.allReady ? theme.ok : theme.warn));
            hdr.setPadding(dp(12), dp(8), dp(12), dp(8));

            LinearLayout hdrTxt = new LinearLayout(this);
            hdrTxt.setOrientation(LinearLayout.VERTICAL);
            TextView ht = new TextView(this);
            ht.setText(t("ARCHIVOS \u2014 /sdcard/PP4DAndroid/", "FILES \u2014 /sdcard/PP4DAndroid/"));
            ht.setTextColor(theme.ivory);
            ht.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            ht.setTypeface(PersonaTheme.fontExtraBold(this));
            hdrTxt.addView(ht);
            TextView hs = new TextView(this);
            hs.setText(dc.allReady
                ? t("Todos los archivos obligatorios verificados (PCSE00764 " + (dc.isV101 ? "v1.01" : "v1.00") + " descifrado + FW 3.74).",
                    "All required files verified (decrypted PCSE00764 " + (dc.isV101 ? "v1.01" : "v1.00") + " + FW 3.74).")
                : (dc.hasAnyWarn
                    ? t("Algunos archivos est\u00E1n cifrados o son de una versi\u00F3n incompatible. Pulsa VERIFICAR.",
                        "Some files are encrypted or an incompatible version. Tap VERIFY.")
                    : t("Faltan archivos obligatorios o permiso de almacenamiento.",
                        "Missing required files or storage permission.")));
            hs.setTextColor(theme.textMuted);
            hs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
            hs.setTypeface(PersonaTheme.fontRegular(this));
            hdrTxt.addView(hs);
            hdr.addView(hdrTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView verifyBtn = theme.actionButton(this, t("VERIFICAR", "VERIFY"), true);
            verifyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
            verifyBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
            verifyBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                showDeepVerifyModal();
            });
            hdr.addView(verifyBtn);

            TextView impFolderBtn = theme.actionButton(this, t("IMPORTAR CARPETA", "IMPORT FOLDER"), false);
            impFolderBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
            impFolderBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
            impFolderBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                startFolderPicker();
            });
            addBtnWithMargin(hdr, impFolderBtn, dp(6));

            TextView wizBtn = theme.actionButton(this, t("ASISTENTE", "WIZARD"), false);
            wizBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
            wizBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
            wizBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                if (wizardOverlay != null) wizardOverlay.openAtFirstMissing();
            });
            addBtnWithMargin(hdr, wizBtn, dp(6));
            detail.addView(hdr);

            if (!dc.misplacedNotes.isEmpty()) {
                LinearLayout warn = new LinearLayout(this);
                warn.setOrientation(LinearLayout.VERTICAL);
                warn.setBackground(theme.topAccentBorderBox(this, Color.parseColor("#281D0A"), theme.warn, theme.warn, 2.5f));
                warn.setPadding(dp(12), dp(8), dp(12), dp(8));
                TextView wt = new TextView(this);
                wt.setText(t("ARCHIVOS MAL UBICADOS DETECTADOS", "MISPLACED FILES DETECTED"));
                wt.setTextColor(theme.warn);
                wt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                wt.setTypeface(PersonaTheme.fontBold(this));
                warn.addView(wt);
                for (String n : dc.misplacedNotes) warn.addView(noteText("\u2022 " + n));
                detail.addView(warn, topMarginLp(8));
            }

            if (dc.hasAnyWarn) {
                LinearLayout warn = new LinearLayout(this);
                warn.setOrientation(LinearLayout.VERTICAL);
                warn.setBackground(theme.topAccentBorderBox(this, Color.parseColor("#2B1A0A"), theme.warn, theme.warn, 2.5f));
                warn.setPadding(dp(12), dp(8), dp(12), dp(8));
                TextView wt = new TextView(this);
                wt.setText(t("ARCHIVOS CIFRADOS O VERSI\u00D3N INCOMPATIBLE", "ENCRYPTED FILES OR INCOMPATIBLE VERSION"));
                wt.setTextColor(theme.warn);
                wt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                wt.setTypeface(PersonaTheme.fontBold(this));
                warn.addView(wt);
                if (dc.hasEncryptedHint) {
                    warn.addView(noteText(t(
                        "\u2022 Se detect\u00F3 un dump cifrado (NoNpDrm/PFS o SELF retail). Vita3K deja .cpk/.trp/DLCs en claro, pero eboot.bin y .suprx deben ser ELF/FSELF descifrados (ej. VitaShell \u2192 Open decrypted).",
                        "\u2022 Encrypted dump detected (NoNpDrm/PFS or retail SELF). Vita3K leaves .cpk/.trp/DLCs decrypted, but eboot.bin and .suprx must be plaintext ELF/FSELF (e.g. VitaShell \u2192 Open decrypted).")));
                }
                if (dc.hasWrongEbootVersion) {
                    warn.addView(noteText(t(
                        "\u2022 Se detect\u00F3 una versi\u00F3n/regi\u00F3n no soportada. Usa PCSE00764 US v1.00 o v1.01 (otras regiones/versiones en investigaci\u00F3n).",
                        "\u2022 Unsupported version/region detected. Use PCSE00764 US v1.00 or v1.01 (other regions/versions under investigation).")));
                }
                TextView detBtn = theme.actionButton(this, t("VER DETALLE", "VIEW DETAILS"), false);
                detBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
                detBtn.setPadding(dp(9), dp(5), dp(9), dp(5));
                detBtn.setOnClickListener(v -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                    showDeepVerifyModal();
                });
                warn.addView(detBtn, topMarginLp(6));
                detail.addView(warn, topMarginLp(8));
            }

            LinearLayout reqCard = filesCard(dc.allReady ? theme.ok : theme.warn);
            reqCard.addView(theme.sectionHeader(this, t("ARCHIVOS OBLIGATORIOS", "REQUIRED FILES")));
            reqCard.addView(fileStatusRow(t("Permiso almacenamiento", "Storage permission"), IniStore.BASE_DIR,
                dc.hasStoragePerm ? "OK" : t("FALTA", "MISS"), dc.hasStoragePerm ? theme.ok : theme.err,
                dc.hasStoragePerm ? null : () -> requestStoragePermission(), t("PERMITIR", "GRANT")));
            reqCard.addView(fileStatusRow("eboot.bin",
                (dc.usesPatchDir ? "patch/PCSE00764/eboot.bin" : "PCSE00764/eboot.bin")
                    + " \u00B7 " + (dc.hasEboot ? (DumpChecker.fmtBytes(dc.ebootBytes) + (dc.isV101 ? " (v1.01)" : " (v1.00)")) : "~4.6 MB"),
                fileTag(dc.ebootStatus), fileColor(dc.ebootStatus),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_EBOOT), t("IMP", "IMP")));
            reqCard.addView(fileStatusRow("data.cpk", "PCSE00764/data/data.cpk \u00B7 " + (dc.hasCpk ? DumpChecker.fmtBytes(dc.cpkBytes) : "~1.69 GB"),
                fileTag(dc.cpkStatus), fileColor(dc.cpkStatus),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_CPK), t("IMP", "IMP")));
            if (dc.isV101 || dc.hasPatchCpk) {
                reqCard.addView(fileStatusRow("patch.cpk",
                    (dc.usesPatchDir ? "patch/PCSE00764/data/patch.cpk" : "PCSE00764/data/patch.cpk")
                        + " \u00B7 " + (dc.hasPatchCpk ? DumpChecker.fmtBytes(dc.patchCpkBytes) : "~481 MB (v1.01)"),
                    fileTag(dc.patchCpkStatus), fileColor(dc.patchCpkStatus),
                    () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_PATCH_CPK), t("IMP", "IMP")));
            }
            reqCard.addView(fileStatusRow("vita.cpk", "PCSE00764/data/vita.cpk \u00B7 " + (dc.hasVitaCpk ? DumpChecker.fmtBytes(dc.vitaCpkBytes) : "~1.42 GB"),
                fileTag(dc.vitaCpkStatus), fileColor(dc.vitaCpkStatus),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_VITA_CPK), t("IMP", "IMP")));
            reqCard.addView(fileStatusRow("param.sfo", "PCSE00764/sce_sys/param.sfo \u00B7 " + (dc.hasParamSfo ? DumpChecker.fmtBytes(dc.paramSfoBytes) : "~1.3 KB"),
                fileTag(dc.paramSfoStatus), fileColor(dc.paramSfoStatus),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_PARAM_SFO), t("IMP", "IMP")));
            reqCard.addView(fileStatusRow("libc.suprx", "PCSE00764/sce_module/libc.suprx \u00B7 " + (dc.hasLibc ? DumpChecker.fmtBytes(dc.libcBytes) : "~395 KB"),
                fileTag(dc.libcStatus), fileColor(dc.libcStatus),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_LIBC), t("IMP", "IMP")));
            reqCard.addView(fileStatusRow("libfios2.suprx", "PCSE00764/sce_module/libfios2.suprx \u00B7 " + (dc.hasLibfios2 ? DumpChecker.fmtBytes(dc.libfios2Bytes) : "~235 KB"),
                fileTag(dc.libfios2Status), fileColor(dc.libfios2Status),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_LIBFIOS2), t("IMP", "IMP")));
            reqCard.addView(fileStatusRow("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/ \u00B7 " + (dc.hasTrophyTrp ? DumpChecker.fmtBytes(dc.trophyTrpBytes) : "~3.3 MB"),
                fileTag(dc.trophyTrpStatus), fileColor(dc.trophyTrpStatus),
                null, null));
            reqCard.addView(fileStatusRow("libgxm_es4.suprx.elf", "fw374/ \u00B7 " + (dc.hasGxm ? DumpChecker.fmtBytes(dc.gxmBytes) : "~149 KB"),
                fileTag(dc.gxmStatus), fileColor(dc.gxmStatus),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_GXM), t("IMP", "IMP")));
            reqCard.addView(fileStatusRow("libgpu_es4.suprx.elf", "fw374/ \u00B7 " + (dc.hasGpu ? DumpChecker.fmtBytes(dc.gpuBytes) : "~11 KB"),
                fileTag(dc.gpuStatus), fileColor(dc.gpuStatus),
                () -> startImportPicker(SetupWizardOverlay.REQ_IMPORT_GPU), t("IMP", "IMP")));
            TextView pupBtn = theme.actionButton(this,
                t("EXTRAER DESDE PSVUPDAT.PUP (AUTO)", "EXTRACT FROM PSVUPDAT.PUP (AUTO)"),
                !(dc.gxmStatus == DumpChecker.IntegrityItem.STATUS_OK && dc.gpuStatus == DumpChecker.IntegrityItem.STATUS_OK));
            pupBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            pupBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
            pupBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                startImportPicker(SetupWizardOverlay.REQ_IMPORT_PUP);
            });
            reqCard.addView(pupBtn, topMarginLp(8));
            reqCard.addView(fileStatusRow("DLCs (addcont)",
                "addcont/PCSE00764/ \u00B7 " + dc.dlcCount + (dc.isV101 ? " DLCs (v1.01)" : " DLCs (v1.00: max 25)"),
                dc.dlcCount > 0 ? "OK" : "OPC", dc.dlcCount > 0 ? theme.ok : theme.accent2,
                null, null));
            reqCard.addView(noteText(t(
                "Firmware compatible: FW 3.74 oficial (recomendada). Acepta PSVUPDAT.PUP / PSP2UPDAT.PUP retail 3.60\u20133.74.",
                "Compatible firmware: Official FW 3.74 (recommended). Accepts retail PSVUPDAT.PUP / PSP2UPDAT.PUP 3.60\u20133.74.")));
            detail.addView(reqCard, topMarginLp(8));

            LinearLayout dirRow = new LinearLayout(this);
            dirRow.setOrientation(LinearLayout.HORIZONTAL);
            dirRow.setBaselineAligned(false);
            LinearLayout shCard = filesCard(theme.accent2);
            shCard.addView(theme.sectionHeader(this, t("CACH\u00C9 DE SHADERS", "SHADER CACHE")));
            shCard.addView(infoLine("recipes.txt", dc.recipeLines + " " + t("recetas", "recipes")));
            shCard.addView(infoLine(t("Tama\u00F1o", "Size"), dc.shaderCacheFiles + " (" + DumpChecker.fmtBytes(dc.shaderCacheBytes) + ")"));
            TextView clrBtn = theme.actionButton(this, t("LIMPIAR SHADERS", "CLEAR SHADERS"), false);
            clrBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            clrBtn.setPadding(dp(9), dp(6), dp(9), dp(6));
            clrBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                int n = DumpChecker.clearShaderCache();
                Toast.makeText(this, t("Borrados: ", "Deleted: ") + n, Toast.LENGTH_SHORT).show();
                populateFilesDetail();
            });
            shCard.addView(clrBtn, topMarginLp(6));
            dirRow.addView(shCard, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout dirCard = filesCard(theme.border);
            dirCard.addView(theme.sectionHeader(this, t("CARPETAS", "FOLDERS")));
            dirCard.addView(infoLine("Juego / FW", "PCSE00764/  \u00B7  fw374/"));
            dirCard.addView(infoLine("Saves / Mods", "save/  \u00B7  mods/  \u00B7  cache/"));
            TextView mkDirBtn = theme.actionButton(this, t("CREAR FALTANTES", "CREATE MISSING"), false);
            mkDirBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            mkDirBtn.setPadding(dp(9), dp(6), dp(9), dp(6));
            mkDirBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                DumpChecker.ensureFolderTree();
                Toast.makeText(this, t("Carpetas verificadas", "Folders verified"), Toast.LENGTH_SHORT).show();
                populateFilesDetail();
            });
            dirCard.addView(mkDirBtn, topMarginLp(6));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            dlp.leftMargin = dp(8);
            dirRow.addView(dirCard, dlp);
            detail.addView(dirRow, topMarginLp(8));
        } else if (filesCat == 1) {
            LinearLayout hdr = new LinearLayout(this);
            hdr.setOrientation(LinearLayout.VERTICAL);
            hdr.setBackground(theme.topAccentBox(this, theme.panel, theme.accent));
            hdr.setPadding(dp(12), dp(10), dp(12), dp(10));

            TextView ht = new TextView(this);
            ht.setText(t("GESTOR DE MODS (.ZIP) \u2014 PRIORIDAD FIFO", "MOD MANAGER (.ZIP) \u2014 PRIORITY ORDER"));
            ht.setTextColor(theme.ivory);
            ht.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
            ht.setTypeface(PersonaTheme.fontExtraBold(this));
            hdr.addView(ht);

            modsCountTv = new TextView(this);
            modsCountTv.setText(t("Escaneando /sdcard/PP4DAndroid/mods/...", "Scanning /sdcard/PP4DAndroid/mods/..."));
            modsCountTv.setTextColor(theme.textMuted);
            modsCountTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
            modsCountTv.setTypeface(PersonaTheme.fontRegular(this));
            modsCountTv.setPadding(0, dp(2), 0, dp(8));
            hdr.addView(modsCountTv);

            LinearLayout mBtns = new LinearLayout(this);
            mBtns.setOrientation(LinearLayout.HORIZONTAL);
            TextView impModBtn = theme.actionButton(this, t("+ IMPORTAR MOD (.ZIP)", "+ IMPORT MOD (.ZIP)"), true);
            impModBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            impModBtn.setPadding(dp(11), dp(7), dp(11), dp(7));
            impModBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                startImportPicker(REQ_IMPORT_MOD_ZIP);
            });
            mBtns.addView(impModBtn);

            TextView refModBtn = theme.actionButton(this, t("REFRESCAR", "REFRESH"), false);
            refModBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            refModBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
            refModBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                refreshModsCardInPlace();
            });
            addBtnWithMargin(mBtns, refModBtn, dp(6));

            TextView clrCacheBtn = theme.actionButton(this, t("LIMPIAR CACH\u00C9", "CLEAR CACHE"), false);
            clrCacheBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            clrCacheBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
            clrCacheBtn.setOnClickListener(v -> {
                ModManager.clearCache();
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                Toast.makeText(this, t("Cach\u00E9 de mods limpiada", "Mod cache cleared"), Toast.LENGTH_SHORT).show();
                refreshModsCardInPlace();
            });
            addBtnWithMargin(mBtns, clrCacheBtn, dp(6));
            hdr.addView(mBtns);
            detail.addView(hdr);

            modsListCol = new LinearLayout(this);
            modsListCol.setOrientation(LinearLayout.VERTICAL);
            detail.addView(modsListCol, topMarginLp(8));
            refreshModsCardInPlace();
        } else {
            LinearLayout saveCard = filesCard(theme.ok);
            saveCard.addView(theme.sectionHeader(this, t("PARTIDAS Y BACKUPS", "SAVES & BACKUPS")));
            saveCard.addView(infoLine(t("Saves locales", "Local saves"), dc.saveFiles + " (" + DumpChecker.fmtBytes(dc.saveBytes) + ")"));
            saveCard.addView(infoLine("Backups .zip", String.valueOf(dc.backupCount)));
            LinearLayout sBtns = new LinearLayout(this);
            sBtns.setOrientation(LinearLayout.HORIZONTAL);
            TextView bkBtn = theme.actionButton(this, t("CREAR BACKUP", "CREATE BACKUP"), true);
            bkBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            bkBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
            bkBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                String out = DumpChecker.backupSavesZip();
                Toast.makeText(this, out != null ? ("OK: " + out) : t("Sin saves / error", "No saves / error"),
                    Toast.LENGTH_LONG).show();
                populateFilesDetail();
            });
            sBtns.addView(bkBtn);
            TextView rsBtn = theme.actionButton(this, t("RESTAURAR", "RESTORE"), false);
            rsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            rsBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
            rsBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                showRestoreBackupModal();
            });
            addBtnWithMargin(sBtns, rsBtn, dp(6));
            saveCard.addView(sBtns, topMarginLp(6));
            detail.addView(saveCard);

            LinearLayout logCard = filesCard(dc.crashLogBytes > 0L ? theme.err : theme.accent);
            logCard.addView(theme.sectionHeader(this, t("DIAGN\u00D3STICO Y LOGS", "DIAGNOSTICS & LOGS")));
            logCard.addView(noteText("pp4d_perf.log: " + DumpChecker.fmtBytes(dc.perfLogBytes)
                + "  \u00B7  pp4d_perf.prev.log: " + DumpChecker.fmtBytes(dc.perfLogPrevBytes)
                + "  \u00B7  crash: " + DumpChecker.fmtBytes(dc.crashLogBytes)));
            if (lastPerfLog.isEmpty()) lastPerfLog = DumpChecker.readPerfLogTail(60);
            final TextView logTv = new TextView(this);
            logTv.setText(lastPerfLog);
            logTv.setTextColor(theme.textMuted);
            logTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.6f);
            logTv.setTypeface(Typeface.MONOSPACE);
            logTv.setBackground(theme.box(theme.bg, theme.border, Math.max(1, dp(1))));
            logTv.setPadding(dp(7), dp(6), dp(7), dp(6));
            logTv.setMaxLines(20);

            LinearLayout lBtns = new LinearLayout(this);
            lBtns.setOrientation(LinearLayout.HORIZONTAL);
            TextView loadCur = theme.actionButton(this, t("LOG ACTUAL", "CURRENT LOG"), false);
            loadCur.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
            loadCur.setPadding(dp(8), dp(6), dp(8), dp(6));
            loadCur.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                lastPerfLog = DumpChecker.readPerfLogTail(140);
                logTv.setText(lastPerfLog);
            });
            lBtns.addView(loadCur);

            TextView loadPrev = theme.actionButton(this, "LOG .PREV", false);
            loadPrev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
            loadPrev.setPadding(dp(8), dp(6), dp(8), dp(6));
            loadPrev.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                lastPerfLog = DumpChecker.readPerfLogPrevTail(140);
                logTv.setText(lastPerfLog);
            });
            addBtnWithMargin(lBtns, loadPrev, dp(6));

            TextView loadDiag = theme.actionButton(this, "CRASH / DIAG", false);
            loadDiag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
            loadDiag.setPadding(dp(8), dp(6), dp(8), dp(6));
            loadDiag.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                String c = DumpChecker.readCrashLogTail(60);
                String d = DumpChecker.buildDiagnosticsReport(this, ini, es());
                lastPerfLog = c + "\n" + d;
                logTv.setText(lastPerfLog);
            });
            addBtnWithMargin(lBtns, loadDiag, dp(6));

            TextView expZip = theme.actionButton(this, t("EXPORTAR (.ZIP)", "EXPORT (.ZIP)"), false);
            expZip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
            expZip.setPadding(dp(8), dp(6), dp(8), dp(6));
            expZip.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                String out = DumpChecker.exportLogBundleZip(this);
                Toast.makeText(this, out != null ? ("OK: " + out) : t("Error exportando logs", "Failed exporting logs"),
                    Toast.LENGTH_LONG).show();
            });
            addBtnWithMargin(lBtns, expZip, dp(6));
            logCard.addView(lBtns, topMarginLp(5));
            logCard.addView(logTv, topMarginLp(6));
            detail.addView(logCard, topMarginLp(8));
        }
    }

    private void refreshModsCardInPlace() {
        if (modsListCol == null || modsCountTv == null) return;
        final LinearLayout targetCol = modsListCol;
        final TextView targetCount = modsCountTv;
        new Thread(() -> {
            final java.util.List<ModManager.ModInfo> mods = ModManager.listMods(ini);
            final long cacheBytes = ModManager.getCacheSizeBytes();
            final boolean isV101 = DumpChecker.inspect().isV101;
            runOnUiThread(() -> {
                if (modsListCol != targetCol || modsCountTv != targetCount) return;
                targetCol.removeAllViews();
                int active = 0;
                for (ModManager.ModInfo m : mods) if (m.enabled) active++;
                targetCount.setText(t(
                    "/sdcard/PP4DAndroid/mods/  \u00B7  " + active + "/" + mods.size() + " activos  \u00B7  Cach\u00E9: " + DumpChecker.fmtBytes(cacheBytes),
                    "/sdcard/PP4DAndroid/mods/  \u00B7  " + active + "/" + mods.size() + " enabled  \u00B7  Cache: " + DumpChecker.fmtBytes(cacheBytes)));
                if (mods.isEmpty()) {
                    LinearLayout empty = filesCard(theme.border);
                    empty.addView(noteText(t(
                        "No hay mods .zip instalados. Usa '+ IMPORTAR MOD (.ZIP)' para agregar traducciones, undub o texturas sin tocar data.cpk ni eboot.bin.",
                        "No .zip mods installed. Use '+ IMPORT MOD (.ZIP)' to add translations, undub, or textures without touching data.cpk or eboot.bin.")));
                    targetCol.addView(empty);
                    return;
                }
                for (final ModManager.ModInfo m : mods) {
                    LinearLayout card = filesCard(m.enabled ? theme.ok : theme.border);
                    LinearLayout topRow = new LinearLayout(this);
                    topRow.setOrientation(LinearLayout.HORIZONTAL);
                    topRow.setGravity(Gravity.CENTER_VERTICAL);

                    LinearLayout meta = new LinearLayout(this);
                    meta.setOrientation(LinearLayout.VERTICAL);
                    String titleStr = (m.enabled ? ("#" + (m.priorityIndex + 1) + "  ") : "")
                        + m.name + (m.version != null && !m.version.isEmpty() ? (" v" + m.version) : "");
                    TextView nt = new TextView(this);
                    nt.setText(titleStr);
                    nt.setTextColor(m.enabled ? theme.ivory : theme.text);
                    nt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
                    nt.setTypeface(PersonaTheme.fontExtraBold(this));
                    nt.setMaxLines(1);
                    nt.setEllipsize(TextUtils.TruncateAt.END);
                    meta.addView(nt);

                    StringBuilder badge = new StringBuilder();
                    badge.append(m.fileCount).append(t(" archivos", " files"));
                    if (m.hasPatchCpk) badge.append(" \u00B7 CPK");
                    if (m.hasStrings) badge.append(" \u00B7 eboot");
                    badge.append((m.fileCountV101 > 0 || m.supportsV101) ? " \u00B7 v1.00+v1.01" : " \u00B7 v1.00");
                    badge.append(" \u00B7 ").append(DumpChecker.fmtBytes(m.zipSizeBytes));
                    if (m.author != null && !m.author.isEmpty()) badge.append(" \u00B7 ").append(m.author);
                    TextView bt = new TextView(this);
                    bt.setText(badge.toString());
                    bt.setTextColor(m.enabled ? theme.accent2 : theme.textMuted);
                    bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
                    bt.setTypeface(PersonaTheme.fontBold(this));
                    meta.addView(bt);
                    topRow.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    if (m.enabled && active > 1) {
                        TextView upBtn = theme.actionButton(this, "\u2191", false);
                        upBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                        upBtn.setPadding(dp(8), dp(5), dp(8), dp(5));
                        upBtn.setEnabled(m.priorityIndex > 0);
                        upBtn.setAlpha(m.priorityIndex > 0 ? 1f : 0.35f);
                        upBtn.setOnClickListener(v -> {
                            if (ModManager.moveModPriority(ini, m.fileName, -1)) {
                                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                                refreshModsCardInPlace();
                            }
                        });
                        addBtnWithMargin(topRow, upBtn, dp(4));

                        TextView dnBtn = theme.actionButton(this, "\u2193", false);
                        dnBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                        dnBtn.setPadding(dp(8), dp(5), dp(8), dp(5));
                        dnBtn.setEnabled(m.priorityIndex < active - 1);
                        dnBtn.setAlpha(m.priorityIndex < active - 1 ? 1f : 0.35f);
                        dnBtn.setOnClickListener(v -> {
                            if (ModManager.moveModPriority(ini, m.fileName, 1)) {
                                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                                refreshModsCardInPlace();
                            }
                        });
                        addBtnWithMargin(topRow, dnBtn, dp(4));
                    }

                    TextView tog = theme.actionButton(this, m.enabled ? "ON" : "OFF", m.enabled);
                    tog.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.4f);
                    tog.setPadding(dp(11), dp(6), dp(11), dp(6));
                    tog.setOnClickListener(v -> {
                        boolean next = !m.enabled;
                        ModManager.setModEnabled(ini, m.fileName, next);
                        UiSfxPlayer.play(this, next ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
                        refreshModsCardInPlace();
                    });
                    addBtnWithMargin(topRow, tog, dp(6));

                    final boolean[] armDel = { false };
                    final TextView delBtn = theme.dangerButton(this, "\u2715", false);
                    delBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.4f);
                    delBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
                    delBtn.setOnClickListener(v -> {
                        if (!armDel[0]) {
                            armDel[0] = true;
                            delBtn.setText("?");
                            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.ALERT);
                            return;
                        }
                        ModManager.deleteMod(ini, m.fileName);
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
                        Toast.makeText(this, t("Eliminado: ", "Deleted: ") + m.fileName, Toast.LENGTH_SHORT).show();
                        refreshModsCardInPlace();
                    });
                    addBtnWithMargin(topRow, delBtn, dp(5));

                    card.addView(topRow);
                    if (m.description != null && !m.description.isEmpty()) {
                        TextView dt = new TextView(this);
                        dt.setText(m.description);
                        dt.setTextColor(theme.textMuted);
                        dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
                        dt.setTypeface(PersonaTheme.fontRegular(this));
                        dt.setMaxLines(2);
                        dt.setEllipsize(TextUtils.TruncateAt.END);
                        dt.setPadding(0, dp(4), 0, 0);
                        card.addView(dt);
                    }
                    if (isV101 && m.hasV101PatchConflict) {
                        TextView wt = new TextView(this);
                        wt.setText(t(
                            "Mod solo v1.00: archivos en conflicto con patch.cpk (v1.01) omitidos para evitar fallos UI.",
                            "v1.00-only mod: files conflicting with patch.cpk (v1.01) skipped to avoid UI glitches."));
                        wt.setTextColor(theme.warn);
                        wt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
                        wt.setTypeface(PersonaTheme.fontBold(this));
                        wt.setPadding(0, dp(4), 0, 0);
                        card.addView(wt);
                    }
                    targetCol.addView(card, topMarginLp(6));
                }
            });
        }).start();
    }

    private LinearLayout filesCard(int topColor) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(theme.topAccentBox(this, theme.panel, topColor));
        c.setPadding(dp(11), dp(8), dp(11), dp(10));
        return c;
    }

    private LinearLayout.LayoutParams topMarginLp(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        return lp;
    }

    private View fileStatusRow(String title, String sub, String badgeTxt, int badgeCol,
                               Runnable action, String actionLabel) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(4));

        TextView b = theme.badge(this, badgeTxt, theme.panelAlt, badgeCol, badgeCol);
        r.addView(b, new LinearLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(8);
        TextView k = new TextView(this);
        k.setText(title);
        k.setTextColor(theme.ivory);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        k.setTypeface(PersonaTheme.fontBold(this));
        k.setSingleLine(true);
        txt.addView(k);
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(theme.textMuted);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        s.setTypeface(Typeface.MONOSPACE);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        txt.addView(s);
        r.addView(txt, tlp);

        if (action != null && actionLabel != null) {
            TextView act = theme.actionButton(this, actionLabel, false);
            act.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
            act.setPadding(dp(8), dp(4), dp(8), dp(4));
            act.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                action.run();
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.leftMargin = dp(6);
            r.addView(act, alp);
        }
        return r;
    }

    private String fileTag(int status) {
        if (status == DumpChecker.IntegrityItem.STATUS_OK) return "OK";
        if (status == DumpChecker.IntegrityItem.STATUS_WARN) return "WARN";
        return t("FALTA", "MISS");
    }

    private int fileColor(int status) {
        if (status == DumpChecker.IntegrityItem.STATUS_OK) return theme.ok;
        if (status == DumpChecker.IntegrityItem.STATUS_WARN) return theme.warn;
        return theme.err;
    }

    private void showLaunchErrorModal(String errMsg) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.err, theme.err, 3f));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView title = new TextView(this);
        title.setText(t("EL JUEGO NO PUDO INICIAR", "GAME FAILED TO LAUNCH"));
        title.setTextColor(theme.err);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        TextView msgTv = new TextView(this);
        msgTv.setText(errMsg);
        msgTv.setTextColor(theme.ivory);
        msgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
        msgTv.setTypeface(Typeface.MONOSPACE);
        msgTv.setPadding(0, dp(8), 0, dp(6));
        card.addView(msgTv);

        card.addView(noteText(t(
            "Aseg\u00FArate de usar un dump DESCIFRADO (ELF/FSELF en claro: VitaShell Open decrypted; Vita3K deja .cpk/.trp en claro pero eboot.bin/.suprx cifrados) de PCSE00764 US v1.00 o v1.01 (+ patch.cpk si es v1.01). Para reportar un error exporta el .zip de logs en ARCHIVOS \u2192 SAVES Y LOGS.",
            "Make sure you use a DECRYPTED dump (plaintext ELF/FSELF: VitaShell Open decrypted; Vita3K leaves .cpk/.trp decrypted but eboot.bin/.suprx encrypted) of PCSE00764 US v1.00 or v1.01 (+ patch.cpk for v1.01). To report an issue export the logs .zip from FILES \u2192 SAVES & LOGS.")));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);
        TextView verifyBtn = theme.actionButton(this, t("VERIFICAR ARCHIVOS", "VERIFY FILES"), true);
        verifyBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            closeModal();
            showDeepVerifyModal();
        });
        btnRow.addView(verifyBtn);
        TextView close = theme.actionButton(this, t("CERRAR", "CLOSE"), false);
        close.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        addBtnWithMargin(btnRow, close, dp(8));
        card.addView(btnRow, topMarginLp(10));
        showModalCard(card, 500);
    }

    private void showDeepVerifyModal() {
        if (verifyOverlay != null) {
            verifyOverlay.open();
            return;
        }
        List<DumpChecker.IntegrityItem> items = DumpChecker.runDeepVerify(es());
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView title = new TextView(this);
        title.setText(t("VERIFICACI\u00D3N DE INTEGRIDAD (CABECERAS ELF/CPK/PSF)", "INTEGRITY CHECK (ELF/CPK/PSF HEADERS)"));
        title.setTextColor(theme.accent);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(6), 0, dp(6));
        for (DumpChecker.IntegrityItem it : items) {
            String tag;
            int col;
            if (it.status == DumpChecker.IntegrityItem.STATUS_OK) { tag = "OK"; col = theme.ok; }
            else if (it.status == DumpChecker.IntegrityItem.STATUS_WARN) { tag = "WARN"; col = theme.warn; }
            else { tag = t("FALTA", "MISS"); col = theme.err; }
            list.addView(fileStatusRow(it.name, it.relPath + " \u2014 " + it.detail, tag, col, null, null));
        }
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(210)));

        TextView close = theme.actionButton(this,
            t("CERRAR [" + GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto")) + "]",
              "CLOSE [" + GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto")) + "]"), true);
        close.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        card.addView(close, topMarginLp(8));
        showModalCard(card, 520);
    }

    private void showRestoreBackupModal() {
        final File[] bks = DumpChecker.listSaveBackups();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView title = new TextView(this);
        title.setText(t("RESTAURAR BACKUP DE PARTIDAS", "RESTORE SAVE BACKUP"));
        title.setTextColor(theme.accent);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        if (bks.length == 0) {
            card.addView(noteText(t("No hay backups save_*.zip en /sdcard/PP4DAndroid/backups/.", "No save_*.zip backups found in /sdcard/PP4DAndroid/backups/.")));
        } else {
            ScrollView sv = new ScrollView(this);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            for (final File bk : bks) {
                list.addView(fileStatusRow(bk.getName(),
                    fmt.format(new Date(bk.lastModified())) + " \u00B7 " + DumpChecker.fmtBytes(bk.length()),
                    "ZIP", theme.accent2,
                    () -> {
                        boolean ok = DumpChecker.restoreSaveBackup(bk);
                        Toast.makeText(this,
                            ok ? t("Backup restaurado", "Backup restored") : t("Error restaurando", "Restore failed"),
                            Toast.LENGTH_SHORT).show();
                        closeModal();
                        selectTab(TAB_FILES);
                    }, t("RESTAURAR", "RESTORE")));
            }
            sv.addView(list);
            card.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(170)));
        }

        TextView close = theme.actionButton(this, t("CERRAR", "CLOSE"), false);
        close.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        card.addView(close, topMarginLp(8));
        showModalCard(card, 480);
    }

    private void addBtnWithMargin(LinearLayout row, View v, int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = leftMargin;
        row.addView(v, lp);
    }

    private View checkRow(String label, boolean ok) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(4), 0, dp(4));
        TextView s = new TextView(this);
        s.setText(ok ? "[OK] " : "[!!] ");
        s.setTextColor(ok ? theme.ok : theme.warn);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        s.setTypeface(Typeface.MONOSPACE);
        r.addView(s);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(theme.text);
        tv.setTypeface(PersonaTheme.fontRegular(this));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        r.addView(tv);
        return r;
    }

    /* ---------------- PUP EXTRACTOR, WELCOME MODAL, GLOSSARY MODAL & TROPHIES TAB ---------------- */
    private void startPupExtraction(final Uri uri) {
        if (importInProgress) {
            Toast.makeText(this, t("Operaci\u00F3n en curso...", "Operation already running..."), Toast.LENGTH_SHORT).show();
            return;
        }
        importInProgress = true;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        TextView title = new TextView(this);
        title.setText(t("EXTRAYENDO M\u00D3DULOS DE FIRMWARE (PUP)", "EXTRACTING FIRMWARE MODULES (PUP)"));
        title.setTextColor(theme.accent);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        final ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(2);
        pb.setProgressTintList(ColorStateList.valueOf(theme.accent));
        card.addView(pb, topMarginLp(10));

        final TextView statusTv = new TextView(this);
        statusTv.setText(t("Copiando archivo PUP temporalmente...", "Staging PUP file temporarily..."));
        statusTv.setTextColor(theme.text);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        statusTv.setTypeface(Typeface.MONOSPACE);
        card.addView(statusTv, topMarginLp(6));
        showModalCard(card, 430);

        new Thread(() -> {
            File tmpPup = new File(getCacheDir(), "pp4d_import_pup.tmp");
            VitaPupExtractor.ExtractResult res = new VitaPupExtractor.ExtractResult();
            try (InputStream is = getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(tmpPup)) {
                if (is == null) throw new IllegalStateException("No se pudo abrir el archivo seleccionado");
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
                fos.getFD().sync();
                res = VitaPupExtractor.extract(
                    tmpPup,
                    new File(IniStore.BASE_DIR, "fw374"),
                    getCacheDir(),
                    (stage, pct) -> runOnUiThread(() -> {
                        pb.setProgress(pct);
                        statusTv.setText(pct + "% \u00B7 " + stage);
                    }));
            } catch (Throwable e) {
                res.ok = false;
                res.errorMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            } finally {
                if (tmpPup.exists()) tmpPup.delete();
            }
            final VitaPupExtractor.ExtractResult finalRes = res;
            runOnUiThread(() -> {
                importInProgress = false;
                closeModal();
                if (finalRes.ok) {
                    UiSfxPlayer.play(LauncherActivity.this, UiSfxPlayer.Sfx.TROPHY);
                    String msg = t("FW " + finalRes.fwVersion + " extra\u00EDdo OK (libgxm_es4 + libgpu_es4)",
                        "FW " + finalRes.fwVersion + " extracted OK (libgxm_es4 + libgpu_es4)");
                    if (!finalRes.warningMsg.isEmpty()) msg += "\n" + finalRes.warningMsg;
                    Toast.makeText(LauncherActivity.this, msg, Toast.LENGTH_LONG).show();
                } else {
                    UiSfxPlayer.play(LauncherActivity.this, UiSfxPlayer.Sfx.ALERT);
                    Toast.makeText(LauncherActivity.this,
                        t("Error extrayendo PUP: ", "PUP extract failed: ") + finalRes.errorMsg,
                        Toast.LENGTH_LONG).show();
                }
                boolean wasVerify = verifyOverlay != null && verifyOverlay.isOpen();
                boolean wasWiz = wizardOverlay != null && wizardOverlay.isOpen();
                int wizStep = wasWiz ? wizardOverlay.getStep() : 0;
                rebuildUiPreservingOverlays(wasVerify, wasWiz, wizStep);
            });
        }).start();
    }

    private void showQuickOnboardModal(final boolean manual) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(18), dp(12), dp(18), dp(12));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.pp4d_project_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        hdr.addView(logo, new LinearLayout.LayoutParams(dp(96), dp(50)));
        LinearLayout hTxt = new LinearLayout(this);
        hTxt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.leftMargin = dp(12);
        TextView title = new TextView(this);
        title.setText(t("AJUSTES R\u00C1PIDOS \u00B7 CONFIGURACI\u00D3N INICIAL", "QUICK SETUP \u00B7 INITIAL SETTINGS"));
        title.setTextColor(theme.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        hTxt.addView(title);
        TextView sub = new TextView(this);
        sub.setText(t("Configura idioma, tema, estilo, audio y mando antes de empezar.",
            "Pick language, theme, layout, audio and controls before starting."));
        sub.setTextColor(theme.textMuted);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        sub.setTypeface(PersonaTheme.fontRegular(this));
        hTxt.addView(sub);
        hdr.addView(hTxt, hlp);
        card.addView(hdr);
        card.addView(theme.dividerH(this));

        final ScrollView sv = new ScrollView(this);
        quickOnboardSv = sv;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(4), 0, dp(4));

        addChoiceRow(body, t("Idioma / Language", "Language"),
            t("AUTO detecta el idioma del dispositivo y aplica al instante.", "AUTO follows system locale and applies live."),
            new String[] { "AUTO", "ES", "EN" }, new String[] { "auto", "es", "en" }, "lang", "auto",
            () -> {
                quickOnboardScrollY = sv.getScrollY();
                buildUi();
                showQuickOnboardModal(manual);
            });
        addChoiceRow(body, t("Tema visual", "Theme"),
            t("Colores de la interfaz (aplica al instante).", "Interface color palette (applies live)."),
            new String[] { "MIDNIGHT", "VELVET", "MONO" }, new String[] { "midnight", "velvet", "mono" }, "theme", "midnight",
            () -> {
                quickOnboardScrollY = sv.getScrollY();
                theme = PersonaTheme.byId(ini.getStr("theme", "midnight"));
                buildUi();
                showQuickOnboardModal(manual);
            });
        addChoiceRow(body, t("Estilo de inicio", "Home Layout"),
            t("Estilo A: arte 16:9 enmarcado. Estilo B: fondo panor\u00E1mico (aplica al instante).", "Style A: framed 16:9 art. Style B: widescreen backdrop (applies live)."),
            new String[] { t("ESTILO A", "STYLE A"), t("ESTILO B", "STYLE B") }, new String[] { "split", "hero" }, "home_style", "split",
            () -> {
                quickOnboardScrollY = sv.getScrollY();
                buildUi();
                showQuickOnboardModal(manual);
            });
        addChoiceRow(body, t("M\u00FAsica de fondo (BGM)", "Menu Music (BGM)"),
            t("SNOWFLAKES - Narasaki Remix en bucle.", "Loop SNOWFLAKES - Narasaki Remix."),
            new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "bgm_enabled", "1",
            () -> MenuBgmPlayer.setEnabled(this, ini.getInt("bgm_enabled", 1) != 0));
        addChoiceRow(body, t("Sonidos de men\u00FA (SFX)", "UI Sound Effects (SFX)"),
            t("Sonidos t\u00E1ctiles en launcher y juego.", "Click SFX across launcher and game."),
            new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "ui_sfx", "1",
            () -> {
                boolean en = ini.getInt("ui_sfx", 1) != 0;
                UiSfxPlayer.setEnabled(this, en);
                if (en) UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TOGGLE_ON);
            });
        addChoiceRow(body, t("Control t\u00E1ctil inicial", "Default Touch Mode"),
            t("DUAL cambia autom\u00E1ticamente al anillo 960\u00D7544 en canciones.", "DUAL auto-switches to the 960\u00D7544 ring during songs."),
            new String[] { "CLASSIC", "DUAL", "RING" }, new String[] { "0", "1", "2" }, "pad_mode", "1", null);
        sv.addView(body);
        card.addView(sv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint = new TextView(this);
        hint.setText(t("v" + getAppVersion() + " \u00B7 FW 3.74 recomendada \u00B7 /sdcard/PP4DAndroid/",
            "v" + getAppVersion() + " \u00B7 FW 3.74 recommended \u00B7 /sdcard/PP4DAndroid/"));
        hint.setTextColor(theme.textMuted);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        hint.setTypeface(Typeface.MONOSPACE);
        foot.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView applyBtn = theme.actionButton(this, t("APLICAR Y CONTINUAR", "APPLY & CONTINUE"), true);
        applyBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            quickOnboardScrollY = 0;
            ini.putInt("quick_onboard_ver", 1);
            ini.save();
            theme = PersonaTheme.byId(ini.getStr("theme", "midnight"));
            closeModal();
            buildUi();
            if (!manual && ini.getInt("quick_welcome_ver", 0) < 1) {
                uiHandler.post(() -> showWelcomeIntroModal(false));
            } else if (!manual) {
                uiHandler.post(this::maybeShowNotificationOptInModal);
            }
        });
        foot.addView(applyBtn);
        card.addView(foot, topMarginLp(8));
        showModalCard(card, 640);
        if (quickOnboardScrollY > 0) {
            final int sy = quickOnboardScrollY;
            sv.post(() -> sv.scrollTo(0, sy));
        }
    }

    private void showWelcomeIntroModal(final boolean manual) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(18), dp(12), dp(18), dp(12));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.pp4d_project_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        hdr.addView(logo, new LinearLayout.LayoutParams(dp(100), dp(52)));

        LinearLayout hTxt = new LinearLayout(this);
        hTxt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.leftMargin = dp(12);

        LinearLayout tRow = new LinearLayout(this);
        tRow.setOrientation(LinearLayout.HORIZONTAL);
        tRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(t("BIENVENIDO A PP4DAndroid", "WELCOME TO PP4DAndroid"));
        title.setTextColor(theme.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trLp.rightMargin = dp(8);
        tRow.addView(title, trLp);
        tRow.addView(theme.badge(this, "v" + getAppVersion(), theme.accent, theme.accentText, theme.accent));
        hTxt.addView(tRow);

        TextView sub = new TextView(this);
        sub.setText(t("Por xGowther2102 \u00B7 Port nativo ARM64 / Vulkan",
            "By xGowther2102 \u00B7 Native ARM64 / Vulkan Port"));
        sub.setTextColor(theme.accent2);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
        sub.setTypeface(PersonaTheme.fontBold(this));
        sub.setPadding(0, dp(2), 0, 0);
        hTxt.addView(sub);
        hdr.addView(hTxt, hlp);
        card.addView(hdr);

        View div = theme.dividerH(this);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dLp.topMargin = dp(8);
        dLp.bottomMargin = dp(8);
        card.addView(div, dLp);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout sumCard = filesCard(theme.accent);
        TextView sumTxt = new TextView(this);
        sumTxt.setText(t(
            "Adaptaci\u00F3n nativa de Persona 4: Dancing All Night (PCSE00764) para Android \u2014 port nativo recompilado a ARM64, Vulkan directo y video H.264 por hardware.\n"
                + "\u2022 Incluye control t\u00E1ctil Dual Ring 960\u00D7544 exacto y soporte completo de mandos con remapeo.\n"
                + "\u2022 Extractor autom\u00E1tico de PSVUPDAT.PUP (FW 3.74 recomendada) y 40 logros nativos desde TROPHY.TRP.",
            "Standalone native ARM64 recomp port of Persona 4: Dancing All Night (PCSE00764) for Android featuring native Vulkan and hardware H.264 FMVs.\n"
                + "\u2022 Includes exact 960\u00D7544 Dual Ring touch controls and full gamepad support with remapping.\n"
                + "\u2022 Built-in PSVUPDAT.PUP extractor (FW 3.74 recommended) and 40 native TROPHY.TRP trophies."));
        sumTxt.setTextColor(theme.text);
        sumTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.0f);
        sumTxt.setTypeface(PersonaTheme.fontRegular(this));
        sumTxt.setLineSpacing(dp(1), 1.10f);
        sumCard.addView(sumTxt);

        TextView prio = new TextView(this);
        prio.setText(t(
            "PRIORIDAD PRINCIPAL: mejorar la estabilidad, compatibilidad y rendimiento del juego est\u00E1 siempre por encima de cualquier cambio visual del launcher.",
            "CORE PRIORITY: in-game stability, compatibility and performance always come before visual launcher changes."));
        prio.setTextColor(theme.ivory);
        prio.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        prio.setTypeface(PersonaTheme.fontBold(this));
        prio.setBackground(theme.topAccentBorderBox(this, theme.panelAlt, theme.border, theme.accent2, 2f));
        prio.setPadding(dp(9), dp(6), dp(9), dp(6));
        sumCard.addView(prio, topMarginLp(7));
        body.addView(sumCard);

        TextView donHdr = theme.sectionHeader(this, t("APOYAR EL PROYECTO (OPCIONAL)", "SUPPORT THE PROJECT (OPTIONAL)"));
        body.addView(donHdr);

        LinearLayout donRow = new LinearLayout(this);
        donRow.setOrientation(LinearLayout.HORIZONTAL);
        donRow.addView(makeDonationBrandCard(
            0xEB2A1417, 0xFFFF5E5B, "Ko-fi",
            t("DONACI\u00D3N VOLUNTARIA", "VOLUNTARY TIP"),
            "ko-fi.com/xGowther2102", "https://ko-fi.com/xGowther2102"),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ppLp.leftMargin = dp(8);
        donRow.addView(makeDonationBrandCard(
            0xEB102238, 0xFF009CDE, "PayPal",
            t("DONACI\u00D3N DIRECTA", "DIRECT DONATION"),
            "paypal.me/xGowther2102", "https://paypal.me/xGowther2102"), ppLp);
        body.addView(donRow);

        TextView donNote = noteText(t(
            "PP4DAndroid es 100% gratuito y sin fines de lucro; cualquier donaci\u00F3n es completamente voluntaria.",
            "PP4DAndroid is 100% free and non-profit; any donation is completely voluntary."));
        donNote.setPadding(0, dp(5), 0, dp(2));
        body.addView(donNote);

        sv.addView(body);
        card.addView(sv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint = new TextView(this);
        hint.setText(t("Gracias por probar PP4DAndroid \u00B7 Puedes reabrir esto en AJUSTES \u2192 SISTEMA.",
            "Thanks for trying PP4DAndroid \u00B7 Reopen anytime in SETTINGS \u2192 SYSTEM."));
        hint.setTextColor(theme.textMuted);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        hint.setTypeface(PersonaTheme.fontRegular(this));
        foot.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView startBtn = theme.actionButton(this, t("\u00A1EMPEZAR!", "GET STARTED!"), true);
        startBtn.setPadding(dp(18), dp(8), dp(18), dp(8));
        startBtn.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            ini.putInt("quick_welcome_ver", 1);
            ini.save();
            closeModal();
            if (!manual) uiHandler.post(this::maybeShowNotificationOptInModal);
        });
        foot.addView(startBtn);
        card.addView(foot, topMarginLp(8));
        showModalCard(card, 640);
    }

    private void showGlossaryModal(final int initialCat) {
        final int[] cur = { initialCat };
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        final TextView title = new TextView(this);
        title.setText(GraphicsGlossary.categoryTitle(initialCat, es()));
        title.setTextColor(theme.accent);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        String[] fNames = { t("TODOS", "ALL"), t("GR\u00C1FICOS", "GFX"), "PERF", t("MANDO", "PAD"), "AUDIO", t("TRUCOS/MODS", "CHEATS/MODS") };
        final TextView[] fChips = new TextView[6];
        final LinearLayout listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);

        final Runnable paintModal = () -> {
            title.setText(GraphicsGlossary.categoryTitle(cur[0], es()));
            for (int i = 0; i < 6; i++) {
                boolean sel = (cur[0] == i);
                fChips[i].setTextColor(sel ? theme.accentText : theme.textMuted);
                fChips[i].setBackground(theme.focusableButtonBg(this,
                    sel ? theme.accent : theme.panelAlt,
                    sel ? theme.accent : theme.border, theme.accent2, 2f));
            }
            listCol.removeAllViews();
            GraphicsGlossary.populate(this, listCol, theme, es(), cur[0]);
        };
        for (int i = 0; i < 6; i++) {
            final int fi = i;
            TextView ch = new TextView(this);
            ch.setText(fNames[i]);
            ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
            ch.setTypeface(PersonaTheme.fontBold(this));
            ch.setPadding(dp(8), dp(5), dp(8), dp(5));
            ch.setClickable(true);
            ch.setFocusable(true);
            ch.setOnClickListener(v -> {
                if (cur[0] != fi) {
                    cur[0] = fi;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    paintModal.run();
                    animateSubPaneEnter(listCol);
                }
            });
            fChips[i] = ch;
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) flp.leftMargin = dp(4);
            filters.addView(ch, flp);
        }
        card.addView(filters, topMarginLp(6));

        ScrollView sv = new ScrollView(this);
        sv.addView(listCol);
        card.addView(sv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
        paintModal.run();

        TextView close = theme.actionButton(this, t("CERRAR", "CLOSE"), true);
        close.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        card.addView(close, topMarginLp(8));
        showModalCard(card, 560);
    }

    /* ---------------- TAB 3: LOGROS (40 real TROPHY.TRP trophies + preview banner) ---------------- */
    private View buildTrophiesTab() {
        if (trophyPack == null || !trophyPack.loaded) {
            trophyPack = TrophyPackReader.load(new File(IniStore.BASE_DIR));
            trophyIconCache.clear();
            trophyGameIcon = null;
            if (trophyPack.trpFile != null) {
                byte[] gPng = TrophyPackReader.readGameIconPng(trophyPack.trpFile);
                if (gPng != null && gPng.length > 0) {
                    trophyGameIcon = BitmapFactory.decodeByteArray(gPng, 0, gPng.length);
                }
            }
        }
        ScrollView sv = new ScrollView(this);
        trophyScrollView = sv;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        /* Summary Hero Card */
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.border, theme.accent, 3f));
        hero.setPadding(dp(12), dp(10), dp(12), dp(10));

        ImageView gIv = new ImageView(this);
        if (trophyGameIcon != null) gIv.setImageBitmap(trophyGameIcon);
        else gIv.setImageResource(R.drawable.pp4d_project_logo);
        gIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        hero.addView(gIv, new LinearLayout.LayoutParams(dp(92), dp(54)));

        LinearLayout sumCol = new LinearLayout(this);
        sumCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = dp(12);

        TextView hTitle = new TextView(this);
        hTitle.setText(trophyPack.title + "  \u00B7  " + trophyPack.npCommId);
        hTitle.setTextColor(theme.ivory);
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
        hTitle.setTypeface(PersonaTheme.fontExtraBold(this));
        sumCol.addView(hTitle);

        int total = trophyPack.items.size();
        int pct = trophyPack.completionPct();
        TextView hStats = new TextView(this);
        hStats.setText(trophyPack.unlockedCount + " / " + total + "  (" + pct + "%)  \u00B7  "
            + "P " + trophyPack.platUnlocked + "/" + trophyPack.platTotal + "  "
            + "G " + trophyPack.goldUnlocked + "/" + trophyPack.goldTotal + "  "
            + "S " + trophyPack.silverUnlocked + "/" + trophyPack.silverTotal + "  "
            + "B " + trophyPack.bronzeUnlocked + "/" + trophyPack.bronzeTotal);
        hStats.setTextColor(theme.accent2);
        hStats.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        hStats.setTypeface(Typeface.MONOSPACE);
        hStats.setPadding(0, dp(2), 0, dp(4));
        sumCol.addView(hStats);

        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(pct);
        pb.setProgressTintList(ColorStateList.valueOf(theme.accent));
        sumCol.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
        hero.addView(sumCol, slp);

        TextView prevBtn = theme.actionButton(this, t("PROBAR AVISO", "TEST BANNER"), true);
        prevBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        prevBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
        prevBtn.setOnClickListener(v -> previewTrophyBannerInLauncher());
        addBtnWithMargin(hero, prevBtn, dp(10));
        root.addView(hero);

        /* Filter + Spoiler bar */
        LinearLayout fBar = new LinearLayout(this);
        fBar.setOrientation(LinearLayout.HORIZONTAL);
        fBar.setGravity(Gravity.CENTER_VERTICAL);
        String[] fNames = { t("TODOS", "ALL"), t("OBTENIDOS", "UNLOCKED"), t("PENDIENTES", "LOCKED"), t("PLATINO / ORO", "PLAT / GOLD") };
        for (int i = 0; i < 4; i++) {
            final int fi = i;
            TextView ch = new TextView(this);
            ch.setText(fNames[i]);
            ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            ch.setTypeface(PersonaTheme.fontBold(this));
            ch.setPadding(dp(10), dp(6), dp(10), dp(6));
            ch.setClickable(true);
            ch.setFocusable(true);
            ch.setOnClickListener(v -> {
                if (trophyFilter != fi) {
                    trophyFilter = fi;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    refreshTrophyListInPlace();
                    animateSubPaneEnter(trophyListCol);
                }
            });
            trophyFilterChips[i] = ch;
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) clp.leftMargin = dp(5);
            fBar.addView(ch, clp);
        }
        fBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        final TextView spBtn = new TextView(this);
        spBtn.setText(trophyShowHidden ? t("OCULTOS: VISIBLES", "HIDDEN: SHOWN") : t("OCULTOS: TAPADOS", "HIDDEN: MASKED"));
        spBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        spBtn.setTypeface(PersonaTheme.fontBold(this));
        spBtn.setTextColor(trophyShowHidden ? theme.accent : theme.textMuted);
        spBtn.setBackground(theme.focusableButtonBg(this, theme.panelAlt,
            trophyShowHidden ? theme.accent : theme.border, theme.accent2, 2f));
        spBtn.setPadding(dp(9), dp(6), dp(9), dp(6));
        spBtn.setClickable(true);
        spBtn.setFocusable(true);
        spBtn.setOnClickListener(v -> {
            trophyShowHidden = !trophyShowHidden;
            UiSfxPlayer.play(this, trophyShowHidden ? UiSfxPlayer.Sfx.TOGGLE_ON : UiSfxPlayer.Sfx.TOGGLE_OFF);
            spBtn.setText(trophyShowHidden ? t("OCULTOS: VISIBLES", "HIDDEN: SHOWN") : t("OCULTOS: TAPADOS", "HIDDEN: MASKED"));
            spBtn.setTextColor(trophyShowHidden ? theme.accent : theme.textMuted);
            spBtn.setBackground(theme.focusableButtonBg(this, theme.panelAlt,
                trophyShowHidden ? theme.accent : theme.border, theme.accent2, 2f));
            refreshTrophyListInPlace();
        });
        fBar.addView(spBtn);
        root.addView(fBar, topMarginLp(8));

        trophyListCol = new LinearLayout(this);
        trophyListCol.setOrientation(LinearLayout.VERTICAL);
        root.addView(trophyListCol, topMarginLp(6));
        refreshTrophyListInPlace();

        sv.addView(root);
        final int targetTy = trophyScrollY;
        if (targetTy > 0) sv.post(() -> sv.scrollTo(0, targetTy));
        return sv;
    }

    private void refreshTrophyListInPlace() {
        for (int i = 0; i < 4; i++) {
            TextView ch = trophyFilterChips[i];
            if (ch == null) continue;
            boolean sel = (trophyFilter == i);
            ch.setTextColor(sel ? theme.accentText : theme.textMuted);
            ch.setBackground(theme.focusableButtonBg(this,
                sel ? theme.accent : theme.panelAlt,
                sel ? theme.accent : theme.border, theme.accent2, 2f));
        }
        if (trophyListCol == null) return;
        trophyListCol.removeAllViews();
        if (trophyPack == null || !trophyPack.loaded) {
            trophyListCol.addView(noteText(t(
                "No se encontr\u00F3 PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP en /sdcard/PP4DAndroid/.",
                "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP not found under /sdcard/PP4DAndroid/.")));
            return;
        }
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        List<TrophyPackReader.TrophyItem> shown = new java.util.ArrayList<>();
        for (TrophyPackReader.TrophyItem it : trophyPack.items) {
            if (trophyFilter == 1 && !it.unlocked) continue;
            if (trophyFilter == 2 && it.unlocked) continue;
            if (trophyFilter == 3 && !"P".equals(it.grade) && !"G".equals(it.grade)) continue;
            shown.add(it);
        }
        if (shown.isEmpty()) {
            trophyListCol.addView(noteText(t("Sin logros en este filtro.", "No trophies match this filter.")));
            return;
        }
        for (int i = 0; i < shown.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBaselineAligned(false);
            row.addView(buildTrophyCard(shown.get(i), df),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            if (i + 1 < shown.size()) {
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                rlp.leftMargin = dp(8);
                row.addView(buildTrophyCard(shown.get(i + 1), df), rlp);
            } else {
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, 1, 1f);
                rlp.leftMargin = dp(8);
                row.addView(new View(this), rlp);
            }
            LinearLayout.LayoutParams rowLp = topMarginLp(6);
            trophyListCol.addView(row, rowLp);
        }
    }

    private View buildTrophyCard(TrophyPackReader.TrophyItem it, SimpleDateFormat df) {
        int col = Color.parseColor("#D98A4E");
        String gLbl = t("BRONCE", "BRONZE");
        if ("P".equals(it.grade)) { col = Color.parseColor("#80E8FF"); gLbl = t("PLATINO", "PLATINUM"); }
        else if ("G".equals(it.grade)) { col = Color.parseColor("#FFE01B"); gLbl = t("ORO", "GOLD"); }
        else if ("S".equals(it.grade)) { col = Color.parseColor("#D8DEE9"); gLbl = t("PLATA", "SILVER"); }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this,
            it.unlocked ? theme.panelAlt : theme.panel,
            it.unlocked ? col : theme.border,
            it.unlocked ? col : Color.parseColor("#3B3A48"), 2.5f));
        card.setPadding(dp(9), dp(8), dp(10), dp(8));

        ImageView iv = new ImageView(this);
        Bitmap bmp = decodeTrophyIcon(it.id);
        if (bmp != null) iv.setImageBitmap(bmp);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAlpha(it.unlocked ? 1f : 0.42f);
        card.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(9);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        boolean masked = it.hidden && !it.unlocked && !trophyShowHidden;
        TextView nameTv = new TextView(this);
        nameTv.setText(masked ? t("Trofeo oculto", "Hidden trophy") : it.name);
        nameTv.setTextColor(it.unlocked ? theme.ivory : theme.text);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f);
        nameTv.setTypeface(PersonaTheme.fontBold(this));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(theme.badge(this, gLbl, theme.bg, col, col));
        txt.addView(top);

        TextView descTv = new TextView(this);
        descTv.setText(masked
            ? t("Desbloquéalo jugando (o pulsa OCULTOS arriba).", "Unlock while playing (or toggle HIDDEN above).")
            : it.detail);
        descTv.setTextColor(theme.textMuted);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f);
        descTv.setTypeface(PersonaTheme.fontRegular(this));
        descTv.setMaxLines(2);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        descTv.setPadding(0, dp(2), 0, 0);
        txt.addView(descTv);

        if (it.unlocked && it.unlockedAtSec > 0) {
            TextView dt = new TextView(this);
            dt.setText("\u2713 " + df.format(new Date(it.unlockedAtSec * 1000L)));
            dt.setTextColor(theme.ok);
            dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
            dt.setTypeface(Typeface.MONOSPACE);
            txt.addView(dt);
        }
        card.addView(txt, tlp);
        return card;
    }

    private Bitmap decodeTrophyIcon(int id) {
        Bitmap cached = trophyIconCache.get(id);
        if (cached != null) return cached;
        if (trophyPack == null || trophyPack.trpFile == null) return null;
        byte[] png = TrophyPackReader.readIconPng(trophyPack.trpFile, id);
        if (png == null || png.length == 0) return null;
        Bitmap bmp = BitmapFactory.decodeByteArray(png, 0, png.length);
        if (bmp != null) trophyIconCache.put(id, bmp);
        return bmp;
    }

    private void previewTrophyBannerInLauncher() {
        if (outerRoot == null) return;
        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.TROPHY);
        if (toastPreviewView != null) outerRoot.removeView(toastPreviewView);
        toastPreviewView = new LinearLayout(this);
        toastPreviewView.setOrientation(LinearLayout.HORIZONTAL);
        toastPreviewView.setGravity(Gravity.CENTER_VERTICAL);
        int col = Color.parseColor("#80E8FF");
        toastPreviewView.setBackground(theme.topAccentBorderBox(this, Color.parseColor("#F0100E1B"), col, col, 3f));
        toastPreviewView.setPadding(dp(12), dp(8), dp(14), dp(8));
        Bitmap bmp = decodeTrophyIcon(0);
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(42), dp(42));
            ilp.rightMargin = dp(10);
            toastPreviewView.addView(iv, ilp);
        }
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView h = new TextView(this);
        h.setText(t("\u00A1TROFEO DESBLOQUEADO! \u00B7 PLATINO", "TROPHY UNLOCKED! \u00B7 PLATINUM"));
        h.setTextColor(col);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        h.setTypeface(PersonaTheme.fontExtraBold(this));
        txt.addView(h);
        TextView n = new TextView(this);
        n.setText(t("Dancing All Night (vista previa)", "Dancing All Night (preview)"));
        n.setTextColor(theme.ivory);
        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        n.setTypeface(PersonaTheme.fontBold(this));
        txt.addView(n);
        toastPreviewView.addView(txt);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        lp.topMargin = dp(56);
        lp.rightMargin = Math.max(dp(14), insetR);
        outerRoot.addView(toastPreviewView, lp);
        toastPreviewView.setAlpha(0f);
        toastPreviewView.setTranslationX(dp(40));
        toastPreviewView.animate().alpha(1f).translationX(0f).setDuration(240L).start();
        uiHandler.postDelayed(() -> {
            if (toastPreviewView != null && outerRoot != null) {
                final View v = toastPreviewView;
                v.animate().alpha(0f).translationX(dp(36)).setDuration(220L)
                    .withEndAction(() -> {
                        if (outerRoot != null) outerRoot.removeView(v);
                        if (toastPreviewView == v) toastPreviewView = null;
                    }).start();
            }
        }, 3200L);
    }

    /* ---------------- TAB 5: INFO (Full PDG3Android 8-section hub, zero flicker) ---------------- */
    private View buildInfoTab() {
        boolean hasUpd = (lastUpdateResult != null && lastUpdateResult.ok && lastUpdateResult.updateAvailable);
        String[] cats = {
            t("RESUMEN", "OVERVIEW"),
            "P4: DANCING",
            t("ACTUALIZACIONES", "UPDATES") + (hasUpd ? " \u25CF" : ""),
            t("ARQUITECTURA", "ARCHITECTURE"),
            t("DISPOSITIVO", "DEVICE"),
            t("CR\u00C9DITOS", "CREDITS"),
            t("LEGAL Y LICENCIA", "LEGAL & LICENSE"),
            t("GLOSARIO", "GLOSSARY")
        };
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);

        ScrollView railScroll = new ScrollView(this);
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackground(theme.box(theme.panel, theme.border, Math.max(1, dp(1))));
        rail.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (int i = 0; i < cats.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(cats[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            tv.setTypeface(PersonaTheme.fontBold(this));
            tv.setPadding(dp(10), dp(8), dp(8), dp(8));
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> {
                if (infoCat != idx) {
                    infoCat = idx;
                    infoScrollY = 0;
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                    updateInfoRailStyles();
                    populateInfoDetail();
                    animateSubPaneEnter(infoDetailCol);
                    if (infoScrollView != null) infoScrollView.scrollTo(0, 0);
                }
            });
            infoRailViews[i] = tv;
            rail.addView(tv);
        }
        updateInfoRailStyles();
        railScroll.addView(rail);
        root.addView(railScroll, new LinearLayout.LayoutParams(dp(160), ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView sv = new ScrollView(this);
        infoScrollView = sv;
        infoDetailCol = new LinearLayout(this);
        infoDetailCol.setOrientation(LinearLayout.VERTICAL);
        infoDetailCol.setBackground(theme.box(theme.panel, theme.border, Math.max(1, dp(1))));
        infoDetailCol.setPadding(dp(14), dp(10), dp(14), dp(14));
        populateInfoDetail();

        sv.addView(infoDetailCol);
        final int targetIy = infoScrollY;
        if (targetIy > 0) sv.post(() -> sv.scrollTo(0, targetIy));
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        svLp.leftMargin = dp(10);
        root.addView(sv, svLp);
        return root;
    }

    private void updateInfoRailStyles() {
        boolean hasUpd = (lastUpdateResult != null && lastUpdateResult.ok && lastUpdateResult.updateAvailable);
        for (int i = 0; i < infoRailViews.length; i++) {
            TextView tv = infoRailViews[i];
            if (tv == null) continue;
            if (i == 2) {
                tv.setText(t("ACTUALIZACIONES", "UPDATES") + (hasUpd ? " \u25CF" : ""));
            }
            boolean act = (i == infoCat);
            tv.setTextColor(act ? theme.accent : (i == 2 && hasUpd ? theme.warn : theme.textMuted));
            tv.setBackground(act ? theme.topAccentBorderBox(this, theme.panelAlt, theme.accent, theme.accent, 2f) : null);
        }
    }

    private void populateInfoDetail() {
        if (infoDetailCol == null) return;
        LinearLayout detail = infoDetailCol;
        detail.removeAllViews();
        final String ver = getAppVersion();
        boolean hasUpd = (lastUpdateResult != null && lastUpdateResult.ok && lastUpdateResult.updateAvailable);

        if (infoCat == 0) {
            /* 1. PDG3 Horizontal Identity Card + PRIORIDAD PRINCIPAL */
            DumpChecker dc = DumpChecker.inspect();
            LinearLayout idCard = new LinearLayout(this);
            idCard.setOrientation(LinearLayout.HORIZONTAL);
            idCard.setGravity(Gravity.CENTER_VERTICAL);
            idCard.setBackground(theme.topAccentBorderBox(this, theme.panelAlt, theme.border, theme.accent, 2.5f));
            idCard.setPadding(dp(12), dp(10), dp(12), dp(10));

            FrameLayout artBox = new FrameLayout(this);
            artBox.setBackground(theme.box(Color.parseColor("#0A0910"), theme.accent2, Math.max(1, dp(1))));
            artBox.setPadding(dp(6), dp(4), dp(6), dp(4));
            ImageView ivThumb = new ImageView(this);
            ivThumb.setImageResource(R.drawable.pp4d_project_logo);
            ivThumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
            artBox.addView(ivThumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(dp(156), dp(88));
            abLp.rightMargin = dp(12);
            idCard.addView(artBox, abLp);

            LinearLayout idRight = new LinearLayout(this);
            idRight.setOrientation(LinearLayout.VERTICAL);

            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView appT = new TextView(this);
            appT.setText("PP4DAndroid");
            appT.setTextColor(theme.ivory);
            appT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
            appT.setTypeface(PersonaTheme.fontExtraBold(this));
            LinearLayout.LayoutParams atLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            atLp.rightMargin = dp(8);
            titleRow.addView(appT, atLp);
            titleRow.addView(theme.badge(this, "v" + ver, theme.accent, theme.accentText, theme.accent));
            idRight.addView(titleRow);

            TextView authorTv = new TextView(this);
            authorTv.setText(t("Port Android por xGowther2102 \u00B7 PP4DAndroid",
                "Android port by xGowther2102 \u00B7 PP4DAndroid"));
            authorTv.setTextColor(theme.accent2);
            authorTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
            authorTv.setTypeface(PersonaTheme.fontBold(this));
            authorTv.setPadding(0, dp(2), 0, dp(4));
            idRight.addView(authorTv);

            TextView appDesc = new TextView(this);
            appDesc.setText(t(
                "Port nativo recompilado de Persona 4: Dancing All Night (PCSE00764) para Android (ARM64 + Vulkan nativo). Montaje directo desde /sdcard/PP4DAndroid/, controles Dual Ring 960\u00D7544 y compatibilidad con mandos externos.",
                "Standalone native ARM64 recomp port of Persona 4: Dancing All Night (PCSE00764) for Android with native Vulkan. Direct /sdcard/PP4DAndroid/ storage, exact 960\u00D7544 Dual Ring touch controls, and external gamepad support."));
            appDesc.setTextColor(theme.textMuted);
            appDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
            appDesc.setTypeface(PersonaTheme.fontRegular(this));
            appDesc.setLineSpacing(dp(1), 1.08f);
            idRight.addView(appDesc);

            TextView prioNote = new TextView(this);
            prioNote.setText(t(
                "PRIORIDAD PRINCIPAL: mejorar la estabilidad, compatibilidad y rendimiento del juego est\u00E1 siempre por encima de cualquier cambio visual del launcher.",
                "CORE PRIORITY: improving in-game stability, compatibility, and performance always comes before any visual launcher changes."));
            prioNote.setTextColor(theme.ivory);
            prioNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.0f);
            prioNote.setTypeface(PersonaTheme.fontBold(this));
            prioNote.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.border, theme.accent2, 2f));
            prioNote.setPadding(dp(9), dp(6), dp(9), dp(6));
            idRight.addView(prioNote, topMarginLp(7));

            idCard.addView(idRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            detail.addView(idCard);

            /* 2. Platforms / Store-style badges */
            detail.addView(theme.sectionHeader(this, t("DISPONIBLE EN / PLATAFORMAS", "AVAILABLE ON / PLATFORMS")));
            LinearLayout platRow = new LinearLayout(this);
            platRow.setOrientation(LinearLayout.HORIZONTAL);
            platRow.addView(makeStoreBadgeCard(
                Color.parseColor("#181C24"), Color.parseColor("#94A3B8"),
                t("REPOSITORIO", "SOURCE & RELEASES"), "GitHub \u00B7 PP4DAndroid",
                UpdateChecker.REPO_URL), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams obLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            obLp.leftMargin = dp(8);
            platRow.addView(makeStoreBadgeCard(
                Color.parseColor("#24144B"), Color.parseColor("#8B5CF6"),
                t("ACTUALIZACIONES", "AUTO-UPDATES"), "Gu\u00EDa Obtainium",
                "https://www.androidports.games/how-to-obtainium"), obLp);
            detail.addView(platRow);

            /* 3. Voluntary Donation Brand Cards (PDG3 Ko-fi & PayPal) */
            detail.addView(theme.sectionHeader(this, t("APOYAR EL PROYECTO \u00B7 DONACIONES VOLUNTARIAS", "SUPPORT THE PROJECT \u00B7 VOLUNTARY DONATIONS")));
            LinearLayout donRow = new LinearLayout(this);
            donRow.setOrientation(LinearLayout.HORIZONTAL);
            donRow.addView(makeDonationBrandCard(
                0xEB2A1417, 0xFFFF5E5B, "Ko-fi",
                t("DONACI\u00D3N VOLUNTARIA", "VOLUNTARY TIP"),
                "ko-fi.com/xGowther2102", "https://ko-fi.com/xGowther2102"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ppLp.leftMargin = dp(8);
            donRow.addView(makeDonationBrandCard(
                0xEB102238, 0xFF009CDE, "PayPal",
                t("DONACI\u00D3N DIRECTA", "DIRECT DONATION"),
                "paypal.me/xGowther2102", "https://paypal.me/xGowther2102"), ppLp);
            detail.addView(donRow);

            /* 4. Technical Metadata + Tag Strip + Setup Wizard */
            detail.addView(theme.sectionHeader(this, t("METADATOS", "METADATA")));
            LinearLayout metaCard = filesCard(theme.accent2);
            metaCard.addView(infoLine(t("Proyecto", "Project"), "PP4DAndroid (PCSE00764)"));
            metaCard.addView(infoLine(t("Creador", "Creator"), "xGowther2102"));
            metaCard.addView(infoLine(t("Versi\u00F3n", "Version"), "v" + ver));
            metaCard.addView(infoLine(t("Paquete", "Package"), getPackageName()));
            metaCard.addView(infoLine(t("Motor y API", "Engine & API"), "ARM64 Static Recomp \u00B7 Vulkan \u00B7 SDL3"));
            metaCard.addView(infoLine("Data Dir", IniStore.BASE_DIR));
            metaCard.addView(infoLine(t("Estado", "Status"), dc.allReady ? "READY (PCSE00764 + FW 3.74)" : "SETUP REQUIRED"));
            metaCard.addView(infoLine("Shader Cache", dc.recipeLines + " recipes \u00B7 " + DumpChecker.fmtBytes(dc.shaderCacheBytes)));

            HorizontalScrollView tagScroll = new HorizontalScrollView(this);
            tagScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout tags = new LinearLayout(this);
            tags.setOrientation(LinearLayout.HORIZONTAL);
            String[] tg = {
                t("Vulkan Nativo", "Native Vulkan"),
                t("ARM64 Nativo", "Native ARM64"),
                t("VFS Directo", "Direct VFS"),
                t("Sin fines de lucro", "Non-Profit")
            };
            for (int i = 0; i < tg.length; i++) {
                boolean hl = (i == 3);
                TextView b = theme.badge(this, tg[i],
                    hl ? Color.parseColor("#112D20") : theme.panelAlt,
                    hl ? theme.ok : theme.accent2,
                    hl ? theme.ok : theme.border);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) blp.leftMargin = dp(5);
                tags.addView(b, blp);
            }
            tagScroll.addView(tags);
            metaCard.addView(tagScroll, topMarginLp(8));

            TextView wizBtn = theme.actionButton(this, t("ABRIR ASISTENTE DE INSTALACI\u00D3N", "OPEN SETUP WIZARD"), false);
            wizBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                if (wizardOverlay != null) wizardOverlay.open(0);
            });
            metaCard.addView(wizBtn, topMarginLp(10));
            detail.addView(metaCard);
        } else if (infoCat == 1) {
            /* PDG3 Zero-style horizontal hero card for P4: Dancing All Night */
            LinearLayout hero = new LinearLayout(this);
            hero.setOrientation(LinearLayout.HORIZONTAL);
            hero.setGravity(Gravity.CENTER_VERTICAL);
            hero.setBackground(theme.topAccentBorderBox(this, theme.panelAlt, theme.border, theme.accent, 2.5f));
            hero.setPadding(dp(14), dp(12), dp(12), dp(12));

            LinearLayout hLeft = new LinearLayout(this);
            hLeft.setOrientation(LinearLayout.VERTICAL);

            TextView role = new TextView(this);
            role.setText("INVESTIGATION TEAM \u00B7 MIDNIGHT STAGE");
            role.setTextColor(theme.accent2);
            role.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            role.setTypeface(PersonaTheme.fontBold(this));
            role.setLetterSpacing(0.08f);
            hLeft.addView(role);

            TextView hTitle = new TextView(this);
            hTitle.setText("Persona 4: Dancing All Night");
            hTitle.setTextColor(theme.ivory);
            hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
            hTitle.setTypeface(PersonaTheme.fontExtraBold(this));
            hTitle.setPadding(0, dp(2), 0, 0);
            hLeft.addView(hTitle);

            TextView hSub = new TextView(this);
            hSub.setText("PCSE00764 (US) \u00B7 PS Vita \u2192 ARM64 Vulkan \u00B7 Dual Ring 960\u00D7544");
            hSub.setTextColor(theme.textMuted);
            hSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
            hSub.setTypeface(PersonaTheme.fontMedium(this));
            hSub.setPadding(0, dp(1), 0, dp(7));
            hLeft.addView(hSub);

            hLeft.addView(theme.dividerH(this));

            TextView bio = new TextView(this);
            bio.setText(t(
                "Yu Narukami y el Equipo de Investigaci\u00F3n regresan para ayudar a Rise Kujikawa en el escenario de medianoche del festival Love Meets Bonds. En PP4DAndroid nuestro recomp nativo ejecuta el binario original recompilado a ARM64 con Vulkan directo, decodificaci\u00F3n FMV H.264 por hardware y controles t\u00E1ctiles Dual Ring verificados en las coordenadas exactas de PS Vita (960\u00D7544).",
                "Yu Narukami and the Investigation Team reunite to help Rise Kujikawa on the Midnight Stage of the Love Meets Bonds festival. PP4DAndroid runs the statically recompiled ARM64 binary directly on native Vulkan with hardware H.264 FMV decoding and Dual Ring touch coordinates verified against PS Vita (960\u00D7544)."));
            bio.setTextColor(theme.text);
            bio.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            bio.setTypeface(PersonaTheme.fontRegular(this));
            bio.setLineSpacing(dp(2), 1.12f);
            bio.setPadding(0, dp(7), 0, 0);
            hLeft.addView(bio);

            LinearLayout.LayoutParams hlLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            hlLp.rightMargin = dp(12);
            hero.addView(hLeft, hlLp);

            FrameLayout artWrap = new FrameLayout(this);
            int glow = Color.argb(60, Color.red(theme.accent), Color.green(theme.accent), Color.blue(theme.accent));
            artWrap.setBackground(theme.box(glow, theme.border, Math.max(1, dp(1))));
            artWrap.setPadding(dp(4), dp(4), dp(4), dp(4));
            ImageView art = new ImageView(this);
            art.setImageResource(R.drawable.p4d_hero);
            art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            artWrap.addView(art, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            hero.addView(artWrap, new LinearLayout.LayoutParams(dp(152), dp(94)));
            detail.addView(hero);

            detail.addView(theme.sectionHeader(this, t("DLCs Y LICENCIA (sceAppUtilDrmOpen / addcont0:)", "DLCs & LICENSE (sceAppUtilDrmOpen / addcont0:)")));
            LinearLayout dlcCard = filesCard(theme.warn);
            dlcCard.addView(noteText(t(
                "\u2022 Por qu\u00E9 el juego marca DLCs como disponibles: Engine/runtime/core/apputil.c implementa sceAppUtilDrmOpen() devolviendo 0 (licenciado, sin DRM). Todo contenido DLC ya incluido dentro de data.cpk / vita.cpk del juego base se desbloquea autom\u00E1ticamente.\n\n"
                    + "\u2022 DLCs externos adicionales: los paquetes que requieren archivos propios se montan aparte desde addcont0:/ (PCSE00764/addcont0/ o save/addcont0/). Si no tienes esa carpeta, solo ver\u00E1s los packs integrados en el dump base.",
                "\u2022 Why the game reports DLCs as owned: Engine/runtime/core/apputil.c implements sceAppUtilDrmOpen() returning 0 (licensed, no DRM). Any DLC content baked inside base data.cpk / vita.cpk unlocks automatically.\n\n"
                    + "\u2022 Extra external DLC packs: add-ons requiring separate files mount from addcont0:/ (PCSE00764/addcont0/ or save/addcont0/). Without that folder, only base-dump packs appear.")));
            detail.addView(dlcCard);

            detail.addView(theme.sectionHeader(this, t("M\u00DASICA DEL LAUNCHER", "LAUNCHER MUSIC")));
            LinearLayout mus = filesCard(theme.accent2);
            LinearLayout mRow = new LinearLayout(this);
            mRow.setOrientation(LinearLayout.HORIZONTAL);
            mRow.setGravity(Gravity.CENTER_VERTICAL);
            ImageView mc = new ImageView(this);
            mc.setImageResource(R.drawable.bgm_snowflakes);
            mc.setScaleType(ImageView.ScaleType.CENTER_CROP);
            mRow.addView(mc, new LinearLayout.LayoutParams(dp(106), dp(60)));
            LinearLayout mTxt = new LinearLayout(this);
            mTxt.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mtlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mtlp.leftMargin = dp(12);
            TextView mt = new TextView(this);
            mt.setText("SNOWFLAKES - Narasaki Remix");
            mt.setTextColor(theme.ivory);
            mt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            mt.setTypeface(PersonaTheme.fontBold(this));
            mTxt.addView(mt);
            mTxt.addView(noteText("Vocals by: Shihoko Hirata\nLyrics by: Benjamin Franklin\nMusic by: NARASAKI"));
            mRow.addView(mTxt, mtlp);
            mus.addView(mRow);
            detail.addView(mus);
        } else if (infoCat == 2) {
            detail.addView(theme.sectionHeader(this, t("ACTUALIZACIONES (GITHUB RELEASES)", "UPDATES (GITHUB RELEASES)")));
            LinearLayout uc = filesCard(hasUpd ? theme.warn : theme.accent2);
            uc.addView(infoLine(t("Versi\u00F3n instalada", "Installed version"), "v" + ver));
            String stTxt;
            int stCol;
            if (updateChecking) {
                stTxt = t("Buscando en github.com/xGowther2102/PP4DAndroid...", "Checking github.com/xGowther2102/PP4DAndroid...");
                stCol = theme.accent2;
            } else if (lastUpdateResult == null) {
                stTxt = t("Pulsa Buscar ahora para comprobar nuevas versiones.", "Tap Check now to look for new releases.");
                stCol = theme.textMuted;
            } else if (!lastUpdateResult.ok) {
                stTxt = "\u2022 " + lastUpdateResult.errorMsg;
                stCol = theme.warn;
            } else if (lastUpdateResult.updateAvailable) {
                stTxt = t("\u00A1Nueva versi\u00F3n disponible: ", "New version available: ") + lastUpdateResult.latestTag + "!";
                stCol = theme.ok;
            } else {
                stTxt = t("Ya tienes la \u00FAltima versi\u00F3n (", "Up to date (") + lastUpdateResult.latestTag + ")";
                stCol = theme.ok;
            }
            TextView stTv = new TextView(this);
            stTv.setText(stTxt);
            stTv.setTextColor(stCol);
            stTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            stTv.setTypeface(PersonaTheme.fontBold(this));
            stTv.setPadding(0, dp(4), 0, dp(4));
            uc.addView(stTv);
            if (lastUpdateResult != null && lastUpdateResult.ok && !lastUpdateResult.notes.isEmpty()) {
                TextView prev = noteText(MarkdownRenderer.toPlainPreview(lastUpdateResult.notes));
                prev.setMaxLines(2);
                prev.setEllipsize(TextUtils.TruncateAt.END);
                uc.addView(prev);
            }
            LinearLayout uBtns = new LinearLayout(this);
            uBtns.setOrientation(LinearLayout.HORIZONTAL);
            TextView chkBtn = theme.actionButton(this, updateChecking ? t("BUSCANDO...", "CHECKING...") : t("BUSCAR AHORA", "CHECK NOW"), true);
            chkBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                if (!updateChecking) runUpdateCheck(true);
            });
            uBtns.addView(chkBtn);
            if (lastUpdateResult != null && lastUpdateResult.ok && lastUpdateResult.updateAvailable && lastUpdateResult.hasApkAsset) {
                TextView dlBtn = theme.actionButton(this, t("DESCARGAR E INSTALAR", "DOWNLOAD & INSTALL"), false);
                dlBtn.setOnClickListener(v -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                    startApkUpdateDownload(lastUpdateResult);
                });
                addBtnWithMargin(uBtns, dlBtn, dp(8));
            }
            uc.addView(uBtns, topMarginLp(10));

            LinearLayout uBtns2 = new LinearLayout(this);
            uBtns2.setOrientation(LinearLayout.HORIZONTAL);
            if (lastUpdateResult != null && lastUpdateResult.ok && !lastUpdateResult.notes.isEmpty()) {
                final UpdateChecker.Result nRes = lastUpdateResult;
                TextView notesBtn = theme.actionButton(this, t("QU\u00C9 HAY DE NUEVO", "WHAT'S NEW"), false);
                notesBtn.setOnClickListener(v -> {
                    UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                    showReleaseNotesModal(nRes);
                });
                uBtns2.addView(notesBtn);
            }
            TextView ghBtn = theme.actionButton(this, t("VER RELEASES", "OPEN RELEASES"), false);
            ghBtn.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                openUrl(lastUpdateResult != null ? lastUpdateResult.pageUrl : UpdateChecker.RELEASES_URL);
            });
            if (uBtns2.getChildCount() > 0) addBtnWithMargin(uBtns2, ghBtn, dp(8));
            else uBtns2.addView(ghBtn);
            uc.addView(uBtns2, topMarginLp(6));
            detail.addView(uc);

            detail.addView(theme.sectionHeader(this, t("PREFERENCIAS DE ACTUALIZACI\u00D3N", "UPDATE PREFERENCES")));
            addChoiceRow(detail, t("Comprobar al iniciar", "Check on startup"),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "upd_autocheck", "1", null);
            addChoiceRow(detail, t("Notificaciones del sistema", "System notifications"),
                new String[] { "OFF", "ON" }, new String[] { "0", "1" }, "upd_notify", "1",
                () -> {
                    boolean en = ini.getInt("upd_notify", 1) != 0;
                    if (en && Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIF_PERM);
                    }
                });
            if (Build.VERSION.SDK_INT >= 33) {
                boolean hasNotifPerm = UpdateNotifier.hasPermission(this);
                detail.addView(infoLine(
                    t("Permiso de notificaciones", "Notification permission"),
                    hasNotifPerm ? t("Concedido", "Granted") : t("Pendiente", "Not granted")));
                if (!hasNotifPerm) {
                    TextView notifPermBtn = theme.actionButton(this,
                        t("ACTIVAR PERMISO DE NOTIFICACIONES", "ENABLE NOTIFICATION PERMISSION"), true);
                    notifPermBtn.setOnClickListener(v -> {
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                        requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIF_PERM);
                    });
                    detail.addView(notifPermBtn, topMarginLp(6));
                }
            }
        } else if (infoCat == 3) {
            /* PDG3 2x2 Architecture Grid */
            detail.addView(theme.sectionHeader(this, t("ARQUITECTURA DEL RECOMP", "NATIVE RECOMP ARCHITECTURE")));
            detail.addView(noteText(t(
                "Componentes nativos y traducci\u00F3n de hardware en ARM64.",
                "Native runtime layers and hardware translation on ARM64.")));
            String[][] archItems = {
                {
                    t("Recompilaci\u00F3n nativa ARM64", "Native ARM64 Recompilation"),
                    t("Ejecuci\u00F3n nativa de libp4d.so + m\u00F3dulos ELF de FW 3.74 (libgxm_es4 / libgpu_es4) sin JIT ni emulador intermedio.",
                      "Native execution of libp4d.so + FW 3.74 ELF modules (libgxm_es4 / libgpu_es4) without JIT or emulator overhead.")
                },
                {
                    t("Renderizado Vulkan Nativo + SPIR-V + Cach\u00E9", "Native Vulkan Renderer + SPIR-V + Cache"),
                    t("Traducci\u00F3n USSE\u2192SPIR-V, blend FB U8, decodificaci\u00F3n FMV H.264 con AMediaCodec HW y cach\u00E9 persistente de shaders/pipelines.",
                      "USSE\u2192SPIR-V shader translation, FB U8 blend, hardware AMediaCodec H.264 FMVs, and persistent shader/pipeline cache.")
                },
                {
                    t("Sistema de archivos virtual directo (VFS)", "Direct Virtual File System (VFS)"),
                    t("Lectura directa de app0: (eboot.bin / data.cpk), savedata0: y addcont0: (DLCs externos) desde /sdcard/PP4DAndroid/.",
                      "Direct streaming of app0: (eboot.bin / data.cpk), savedata0: and addcont0: (external DLCs) under /sdcard/PP4DAndroid/.")
                },
                {
                    t("Entrada h\u00EDbrida SDL3 + Dual Ring 960\u00D7544", "Hybrid SDL3 Input + 960\u00D7544 Dual Ring"),
                    t("Audio AAudio v\u00EDa SDL3, mandos Bluetooth/USB con remapeo de 12 botones, filtro anti-OEM y overlay t\u00E1ctil exacto.",
                      "AAudio via SDL3, Bluetooth/USB controllers with 12-button remapping, OEM filter, and exact touch overlay.")
                }
            };
            for (int r = 0; r < 2; r++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setWeightSum(2f);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.topMargin = dp(8);
                for (int c = 0; c < 2; c++) {
                    int idx = r * 2 + c;
                    LinearLayout cell = filesCard(idx % 2 == 0 ? theme.accent : theme.accent2);
                    TextView ct = new TextView(this);
                    ct.setText(archItems[idx][0]);
                    ct.setTextColor(theme.ivory);
                    ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                    ct.setTypeface(PersonaTheme.fontBold(this));
                    cell.addView(ct);
                    TextView cd = new TextView(this);
                    cd.setText(archItems[idx][1]);
                    cd.setTextColor(theme.textMuted);
                    cd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.0f);
                    cd.setTypeface(PersonaTheme.fontRegular(this));
                    cd.setLineSpacing(dp(1), 1.10f);
                    cd.setPadding(0, dp(4), 0, 0);
                    cell.addView(cd);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                    if (c == 0) clp.rightMargin = dp(8);
                    row.addView(cell, clp);
                }
                detail.addView(row, rLp);
            }
            detail.addView(theme.sectionHeader(this, t("PROCESOS Y TIPOGRAF\u00CDA", "PROCESSES & TYPOGRAPHY")));
            detail.addView(infoLine("Process", "Launcher + :game isolated process"));
            detail.addView(infoLine("Audio", "AAudio via SDL3 + ATRAC9/NGS"));
            detail.addView(infoLine("Font", "Google Sans Flex Variable (SIL OFL 1.1)"));
        } else if (infoCat == 4) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            detail.addView(theme.sectionHeader(this, t("DISPOSITIVO", "DEVICE")));
            detail.addView(infoLine("Model", Build.MANUFACTURER + " " + Build.MODEL));
            detail.addView(infoLine("Hardware", Build.HARDWARE + " / " + Build.BOARD));
            detail.addView(infoLine("Android", "API " + Build.VERSION.SDK_INT + " (" + Build.VERSION.RELEASE + ")"));
            detail.addView(infoLine("ABI", Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown"));
            detail.addView(infoLine("Screen", dm.widthPixels + " x " + dm.heightPixels + " (dpi " + dm.densityDpi + ")"));
            detail.addView(infoLine("Cutout Insets", "L=" + insetL + " T=" + insetT + " R=" + insetR + " B=" + insetB));
            detail.addView(theme.sectionHeader(this, t("MANDOS CONECTADOS", "CONNECTED CONTROLLERS")));
            List<String> pads = GamepadUtils.listConnectedControllers(es());
            if (pads.isEmpty()) detail.addView(checkRow(t("Ning\u00FAn mando f\u00EDsico conectado", "No physical controller connected"), false));
            else for (String p : pads) detail.addView(checkRow(p, true));
        } else if (infoCat == 5) {
            /* PDG3 Dedicated CREDITS section */
            LinearLayout teamCard = filesCard(theme.accent);
            teamCard.addView(theme.sectionHeader(this, t("AUTOR\u00CDA, APOYO Y PLATAFORMAS", "AUTHORSHIP, SUPPORT & PLATFORMS")));
            teamCard.addView(linkRow(
                t("xGowther2102 \u00B7 Creador principal", "xGowther2102 \u00B7 Lead Creator"),
                t("Desarrollo del port Android, optimizaciones Vulkan/ARM64, interfaz y mantenimiento de PP4DAndroid.",
                  "Android port development, Vulkan/ARM64 optimizations, launcher UI, and maintenance of PP4DAndroid."),
                UpdateChecker.REPO_URL, theme.accent));
            teamCard.addView(linkRow(
                t("Ko-fi \u00B7 Apoyar el proyecto", "Ko-fi \u00B7 Support the Project"),
                t("Donaci\u00F3n voluntaria v\u00EDa Ko-fi para caf\u00E9 y hardware de pruebas (totalmente gratuito).",
                  "Voluntary Ko-fi tip jar for coffee and test hardware (PP4DAndroid remains free)."),
                "https://ko-fi.com/xGowther2102", 0xFFFF5E5B));
            teamCard.addView(linkRow(
                t("PayPal \u00B7 Donaci\u00F3n directa", "PayPal \u00B7 Direct Donation"),
                t("Aporte voluntario directo v\u00EDa PayPal para apoyar el mantenimiento del proyecto.",
                  "Direct voluntary PayPal support for ongoing maintenance and testing."),
                "https://paypal.me/xGowther2102", 0xFF009CDE));
            teamCard.addView(linkRow(
                t("Gu\u00EDa de Obtainium \u00B7 Android Ports", "Obtainium Guide \u00B7 Android Ports"),
                t("C\u00F3mo recibir actualizaciones autom\u00E1ticas de PP4DAndroid con Obtainium.",
                  "How to track automatic PP4DAndroid updates using Obtainium."),
                "https://www.androidports.games/how-to-obtainium", theme.accent2));
            detail.addView(teamCard);

            LinearLayout ossCard = filesCard(theme.accent2);
            ossCard.addView(theme.sectionHeader(this, t("LIBRER\u00CDAS OPEN-SOURCE INTEGRADAS", "INTEGRATED OPEN-SOURCE LIBRARIES")));
            ossCard.addView(noteText(t("Pulsa cualquier fila para abrir su repositorio oficial.",
                "Tap any entry to open its official repository.")));
            ossCard.addView(linkRow("SDL3 3.4.22", "libsdl-org/SDL (zlib License)", "https://github.com/libsdl-org/SDL", theme.border));
            ossCard.addView(linkRow("SDL_GameControllerDB", "mdqinc/SDL_GameControllerDB (zlib)", "https://github.com/mdqinc/SDL_GameControllerDB", theme.border));
            ossCard.addView(linkRow("Khronos Vulkan", "GPU API & SPIR-V specification", "https://www.vulkan.org/", theme.border));
            ossCard.addView(linkRow("Google Sans Flex", "google/fonts (SIL OFL 1.1)", "https://github.com/google/fonts", theme.border));
            detail.addView(ossCard, topMarginLp(8));
        } else if (infoCat == 6) {
            /* PDG3 Dedicated 3-card LEGAL & LICENSE section */
            LinearLayout npCard = filesCard(theme.accent2);
            npCard.addView(theme.sectionHeader(this, t("PROYECTO SIN FINES DE LUCRO", "NON-PROFIT PROJECT")));
            TextView npBody = new TextView(this);
            npBody.setText(t(
                "PP4DAndroid es un proyecto independiente, gratuito y estrictamente sin fines de lucro desarrollado por xGowther2102 con fines educativos, de investigaci\u00F3n t\u00E9cnica y de preservaci\u00F3n.\n\n"
                    + "\u2022 No incluye ni distribuye archivos con copyright (sin eboot.bin, data.cpk, FW 3.74, DLCs ni recursos del juego): cada usuario debe aportar su propia copia legal en /sdcard/PP4DAndroid/.\n"
                    + "\u2022 Cualquier apoyo recibido por Ko-fi o PayPal es estrictamente voluntario y no desbloquea funciones ni vende software o contenido del juego.",
                "PP4DAndroid is an independent, free, strictly non-profit project by xGowther2102 for educational, technical research, and preservation purposes.\n\n"
                    + "\u2022 It includes and distributes NO copyrighted files (no eboot.bin, data.cpk, FW 3.74, DLCs, or game assets): users must supply their own legal dump inside /sdcard/PP4DAndroid/.\n"
                    + "\u2022 Support via Ko-fi or PayPal is strictly voluntary and does not sell software or unlock copyrighted content."));
            npBody.setTextColor(theme.text);
            npBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f);
            npBody.setTypeface(PersonaTheme.fontRegular(this));
            npBody.setLineSpacing(dp(2), 1.12f);
            npCard.addView(npBody);
            detail.addView(npCard);

            LinearLayout crCard = filesCard(theme.warn);
            crCard.addView(theme.sectionHeader(this, t("COPYRIGHT Y MARCAS REGISTRADAS", "COPYRIGHT & TRADEMARKS")));
            TextView crBody = new TextView(this);
            crBody.setText(t(
                "Persona 4: Dancing All Night, sus personajes, historia, m\u00FAsica oficial y marcas comerciales son propiedad de ATLUS Co., Ltd. y SEGA Corporation. PlayStation Vita pertenece a Sony Interactive Entertainment. Este proyecto no est\u00E1 afiliado, patrocinado ni respaldado por ATLUS, SEGA ni Sony Interactive Entertainment.",
                "Persona 4: Dancing All Night, its characters, story, official soundtrack, and trademarks belong to ATLUS Co., Ltd. and SEGA Corporation. PlayStation Vita belongs to Sony Interactive Entertainment. This project is not affiliated with, sponsored, or endorsed by ATLUS, SEGA, or Sony Interactive Entertainment."));
            crBody.setTextColor(theme.textMuted);
            crBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.4f);
            crBody.setTypeface(PersonaTheme.fontRegular(this));
            crBody.setLineSpacing(dp(2), 1.10f);
            crCard.addView(crBody);
            detail.addView(crCard, topMarginLp(8));

            LinearLayout licCard = filesCard(theme.accent);
            licCard.addView(theme.sectionHeader(this, t("AUTOR\u00CDA, CONTENIDO ORIGINAL Y LICENCIAS", "AUTHORSHIP, ORIGINAL ASSETS & LICENSES")));
            TextView licBody = new TextView(this);
            licBody.setText(t(
                "\u00A9 2026 xGowther2102 \u00B7 PP4DAndroid.\n"
                    + "\u2022 La interfaz del launcher, herramientas integradas y control t\u00E1ctil Dual Ring fueron creados para este proyecto.\n"
                    + "\u2022 El software se entrega \"tal cual\" (AS IS), sin garant\u00EDa expresa ni impl\u00EDcita.\n"
                    + "\u2022 Librer\u00EDas open-source (SDL3, SDL_GameControllerDB, Vulkan/SPIR-V) conservan sus respectivas licencias.\n"
                    + "\u2022 Tipograf\u00EDa: Google Sans Flex bajo SIL OFL 1.1 (assets/fonts/OFL_GoogleSansFlex.txt).\n"
                    + "\u2022 Pista de fondo del men\u00FA: SNOWFLAKES - Narasaki Remix (Vocals: Shihoko Hirata \u00B7 Lyrics: Benjamin Franklin \u00B7 Music: NARASAKI).",
                "\u00A9 2026 xGowther2102 \u00B7 PP4DAndroid.\n"
                    + "\u2022 The launcher UI, built-in utilities, and Dual Ring touch overlay were created for this project.\n"
                    + "\u2022 Provided \"AS IS\", without warranty of any kind.\n"
                    + "\u2022 Open-source libraries (SDL3, SDL_GameControllerDB, Vulkan/SPIR-V) retain their respective licenses.\n"
                    + "\u2022 Font: Google Sans Flex under SIL OFL 1.1 (assets/fonts/OFL_GoogleSansFlex.txt).\n"
                    + "\u2022 Menu BGM track: SNOWFLAKES - Narasaki Remix (Vocals: Shihoko Hirata \u00B7 Lyrics: Benjamin Franklin \u00B7 Music: NARASAKI)."));
            licBody.setTextColor(theme.textMuted);
            licBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.4f);
            licBody.setTypeface(PersonaTheme.fontRegular(this));
            licBody.setLineSpacing(dp(2), 1.10f);
            licCard.addView(licBody);
            detail.addView(licCard, topMarginLp(8));
        } else {
            detail.addView(theme.sectionHeader(this, t("GLOSARIO GR\u00C1FICO Y DE AJUSTES", "GRAPHICS & SETTINGS GLOSSARY")));
            LinearLayout filters = new LinearLayout(this);
            filters.setOrientation(LinearLayout.HORIZONTAL);
            String[] fNames = { t("TODOS", "ALL"), t("GR\u00C1FICOS", "GFX"), "PERF", t("MANDO", "PAD"), "AUDIO" };
            for (int i = 0; i < fNames.length; i++) {
                final int fi = i;
                TextView ch = new TextView(this);
                ch.setText(fNames[i]);
                ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                ch.setTypeface(PersonaTheme.fontBold(this));
                ch.setPadding(dp(9), dp(5), dp(9), dp(5));
                ch.setClickable(true);
                ch.setFocusable(true);
                ch.setOnClickListener(v -> {
                    if (glossaryCat != fi) {
                        glossaryCat = fi;
                        UiSfxPlayer.play(this, UiSfxPlayer.Sfx.MOVE);
                        refreshGlossaryInPlace();
                    }
                });
                glossaryChips[i] = ch;
                LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) flp.leftMargin = dp(4);
                filters.addView(ch, flp);
            }
            detail.addView(filters);
            glossaryListCol = new LinearLayout(this);
            glossaryListCol.setOrientation(LinearLayout.VERTICAL);
            detail.addView(glossaryListCol);
            refreshGlossaryInPlace();
        }
    }

    private void refreshGlossaryInPlace() {
        for (int i = 0; i < glossaryChips.length; i++) {
            TextView ch = glossaryChips[i];
            if (ch == null) continue;
            boolean sel = (glossaryCat == i);
            ch.setTextColor(sel ? theme.accentText : theme.textMuted);
            ch.setBackground(theme.focusableButtonBg(this,
                sel ? theme.accent : theme.panelAlt,
                sel ? theme.accent : theme.border, theme.accent2, 2f));
        }
        if (glossaryListCol != null) {
            glossaryListCol.removeAllViews();
            GraphicsGlossary.populate(this, glossaryListCol, theme, es(), glossaryCat);
        }
    }

    private View makeStoreBadgeCard(int bgCol, int borderCol, String topLbl, String mainLbl, final String url) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, bgCol, borderCol, borderCol, 2f));
        card.setPadding(dp(12), dp(8), dp(12), dp(8));
        card.setClickable(true);
        card.setFocusable(true);
        TextView top = new TextView(this);
        top.setText(topLbl);
        top.setTextColor(Color.parseColor("#CBD5E1"));
        top.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.2f);
        top.setTypeface(PersonaTheme.fontBold(this));
        top.setLetterSpacing(0.08f);
        card.addView(top);
        TextView main = new TextView(this);
        main.setText(mainLbl + "  \u2197");
        main.setTextColor(Color.WHITE);
        main.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        main.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(main);
        card.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openUrl(url);
        });
        return card;
    }

    private View makeDonationBrandCard(int bgCol, int accentCol, String brand, String tagLbl, String handle, final String url) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, bgCol, accentCol, accentCol, 2.5f));
        card.setPadding(dp(12), dp(8), dp(12), dp(8));
        card.setClickable(true);
        card.setFocusable(true);
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView bTv = new TextView(this);
        bTv.setText(brand);
        bTv.setTextColor(Color.WHITE);
        bTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        bTv.setTypeface(PersonaTheme.fontExtraBold(this));
        topRow.addView(bTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(theme.badge(this, tagLbl, Color.parseColor("#33000000"), Color.WHITE, accentCol));
        card.addView(topRow);
        TextView hTv = new TextView(this);
        hTv.setText(handle + "  \u2197");
        hTv.setTextColor(Color.parseColor("#E2E8F0"));
        hTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        hTv.setTypeface(Typeface.MONOSPACE);
        hTv.setPadding(0, dp(4), 0, 0);
        card.addView(hTv);
        card.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            openUrl(url);
        });
        return card;
    }

    private void showReleaseNotesModal(UpdateChecker.Result res) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView title = new TextView(this);
        title.setText(t("QU\u00C9 HAY DE NUEVO \u2014 ", "WHAT'S NEW \u2014 ") + res.latestTag);
        title.setTextColor(theme.accent);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        ScrollView sv = new ScrollView(this);
        TextView body = new TextView(this);
        if (res.notes != null && !res.notes.trim().isEmpty()) {
            body.setText(MarkdownRenderer.render(res.notes.trim(), getResources().getDisplayMetrics().density));
            body.setMovementMethod(LinkMovementMethod.getInstance());
            body.setLinkTextColor(theme.accent2);
        } else {
            body.setText(t("Sin notas.", "No notes."));
        }
        body.setTextColor(theme.text);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        body.setTypeface(PersonaTheme.fontRegular(this));
        body.setLineSpacing(dp(2), 1.12f);
        body.setPadding(0, dp(8), 0, dp(8));
        sv.addView(body);
        card.addView(sv, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(210)));

        String backSym = GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto"));
        TextView close = theme.actionButton(this, t("CERRAR [" + backSym + "]", "CLOSE [" + backSym + "]"), true);
        close.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        card.addView(close, topMarginLp(8));
        showModalCard(card, 500);
    }

    private View linkRow(String title, String sub, final String url, int accentCol) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(theme.topAccentBorderBox(this, theme.panelAlt, theme.border, accentCol, 2f));
        r.setPadding(dp(10), dp(7), dp(10), dp(7));
        r.setClickable(true);
        r.setFocusable(true);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView kt = new TextView(this);
        kt.setText(title);
        kt.setTextColor(theme.ivory);
        kt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        kt.setTypeface(PersonaTheme.fontBold(this));
        txt.addView(kt);
        TextView st = new TextView(this);
        st.setText(sub);
        st.setTextColor(theme.textMuted);
        st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        st.setTypeface(PersonaTheme.fontRegular(this));
        txt.addView(st);
        r.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(theme.badge(this, "\u2197", theme.bg, theme.accent2, theme.border));
        r.setOnClickListener(v -> { UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM); openUrl(url); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(5);
        return wrapWithLp(r, lp);
    }

    private View wrapWithLp(View v, ViewGroup.LayoutParams lp) {
        v.setLayoutParams(lp);
        return v;
    }

    private void runUpdateCheck(final boolean manual) {
        if (updateChecking) return;
        updateChecking = true;
        if (manual && currentTab == TAB_INFO && infoCat == 2 && infoDetailCol != null) {
            populateInfoDetail();
        }
        final String curVer = getAppVersion();
        final boolean isEs = es();
        new Thread(() -> {
            final UpdateChecker.Result res = UpdateChecker.checkLatest(curVer, isEs);
            runOnUiThread(() -> {
                updateChecking = false;
                lastUpdateResult = res;
                if (res.ok && res.updateAvailable && ini.getInt("upd_notify", 1) != 0) {
                    UpdateNotifier.postUpdateNotification(LauncherActivity.this, res, isEs);
                }
                if (manual && !res.ok) {
                    Toast.makeText(LauncherActivity.this, res.errorMsg, Toast.LENGTH_SHORT).show();
                }
                if (tabViews[TAB_INFO] != null) {
                    tabViews[TAB_INFO].setText((res.ok && res.updateAvailable) ? "INFO \u25CF" : "INFO");
                }
                if (currentTab == TAB_INFO) {
                    updateInfoRailStyles();
                    if (infoCat == 2 && infoDetailCol != null) populateInfoDetail();
                }
                if (res.ok && res.updateAvailable && (manual || !updateModalShown)
                    && (modalOverlay == null || modalOverlay.getVisibility() != View.VISIBLE)) {
                    updateModalShown = true;
                    showUpdateAvailableModal(res);
                }
            });
        }).start();
    }

    private void maybeShowNotificationOptInModal() {
        if (isFinishing() || isDestroyed()) return;
        if (wizardOverlay != null && wizardOverlay.isOpen()) return;
        if (modalOverlay != null && modalOverlay.getVisibility() == View.VISIBLE) return;
        if (Build.VERSION.SDK_INT < 33 || UpdateNotifier.hasPermission(this)
            || ini.getInt("notif_prompt_shown", 0) != 0) {
            return;
        }
        ini.putInt("notif_prompt_shown", 1);
        ini.save();

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        TextView title = new TextView(this);
        title.setText(t("NOTIFICACIONES DE ACTUALIZACI\u00D3N", "UPDATE NOTIFICATIONS"));
        title.setTextColor(theme.accent);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        TextView body = new TextView(this);
        body.setText(t(
            "Este permiso es opcional. Solo se usa para avisarte cuando haya una nueva versi\u00F3n de PP4DAndroid en GitHub. No enviamos otros avisos.",
            "This permission is optional. It is only used to notify you when a new PP4DAndroid release is published on GitHub. No other alerts are sent."));
        body.setTextColor(theme.text);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        body.setTypeface(PersonaTheme.fontRegular(this));
        body.setLineSpacing(dp(1), 1.12f);
        body.setPadding(0, dp(8), 0, dp(12));
        card.addView(body);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        String backSym = GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto"));
        TextView later = theme.actionButton(this, t("AHORA NO [" + backSym + "]", "NOT NOW [" + backSym + "]"), false);
        later.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        row.addView(later);
        TextView enable = theme.actionButton(this, t("ACTIVAR", "ENABLE"), true);
        enable.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
            closeModal();
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIF_PERM);
        });
        addBtnWithMargin(row, enable, dp(8));
        card.addView(row);
        showModalCard(card, 480);
    }

    private void showUpdateAvailableModal(final UpdateChecker.Result res) {
        if (isFinishing() || isDestroyed() || res == null || !res.updateAvailable) return;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(t("\u00A1NUEVA VERSI\u00D3N DISPONIBLE!", "NEW UPDATE AVAILABLE!"));
        title.setTextColor(theme.ivory);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(theme.badge(this, res.latestTag, Color.parseColor("#112D20"), theme.ok, theme.ok));
        card.addView(hdr);

        TextView verSub = noteText(t("Instalada: v" + getAppVersion() + "  \u2192  Nueva: " + res.latestTag,
            "Installed: v" + getAppVersion() + "  \u2192  New: " + res.latestTag));
        card.addView(verSub);

        boolean hasNotes = res.notes != null && !res.notes.trim().isEmpty();
        if (hasNotes) {
            ScrollView sv = new ScrollView(this);
            TextView notes = new TextView(this);
            notes.setText(MarkdownRenderer.render(res.notes.trim(), getResources().getDisplayMetrics().density));
            notes.setMovementMethod(LinkMovementMethod.getInstance());
            notes.setLinkTextColor(theme.accent2);
            notes.setTextColor(theme.text);
            notes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
            notes.setTypeface(PersonaTheme.fontRegular(this));
            notes.setLineSpacing(dp(2), 1.12f);
            notes.setPadding(dp(8), dp(6), dp(8), dp(6));
            sv.setBackground(theme.box(theme.bg, theme.border, Math.max(1, dp(1))));
            sv.addView(notes);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(145));
            slp.topMargin = dp(8);
            card.addView(sv, slp);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        String backSym = GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto"));
        TextView later = theme.actionButton(this, t("M\u00C1S TARDE [" + backSym + "]", "LATER [" + backSym + "]"), false);
        later.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            closeModal();
        });
        row.addView(later);
        if (hasNotes) {
            TextView whatsNew = theme.actionButton(this, t("QU\u00C9 HAY DE NUEVO", "WHAT'S NEW"), false);
            whatsNew.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                showReleaseNotesModal(res);
            });
            addBtnWithMargin(row, whatsNew, dp(8));
        }
        if (res.hasApkAsset) {
            TextView dl = theme.actionButton(this, t("DESCARGAR E INSTALAR", "DOWNLOAD & INSTALL"), true);
            dl.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                closeModal();
                startApkUpdateDownload(res);
            });
            addBtnWithMargin(row, dl, dp(8));
        } else {
            TextView open = theme.actionButton(this, t("VER RELEASES", "OPEN RELEASES"), true);
            open.setOnClickListener(v -> {
                UiSfxPlayer.play(this, UiSfxPlayer.Sfx.CONFIRM);
                closeModal();
                openUrl(res.pageUrl);
            });
            addBtnWithMargin(row, open, dp(8));
        }
        card.addView(row, topMarginLp(10));
        showModalCard(card, 520);
    }

    private void startApkUpdateDownload(final UpdateChecker.Result res) {
        updateDownloadCancelled = false;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.topAccentBorderBox(this, theme.panel, theme.accent2, theme.accent, 3f));
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        TextView title = new TextView(this);
        title.setText(t("DESCARGANDO ", "DOWNLOADING ") + res.latestTag);
        title.setTextColor(theme.accent);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        title.setTypeface(PersonaTheme.fontExtraBold(this));
        card.addView(title);

        final ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        pb.setProgressTintList(ColorStateList.valueOf(theme.accent));
        card.addView(pb, topMarginLp(10));

        final TextView pctTv = new TextView(this);
        pctTv.setText("0%");
        pctTv.setTextColor(theme.ivory);
        pctTv.setTypeface(Typeface.MONOSPACE);
        pctTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        card.addView(pctTv, topMarginLp(6));

        TextView cancel = theme.actionButton(this,
            t("CANCELAR [" + GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto")) + "]",
              "CANCEL [" + GamepadUtils.backGlyph(ini.getStr("pad_prompts", "auto")) + "]"), false);
        cancel.setOnClickListener(v -> {
            UiSfxPlayer.play(this, UiSfxPlayer.Sfx.BACK);
            updateDownloadCancelled = true;
            closeModal();
        });
        card.addView(cancel, topMarginLp(10));
        showModalCard(card, 380);

        final File dest = new File(ApkFileProvider.getUpdatesDir(this),
            (res.apkFileName != null && !res.apkFileName.isEmpty()) ? res.apkFileName : ("pp4d_" + res.latestTag + ".apk"));
        new Thread(() -> {
            try {
                final File out = UpdateChecker.downloadApk(res.downloadUrl, dest, res.apkSizeBytes, res.apkSha256,
                    new UpdateChecker.DownloadListener() {
                        @Override public void onProgress(long dl, long total) {
                            runOnUiThread(() -> {
                                if (total > 0) {
                                    int pct = (int) Math.min(100L, (dl * 100L) / total);
                                    pb.setProgress(pct);
                                    pctTv.setText(pct + "% \u00B7 " + DumpChecker.fmtBytes(dl) + " / " + DumpChecker.fmtBytes(total));
                                } else {
                                    pctTv.setText(DumpChecker.fmtBytes(dl));
                                }
                            });
                        }
                        @Override public boolean isCancelled() { return updateDownloadCancelled; }
                    });
                if (out != null && out.isFile()
                    && !BuildConfig.RELEASE_CERT_SHA256.isEmpty()
                    && !UpdateChecker.verifyApkSigningCert(LauncherActivity.this, out, BuildConfig.RELEASE_CERT_SHA256)) {
                    out.delete();
                    throw new java.io.IOException(t(
                        "La firma del APK no coincide con el certificado oficial de PP4DAndroid.",
                        "APK signature does not match the official PP4DAndroid release certificate."));
                }
                runOnUiThread(() -> {
                    closeModal();
                    if (out != null && out.isFile()) {
                        Intent install = new Intent(Intent.ACTION_VIEW);
                        install.setDataAndType(ApkFileProvider.getUriForFile(LauncherActivity.this, out),
                            "application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        try { startActivity(install); }
                        catch (Exception e) { Toast.makeText(LauncherActivity.this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
                    }
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    closeModal();
                    Toast.makeText(LauncherActivity.this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private View infoLine(String k, String v) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView kt = new TextView(this);
        kt.setText(k);
        kt.setTextColor(theme.textMuted);
        kt.setTypeface(PersonaTheme.fontMedium(this));
        kt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        kt.setLayoutParams(new LinearLayout.LayoutParams(dp(120), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(kt);
        TextView vt = new TextView(this);
        vt.setText(v);
        vt.setTextColor(theme.text);
        vt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        vt.setTypeface(Typeface.MONOSPACE);
        row.addView(vt);
        return row;
    }
}
