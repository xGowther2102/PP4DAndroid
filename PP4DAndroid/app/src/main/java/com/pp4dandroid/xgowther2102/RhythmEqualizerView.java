package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;

public final class RhythmEqualizerView extends View {
    private static final int BAR_COUNT = 16;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boxRect = new RectF();
    private final RectF barRect = new RectF();

    private int accentColor = 0xFFFFE01B;
    private int accent2Color = 0xFF00D4FF;
    private String telemetry = "VULKAN · 60 FPS";
    private float phase = 0f;
    private boolean running = false;
    private boolean barsOnly = false;
    private boolean playing = true;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            phase += 0.24f;
            invalidate();
            postDelayed(this, 42);
        }
    };

    public RhythmEqualizerView(Context ctx, PersonaTheme theme) {
        super(ctx);
        applyTheme(theme);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, PersonaTheme.dp(ctx, 1)));
        textPaint.setTypeface(Typeface.MONOSPACE);
        textPaint.setTextSize(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 9.5f, ctx.getResources().getDisplayMetrics()));
    }

    public void applyTheme(PersonaTheme theme) {
        accentColor = theme.accent;
        accent2Color = theme.accent2;
        bgPaint.setColor(0xEE0E0D16);
        borderPaint.setColor(theme.border);
        textPaint.setColor(theme.textMuted);
        invalidate();
    }

    public void setTelemetry(String text) {
        telemetry = (text != null) ? text : "";
        invalidate();
    }

    public void setBarsOnly(boolean barsOnly) {
        this.barsOnly = barsOnly;
        invalidate();
    }

    public void setPlaying(boolean playing) {
        this.playing = playing;
        updateRunning();
        invalidate();
    }

    private void updateRunning() {
        boolean shouldRun = playing && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE;
        if (shouldRun && !running) {
            running = true;
            removeCallbacks(tick);
            post(tick);
        } else if (!shouldRun && running) {
            running = false;
            removeCallbacks(tick);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateRunning();
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateRunning();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateRunning();
    }

    private static int blendColor(int a, int b, float t) {
        int r = Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.rgb(r, g, bl);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (barsOnly) {
            int nBars = 8;
            float barW = Math.max(2f, PersonaTheme.dp(getContext(), 2.6f));
            float gap = Math.max(1.5f, (w - nBars * barW) / (nBars + 1));
            float availH = Math.max(4f, h - PersonaTheme.dp(getContext(), 4));
            float cy = h * 0.5f;
            for (int i = 0; i < nBars; i++) {
                float t = (float) i / (nBars - 1);
                float env = 0.45f + 0.55f * (float) Math.sin(t * Math.PI);
                float wave = playing
                    ? (0.50f + 0.50f * (float) Math.sin(phase * (1.0f + (i % 3) * 0.22f) + i * 0.85f))
                    : 0.16f;
                float bh = Math.max(PersonaTheme.dp(getContext(), 3), availH * env * (0.20f + 0.80f * wave));
                float x = gap + i * (barW + gap);
                barRect.set(x, cy - bh * 0.5f, x + barW, cy + bh * 0.5f);
                barPaint.setColor(blendColor(accentColor, accent2Color, t));
                canvas.drawRoundRect(barRect, barW * 0.5f, barW * 0.5f, barPaint);
            }
            return;
        }

        float inset = Math.max(1f, borderPaint.getStrokeWidth() * 0.5f);
        float rad = PersonaTheme.dp(getContext(), 2);
        boxRect.set(inset, inset, w - inset, h - inset);
        canvas.drawRoundRect(boxRect, rad, rad, bgPaint);
        canvas.drawRoundRect(boxRect, rad, rad, borderPaint);

        float padX = PersonaTheme.dp(getContext(), 10);
        float padY = PersonaTheme.dp(getContext(), 7);
        float availH = Math.max(4f, h - padY * 2f);
        float barW = Math.max(2f, PersonaTheme.dp(getContext(), 2.4f));
        float barGap = PersonaTheme.dp(getContext(), 2.2f);
        float eqW = BAR_COUNT * barW + (BAR_COUNT - 1) * barGap;

        float cy = h * 0.5f;
        for (int i = 0; i < BAR_COUNT; i++) {
            float t = (float) i / (BAR_COUNT - 1);
            float env = 0.45f + 0.55f * (float) Math.sin(t * Math.PI);
            float wave = playing
                ? (0.52f + 0.48f * (float) Math.sin(phase * (1.0f + (i % 3) * 0.18f) + i * 0.72f))
                : 0.18f;
            float bh = Math.max(PersonaTheme.dp(getContext(), 3), availH * env * (0.28f + 0.72f * wave));
            float x = padX + i * (barW + barGap);
            barRect.set(x, cy - bh * 0.5f, x + barW, cy + bh * 0.5f);
            barPaint.setColor(blendColor(accentColor, accent2Color, t));
            canvas.drawRoundRect(barRect, barW * 0.5f, barW * 0.5f, barPaint);
        }

        float textX = padX + eqW + PersonaTheme.dp(getContext(), 12);
        float maxTextW = Math.max(0f, w - textX - padX);
        if (maxTextW > 12f && !telemetry.isEmpty()) {
            android.text.TextPaint tp = new android.text.TextPaint(textPaint);
            CharSequence fitted = TextUtils.ellipsize(telemetry, tp, maxTextW, TextUtils.TruncateAt.END);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseY = cy - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(fitted, 0, fitted.length(), textX, baseY, textPaint);
        }
    }
}
