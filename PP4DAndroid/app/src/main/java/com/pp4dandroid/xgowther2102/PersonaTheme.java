package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class PersonaTheme {
    public final String id;
    public final int bg;
    public final int panel;
    public final int panelAlt;
    public final int border;
    public final int divider;
    public final int accent;
    public final int accentText;
    public final int accent2;
    public final int ivory;
    public final int text;
    public final int textMuted;
    public final int ok;
    public final int warn;
    public final int err;

    private PersonaTheme(String id, int bg, int panel, int panelAlt, int border, int divider,
                         int accent, int accentText, int accent2, int ivory,
                         int text, int textMuted, int ok, int warn, int err) {
        this.id = id;
        this.bg = bg;
        this.panel = panel;
        this.panelAlt = panelAlt;
        this.border = border;
        this.divider = divider;
        this.accent = accent;
        this.accentText = accentText;
        this.accent2 = accent2;
        this.ivory = ivory;
        this.text = text;
        this.textMuted = textMuted;
        this.ok = ok;
        this.warn = warn;
        this.err = err;
    }

    public static PersonaTheme byId(String id) {
        if ("velvet".equals(id)) {
            return new PersonaTheme("velvet",
                Color.parseColor("#080D1A"), Color.parseColor("#10192E"), Color.parseColor("#162340"),
                Color.parseColor("#25375C"), Color.parseColor("#1D2B4A"),
                Color.parseColor("#FDE047"), Color.parseColor("#0B0D14"), Color.parseColor("#38BDF8"),
                Color.parseColor("#F3F6FC"), Color.parseColor("#E8EEF8"), Color.parseColor("#8CA0C2"),
                Color.parseColor("#4ADE80"), Color.parseColor("#FBBF24"), Color.parseColor("#EF4444"));
        }
        if ("mono".equals(id)) {
            return new PersonaTheme("mono",
                Color.parseColor("#0A0A0C"), Color.parseColor("#131317"), Color.parseColor("#1C1C22"),
                Color.parseColor("#2E2E38"), Color.parseColor("#23232B"),
                Color.parseColor("#F2F2F5"), Color.parseColor("#0A0A0C"), Color.parseColor("#A1A1AA"),
                Color.parseColor("#F2F2F5"), Color.parseColor("#E4E4E7"), Color.parseColor("#8E8E98"),
                Color.parseColor("#4ADE80"), Color.parseColor("#FBBF24"), Color.parseColor("#EF4444"));
        }
        return new PersonaTheme("midnight",
            Color.parseColor("#0B0A10"), Color.parseColor("#14121A"), Color.parseColor("#1C1926"),
            Color.parseColor("#2E293D"), Color.parseColor("#242030"),
            Color.parseColor("#FFE01B"), Color.parseColor("#0B0A10"), Color.parseColor("#00D4FF"),
            Color.parseColor("#F5F3F0"), Color.parseColor("#EAE6F2"), Color.parseColor("#9A96A8"),
            Color.parseColor("#4ADE80"), Color.parseColor("#FBBF24"), Color.parseColor("#EF4444"));
    }

    private static Typeface sFontRegular;
    private static Typeface sFontMedium;
    private static Typeface sFontBold;
    private static Typeface sFontExtraBold;

    private static Typeface loadVarFont(Context ctx, int wght, Typeface fallback) {
        try {
            Typeface tf = new Typeface.Builder(ctx.getAssets(), "fonts/GoogleSansFlex.ttf")
                .setFontVariationSettings("'wght' " + wght)
                .build();
            if (tf != null) return tf;
        } catch (Throwable ignored) {
        }
        try {
            Typeface tf = Typeface.createFromAsset(ctx.getAssets(), "fonts/GoogleSansFlex.ttf");
            if (tf != null) return tf;
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    public static Typeface fontRegular(Context ctx) {
        if (sFontRegular == null) {
            sFontRegular = loadVarFont(ctx, 400, Typeface.DEFAULT);
        }
        return sFontRegular;
    }

    public static Typeface fontMedium(Context ctx) {
        if (sFontMedium == null) {
            sFontMedium = loadVarFont(ctx, 500, Typeface.DEFAULT);
        }
        return sFontMedium;
    }

    public static Typeface fontBold(Context ctx) {
        if (sFontBold == null) {
            sFontBold = loadVarFont(ctx, 700, Typeface.DEFAULT_BOLD);
        }
        return sFontBold;
    }

    public static Typeface fontExtraBold(Context ctx) {
        if (sFontExtraBold == null) {
            sFontExtraBold = loadVarFont(ctx, 800, Typeface.DEFAULT_BOLD);
        }
        return sFontExtraBold;
    }

    public static int dp(Context ctx, float value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    public GradientDrawable box(int fill, int stroke, int strokePx) {
        return boxRounded(fill, stroke, strokePx, 0f);
    }

    public GradientDrawable boxRounded(int fill, int stroke, int strokePx, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        d.setColor(fill);
        if (strokePx > 0) d.setStroke(strokePx, stroke);
        return d;
    }

    public LayerDrawable topAccentBox(Context ctx, int fill, int topColor) {
        return topAccentBorderBox(ctx, fill, border, topColor, 2.5f);
    }

    public LayerDrawable topAccentBorderBox(Context ctx, int fill, int borderColor, int topColor, float topDp) {
        GradientDrawable base = box(fill, borderColor, Math.max(1, dp(ctx, 1)));
        GradientDrawable bar = new GradientDrawable();
        bar.setShape(GradientDrawable.RECTANGLE);
        bar.setColor(topColor);
        LayerDrawable ld = new LayerDrawable(new android.graphics.drawable.Drawable[] { base, bar });
        int h = Math.max(2, dp(ctx, topDp));
        ld.setLayerInset(1, 0, 0, 0, -1);
        ld.setLayerGravity(1, Gravity.TOP | Gravity.FILL_HORIZONTAL);
        ld.setLayerHeight(1, h);
        return ld;
    }

    public StateListDrawable focusableButtonBg(Context ctx, int fill, int stroke, int focusStroke, float radiusDp) {
        float rad = dp(ctx, radiusDp);
        int sw = Math.max(1, dp(ctx, 1));
        int fsw = Math.max(2, dp(ctx, 2));
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[] { android.R.attr.state_pressed },
            boxRounded(Color.argb(235, Color.red(fill), Color.green(fill), Color.blue(fill)), focusStroke, fsw, rad));
        sld.addState(new int[] { android.R.attr.state_focused },
            boxRounded(fill, focusStroke, fsw, rad));
        sld.addState(new int[0], boxRounded(fill, stroke, sw, rad));
        return sld;
    }

    public View dividerH(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(divider);
        v.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1))));
        return v;
    }

    public TextView sectionHeader(Context ctx, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(accent);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(fontBold(ctx));
        tv.setLetterSpacing(0.10f);
        int p = dp(ctx, 2);
        tv.setPadding(p, dp(ctx, 10), p, dp(ctx, 4));
        return tv;
    }

    public TextView badge(Context ctx, String label, int bgColor, int fgColor) {
        return badge(ctx, label, bgColor, fgColor, 0);
    }

    public TextView badge(Context ctx, String label, int bgColor, int fgColor, int borderColor) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(fgColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setTypeface(fontBold(ctx));
        tv.setLetterSpacing(0.06f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
        tv.setBackground(boxRounded(bgColor, borderColor, borderColor != 0 ? Math.max(1, dp(ctx, 1)) : 0, dp(ctx, 2)));
        return tv;
    }

    public TextView actionButton(Context ctx, String label, boolean primary) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(primary ? accentText : text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(fontBold(ctx));
        tv.setLetterSpacing(0.07f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
        tv.setBackground(primary
            ? focusableButtonBg(ctx, accent, accent, ivory, 2f)
            : focusableButtonBg(ctx, panelAlt, border, accent2, 2f));
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    public TextView dangerButton(Context ctx, String label, boolean solid) {
        int crimson = Color.parseColor("#B51A2A");
        int dangerBorder = Color.parseColor("#FF4256");
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(solid ? Color.WHITE : dangerBorder);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(fontBold(ctx));
        tv.setLetterSpacing(0.07f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
        tv.setBackground(solid
            ? focusableButtonBg(ctx, crimson, dangerBorder, ivory, 2f)
            : focusableButtonBg(ctx, panelAlt, dangerBorder, ivory, 2f));
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }
}
