package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.SparseIntArray;
import android.view.KeyEvent;
import java.util.Locale;

/**
 * 12-button physical gamepad remapper tailored to Persona 4: Dancing All Night (PS Vita).
 * Supports collision swapping, Nintendo A<->B / X<->Y preset, and runtime translation table.
 */
final class GamepadRemapper {
    private static final String PREFS_NAME = "pp4d_gp_remap";
    private static final String PREF_PREFIX = "gp_v1_";

    static final class ActionSlot {
        final int gameKeyCode;
        final String labelEs;
        final String labelEn;

        ActionSlot(int gameKeyCode, String labelEs, String labelEn) {
            this.gameKeyCode = gameKeyCode;
            this.labelEs = labelEs;
            this.labelEn = labelEn;
        }
    }

    static final ActionSlot[] SLOTS = new ActionSlot[] {
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_A,      "\u2715 Confirmar / Abajo-Der",  "\u2715 Confirm / Bottom-R"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_B,      "\u25CB Atr\u00E1s / Centro-Der", "\u25CB Back / Mid-R"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_X,      "\u25A1 Acci\u00F3n / Men\u00FA", "\u25A1 Action / Menu"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_Y,      "\u25B3 Arriba-Der",              "\u25B3 Top-R Note"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_L1,     "L Scratch Izq / Ant.",           "L Left Scratch / Prev"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_R1,     "R Scratch Der / Sig.",           "R Right Scratch / Next"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_L2,     "L2 Scratch Izq Alt.",            "L2 Left Scratch Alt."),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_R2,     "R2 Scratch Der Alt.",            "R2 Right Scratch Alt."),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_THUMBL, "L3 Stick Izquierdo",             "L3 Left Stick"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_THUMBR, "R3 Stick Derecho",               "R3 Right Stick"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_START,  "START Pausa / Men\u00FA",        "START Pause / Menu"),
        new ActionSlot(KeyEvent.KEYCODE_BUTTON_SELECT, "SELECT Opciones",                "SELECT Options")
    };

    static final int[] ASSIGNABLE_KEYS = new int[] {
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_L2,
        KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_THUMBL,
        KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_SELECT
    };

    static final class RuntimeTable {
        private final SparseIntArray physToGame = new SparseIntArray(16);

        int translate(int physicalKeyCode) {
            return physToGame.get(physicalKeyCode, physicalKeyCode);
        }

        boolean isRemapped(int physicalKeyCode) {
            return physToGame.indexOfKey(physicalKeyCode) >= 0
                && physToGame.get(physicalKeyCode) != physicalKeyCode;
        }
    }

    private GamepadRemapper() {}

    static boolean isSupportedButtonKey(int keyCode) {
        for (int k : ASSIGNABLE_KEYS) {
            if (k == keyCode) return true;
        }
        return false;
    }

    static int getPhysicalForAction(Context ctx, int gameKeyCode) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return p.getInt(PREF_PREFIX + gameKeyCode, gameKeyCode);
    }

    static void assignPhysicalToAction(Context ctx, int gameKeyCode, int newPhysKeyCode) {
        if (!isSupportedButtonKey(gameKeyCode) || !isSupportedButtonKey(newPhysKeyCode)) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int oldPhysOfTarget = p.getInt(PREF_PREFIX + gameKeyCode, gameKeyCode);

        SharedPreferences.Editor ed = p.edit();
        for (ActionSlot slot : SLOTS) {
            if (slot.gameKeyCode == gameKeyCode) continue;
            int curPhys = p.getInt(PREF_PREFIX + slot.gameKeyCode, slot.gameKeyCode);
            if (curPhys == newPhysKeyCode) {
                if (oldPhysOfTarget == slot.gameKeyCode) {
                    ed.remove(PREF_PREFIX + slot.gameKeyCode);
                } else {
                    ed.putInt(PREF_PREFIX + slot.gameKeyCode, oldPhysOfTarget);
                }
            }
        }
        if (newPhysKeyCode == gameKeyCode) {
            ed.remove(PREF_PREFIX + gameKeyCode);
        } else {
            ed.putInt(PREF_PREFIX + gameKeyCode, newPhysKeyCode);
        }
        ed.apply();
    }

    static void resetAll(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit();
        for (ActionSlot slot : SLOTS) {
            ed.remove(PREF_PREFIX + slot.gameKeyCode);
        }
        ed.apply();
    }

    static boolean isNintendoSwapped(Context ctx) {
        return getPhysicalForAction(ctx, KeyEvent.KEYCODE_BUTTON_A) == KeyEvent.KEYCODE_BUTTON_B
            && getPhysicalForAction(ctx, KeyEvent.KEYCODE_BUTTON_B) == KeyEvent.KEYCODE_BUTTON_A
            && getPhysicalForAction(ctx, KeyEvent.KEYCODE_BUTTON_X) == KeyEvent.KEYCODE_BUTTON_Y
            && getPhysicalForAction(ctx, KeyEvent.KEYCODE_BUTTON_Y) == KeyEvent.KEYCODE_BUTTON_X;
    }

    static void applyNintendoSwap(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = p.edit();
        if (isNintendoSwapped(ctx)) {
            ed.remove(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_A);
            ed.remove(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_B);
            ed.remove(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_X);
            ed.remove(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_Y);
        } else {
            ed.putInt(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B);
            ed.putInt(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_A);
            ed.putInt(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y);
            ed.putInt(PREF_PREFIX + KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_X);
        }
        ed.apply();
    }

    static int countCustomBindings(Context ctx) {
        if (ctx == null) return 0;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int n = 0;
        for (ActionSlot slot : SLOTS) {
            if (p.getInt(PREF_PREFIX + slot.gameKeyCode, slot.gameKeyCode) != slot.gameKeyCode) n++;
        }
        return n;
    }

    static RuntimeTable loadRuntimeTable(Context ctx) {
        RuntimeTable t = new RuntimeTable();
        if (ctx == null) return t;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        for (ActionSlot slot : SLOTS) {
            int phys = p.getInt(PREF_PREFIX + slot.gameKeyCode, slot.gameKeyCode);
            t.physToGame.put(phys, slot.gameKeyCode);
        }
        return t;
    }

    static String keyLabel(int keyCode, String style) {
        String s = style != null ? style.toLowerCase(Locale.ROOT) : "ps";
        boolean isPs = "ps".equals(s) || "ps3".equals(s) || "ps4".equals(s) || "ps5".equals(s);
        boolean isSwitch = "switch".equals(s);
        switch (keyCode) {
            case KeyEvent.KEYCODE_BUTTON_A:      return isPs ? "\u2715" : (isSwitch ? "B" : "A");
            case KeyEvent.KEYCODE_BUTTON_B:      return isPs ? "\u25CB" : (isSwitch ? "A" : "B");
            case KeyEvent.KEYCODE_BUTTON_X:      return isPs ? "\u25A1" : (isSwitch ? "Y" : "X");
            case KeyEvent.KEYCODE_BUTTON_Y:      return isPs ? "\u25B3" : (isSwitch ? "X" : "Y");
            case KeyEvent.KEYCODE_BUTTON_L1:     return isPs ? "L1" : (isSwitch ? "L" : "LB");
            case KeyEvent.KEYCODE_BUTTON_R1:     return isPs ? "R1" : (isSwitch ? "R" : "RB");
            case KeyEvent.KEYCODE_BUTTON_L2:     return isPs ? "L2" : (isSwitch ? "ZL" : "LT");
            case KeyEvent.KEYCODE_BUTTON_R2:     return isPs ? "R2" : (isSwitch ? "ZR" : "RT");
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return isPs || isSwitch ? "L3" : "LS";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return isPs || isSwitch ? "R3" : "RS";
            case KeyEvent.KEYCODE_BUTTON_START:  return isPs ? "START" : (isSwitch ? "+" : "Menu");
            case KeyEvent.KEYCODE_BUTTON_SELECT: return isPs ? "SELECT" : (isSwitch ? "-" : "View");
            default:                             return KeyEvent.keyCodeToString(keyCode);
        }
    }
}
