package com.pp4dandroid.xgowther2102;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Filters virtual/OEM internal input devices (e.g., uinput-xiaomi, fingerprint, sensors)
 * so only genuine Bluetooth/USB physical gamepads are recognized.
 * Ported & expanded from PDG3Android for PP4DAndroid.
 */
public final class GamepadUtils {
    private static final String[] KNOWN_REAL_KEYWORDS = {
        "xbox", "x-box", "xinput",
        "playstation", "dualshock", "dualsense", "wireless controller",
        "nintendo", "pro controller", "joy-con",
        "gamesir", "8bitdo", "backbone", "kishi", "razer", "gulikit",
        "flydigi", "ipega", "mocute", "steelseries", "logitech", "stadia", "luna",
        "retroid", "odin", "ayn", "anbernic", "moga", "hori", "powera", "scuf", "easysmx"
    };

    private static final String[] INTERNAL_BLACKLIST = {
        "uinput",
        "xiaomi-touch", "xiaomi_touch", "goodix", "fpc", "focal", "fingerprint",
        "gpio-keys", "gpio_keys", "qpnp", "pmic", "pwrkey", "resin",
        "headset", "accdet", "avrcp",
        "touchscreen", "touch_mt", "sec_touch", "synaptics", "novatek", "fts_ts",
        "sensor", "accelerometer", "gyroscope", "virtual", "hall_sensor", "lid_switch"
    };

    private GamepadUtils() {}

    public static boolean isRealPhysicalGamepad(InputDevice dev) {
        if (dev == null || dev.getId() < 0 || dev.isVirtual()) {
            return false;
        }
        int src = dev.getSources();
        boolean hasPadSrc = (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            || (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
        if (!hasPadSrc) {
            return false;
        }

        String name = dev.getName() != null ? dev.getName() : "";
        String lower = name.toLowerCase(Locale.ROOT);

        boolean knownController = false;
        for (String kw : KNOWN_REAL_KEYWORDS) {
            if (lower.contains(kw)) {
                knownController = true;
                break;
            }
        }
        if (!knownController) {
            for (String blocked : INTERNAL_BLACKLIST) {
                if (lower.contains(blocked)) {
                    return false;
                }
            }
        }

        boolean hasAxes = dev.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_JOYSTICK) != null
            && dev.getMotionRange(MotionEvent.AXIS_Y, InputDevice.SOURCE_JOYSTICK) != null;

        int keyCount = 0;
        boolean[] keys = dev.hasKeys(
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_START
        );
        if (keys != null) {
            for (boolean k : keys) {
                if (k) keyCount++;
            }
        }

        if (!hasAxes && keyCount < 2) {
            return false;
        }
        if (dev.getVendorId() == 0 && dev.getProductId() == 0 && !hasAxes) {
            return false;
        }
        return true;
    }

    public static boolean isRealGamepadEvent(KeyEvent event) {
        if (event == null) return false;
        return isRealPhysicalGamepad(InputDevice.getDevice(event.getDeviceId()));
    }

    public static boolean hasPhysicalGamepad() {
        for (int id : InputDevice.getDeviceIds()) {
            if (id < 0) continue;
            if (isRealPhysicalGamepad(InputDevice.getDevice(id))) {
                return true;
            }
        }
        return false;
    }

    public static String familyForDevice(InputDevice dev) {
        if (dev == null) return "ps";
        String name = dev.getName() != null ? dev.getName() : "";
        int vid = dev.getVendorId();
        int pid = dev.getProductId();
        String lower = name.toLowerCase(Locale.ROOT);
        if (vid == 0x045E || lower.contains("xbox") || lower.contains("x-box") || lower.contains("xinput")) {
            return "xbox";
        }
        if (vid == 0x054C || lower.contains("playstation") || lower.contains("dualshock")
            || lower.contains("dualsense") || lower.contains("wireless controller")) {
            if (pid == 0x0CE6 || pid == 0x0DF2 || lower.contains("dualsense")) return "ps5";
            if (pid == 0x05C4 || pid == 0x09CC || lower.contains("dualshock 4")) return "ps4";
            return "ps";
        }
        if (vid == 0x057E || lower.contains("nintendo") || lower.contains("pro controller") || lower.contains("joy-con")) {
            return "switch";
        }
        return "ps";
    }

    public static String detectConnectedPadFamily() {
        for (int id : InputDevice.getDeviceIds()) {
            if (id < 0) continue;
            InputDevice dev = InputDevice.getDevice(id);
            if (!isRealPhysicalGamepad(dev)) continue;
            return familyForDevice(dev);
        }
        return "ps";
    }

    public static String familyDisplayName(String family) {
        if ("xbox".equals(family)) return "Xbox";
        if ("ps5".equals(family)) return "DualSense (PS5)";
        if ("ps4".equals(family)) return "DualShock 4";
        if ("switch".equals(family)) return "Nintendo";
        return "PlayStation / Generic";
    }

    public static List<String> listConnectedControllers(boolean es) {
        List<String> out = new ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            if (id < 0) continue;
            InputDevice dev = InputDevice.getDevice(id);
            if (!isRealPhysicalGamepad(dev)) continue;
            String name = dev.getName() != null ? dev.getName() : (es ? "Mando gen\u00E9rico" : "Generic Controller");
            String vidPid = String.format(Locale.US, "%04x:%04x", dev.getVendorId(), dev.getProductId());
            String fam = familyDisplayName(familyForDevice(dev));
            out.add(name + " [" + vidPid + "] \u00B7 " + fam);
        }
        return out;
    }

    public static String resolvePromptStyle(String pref) {
        if (pref == null || pref.isEmpty() || "auto".equals(pref)) {
            String f = detectConnectedPadFamily();
            if ("xbox".equals(f)) return "xbox";
            if ("switch".equals(f)) return "switch";
            return "ps";
        }
        return pref.toLowerCase(Locale.ROOT);
    }

    public static String acceptGlyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "A";
        if ("switch".equals(s)) return "B";
        return "\u2715";
    }

    public static String backGlyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "B";
        if ("switch".equals(s)) return "A";
        return "\u25CB";
    }

    public static String l1Glyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "LB";
        if ("switch".equals(s)) return "L";
        return "L1";
    }

    public static String r1Glyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "RB";
        if ("switch".equals(s)) return "R";
        return "R1";
    }

    public static String l2Glyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "LT";
        if ("switch".equals(s)) return "ZL";
        return "L2";
    }

    public static String r2Glyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "RT";
        if ("switch".equals(s)) return "ZR";
        return "R2";
    }

    public static String startGlyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "MENU";
        if ("switch".equals(s)) return "+";
        return "OPTIONS";
    }

    public static String selectGlyph(String pref) {
        String s = resolvePromptStyle(pref);
        if ("xbox".equals(s)) return "VIEW";
        if ("switch".equals(s)) return "-";
        return "SHARE";
    }
}
