package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

public final class PadPreviewView extends View {
    private PersonaTheme theme;
    private int mode;
    private int opacityPct;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF game = new RectF();

    public PadPreviewView(Context ctx, PersonaTheme theme, int mode, int opacityPct) {
        super(ctx);
        this.theme = theme;
        this.mode = mode;
        this.opacityPct = opacityPct;
        stroke.setStyle(Paint.Style.STROKE);
        txt.setTextAlign(Paint.Align.CENTER);
        txt.setTypeface(PersonaTheme.fontBold(ctx));
    }

    public void update(PersonaTheme theme, int mode, int opacityPct) {
        this.theme = theme;
        this.mode = mode;
        this.opacityPct = opacityPct;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        fill.setColor(theme.bg);
        canvas.drawRect(0, 0, w, h, fill);

        float pad = PersonaTheme.dp(getContext(), 8);
        float aw = w - pad * 2f, ah = h - pad * 2f;
        float aspect = 960f / 544f;
        float gw = ah * aspect, gh = ah;
        if (gw > aw) { gw = aw; gh = aw / aspect; }
        float gx = (w - gw) * 0.5f, gy = (h - gh) * 0.5f;
        game.set(gx, gy, gx + gw, gy + gh);

        fill.setColor(Color.parseColor("#13111C"));
        canvas.drawRect(game, fill);
        stroke.setStrokeWidth(Math.max(1.5f, PersonaTheme.dp(getContext(), 1)));
        stroke.setColor(theme.border);
        canvas.drawRect(game, stroke);

        int alpha = Math.max(40, Math.min(255, Math.round(opacityPct * 2.55f)));
        float sc = gh / 544f;

        if (mode == 3) {
            txt.setColor(theme.textMuted);
            txt.setTextSize(13f * getResources().getDisplayMetrics().scaledDensity);
            canvas.drawText("PAD: OFF", w * 0.5f, h * 0.5f, txt);
            return;
        }

        boolean showRing = (mode == 1 || mode == 2);
        if (showRing) {
            /* Outer Fever/Scratch guide ring */
            stroke.setColor(Color.argb(Math.min(180, alpha), 255, 224, 27));
            stroke.setStrokeWidth(Math.max(1.5f, 2f * sc));
            canvas.drawCircle(gx + 480f * sc, gy + 272f * sc, 420f * sc, stroke);
            stroke.setColor(Color.argb(Math.min(110, alpha), 255, 224, 27));
            canvas.drawCircle(gx + 480f * sc, gy + 272f * sc, 75f * sc, stroke);

            float[][] pts = {
                {102f, 88f}, {60f, 272f}, {102f, 456f},
                {858f, 88f}, {900f, 272f}, {858f, 456f}
            };
            String[] labels = { "\u25B2", "\u25C0", "\u25BC", "\u25B3", "\u25CB", "\u2715" };
            int[] cols = {
                Color.rgb(64, 224, 255), Color.rgb(64, 224, 255), Color.rgb(64, 224, 255),
                Color.rgb(255, 84, 184), Color.rgb(255, 84, 184), Color.rgb(255, 84, 184)
            };
            float rr = 50f * sc;
            txt.setTextSize(Math.max(10f, rr * 0.72f));
            for (int i = 0; i < pts.length; i++) {
                float cx = gx + pts[i][0] * sc, cy = gy + pts[i][1] * sc;
                int c = cols[i];
                fill.setColor(Color.argb(alpha / 5, Color.red(c), Color.green(c), Color.blue(c)));
                stroke.setColor(Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c)));
                canvas.drawCircle(cx, cy, rr, fill);
                canvas.drawCircle(cx, cy, rr, stroke);
                txt.setColor(Color.argb(alpha, 255, 255, 255));
                canvas.drawText(labels[i], cx, cy + rr * 0.26f, txt);
            }
            float scrR = 44f * sc;
            int gold = Color.rgb(255, 220, 64);
            fill.setColor(Color.argb(alpha / 6, 255, 220, 64));
            stroke.setColor(Color.argb(alpha, 255, 220, 64));
            for (float sx : new float[] { 240f, 720f }) {
                float cx = gx + sx * sc, cy = gy + 244f * sc;
                canvas.drawCircle(cx, cy, scrR, fill);
                canvas.drawCircle(cx, cy, scrR, stroke);
                txt.setTextSize(Math.max(9f, scrR * 0.45f));
                txt.setColor(gold);
                canvas.drawText("SCR", cx, cy + scrR * 0.16f, txt);
            }
            txt.setTextSize(Math.max(9f, 22f * sc));
            txt.setColor(theme.textMuted);
            canvas.drawText(mode == 1 ? "DUAL AUTO -> RING (DanceProcess state 11)" : "RING (960x544 exact)",
                w * 0.5f, gy + gh - 12f * sc, txt);
        } else {
            float btnR = gh * 0.072f, step = btnR * 1.92f;
            float dx = gx + gw * 0.15f, fx = gx + gw * 0.85f, cy = gy + gh * 0.62f;
            int cyan = Color.rgb(64, 224, 255), green = Color.rgb(80, 240, 144);
            float[][] dpad = { {dx, cy - step}, {dx, cy + step}, {dx - step, cy}, {dx + step, cy} };
            float[][] face = { {fx, cy - step}, {fx + step, cy}, {fx, cy + step}, {fx - step, cy} };
            stroke.setStrokeWidth(Math.max(1.5f, 2f * sc));
            for (float[] p : dpad) {
                fill.setColor(Color.argb(alpha / 5, Color.red(cyan), Color.green(cyan), Color.blue(cyan)));
                stroke.setColor(Color.argb(alpha, Color.red(cyan), Color.green(cyan), Color.blue(cyan)));
                canvas.drawCircle(p[0], p[1], btnR, fill);
                canvas.drawCircle(p[0], p[1], btnR, stroke);
            }
            for (float[] p : face) {
                fill.setColor(Color.argb(alpha / 5, Color.red(green), Color.green(green), Color.blue(green)));
                stroke.setColor(Color.argb(alpha, Color.red(green), Color.green(green), Color.blue(green)));
                canvas.drawCircle(p[0], p[1], btnR, fill);
                canvas.drawCircle(p[0], p[1], btnR, stroke);
            }
            stroke.setColor(Color.argb(alpha, 220, 228, 240));
            canvas.drawCircle(dx + step * 1.7f, gy + gh * 0.40f, gh * 0.095f, stroke);
            canvas.drawCircle(fx - step * 1.7f, gy + gh * 0.40f, gh * 0.095f, stroke);
            txt.setTextSize(Math.max(9f, 22f * sc));
            txt.setColor(theme.textMuted);
            canvas.drawText("CLASSIC GAMEPAD LAYOUT", w * 0.5f, gy + gh - 12f * sc, txt);
        }
    }
}
