package com.forexpilot.aipro;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ForexPilotVisuals {

    public static final int COLOR_GOLD = Color.parseColor("#FFD23F");
    public static final int COLOR_CYAN = Color.parseColor("#00E5FF");
    public static final int COLOR_GREEN = Color.parseColor("#00E676");
    public static final int COLOR_RED = Color.parseColor("#FF1744");
    public static final int COLOR_TEXT_PRIMARY = Color.parseColor("#FFFFFF");
    public static final int COLOR_TEXT_MUTED = Color.parseColor("#E0E6ED");

    // Translucent glassmorphic card backgrounds
    public static final int CARD_BG_TRANSLUCENT = Color.argb(190, 10, 13, 22); // ~75% dark translucent navy/black
    public static final int CARD_BORDER_COLOR = Color.argb(45, 255, 255, 255); // 18% white subtle border
    public static final int PANEL_BG_TRANSLUCENT = Color.argb(205, 8, 11, 18); // ~80% dark translucent for signal panel

    public static float dp(Context context, float value) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        return value * dm.density;
    }

    public static void applyClearTextStyle(TextView tv, int color, float spSize, boolean bold) {
        if (tv == null) return;
        tv.setTextColor(color);
        tv.setTextSize(spSize);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL));
        tv.setShadowLayer(dp(tv.getContext(), 3f), 0f, dp(tv.getContext(), 1f), Color.BLACK);
    }

    public static FrameLayout wrapWithAiRobotBackdrop(Context context, View foregroundPage) {
        FrameLayout wrapper = new FrameLayout(context);
        wrapper.setBackgroundColor(Color.parseColor("#04060A"));

        AiRobotBackgroundView robotBg = new AiRobotBackgroundView(context);
        wrapper.addView(robotBg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        wrapper.addView(foregroundPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return wrapper;
    }

    /**
     * Ultra-smooth, subtle floating and breathing robot background view with darkening overlay.
     */
    public static class AiRobotBackgroundView extends View {
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF drawRect = new RectF();

        private Bitmap robotBitmap;
        private final Handler animHandler = new Handler(Looper.getMainLooper());
        private long startTime;
        private boolean running = false;

        private final Runnable tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                invalidate();
                animHandler.postDelayed(this, 16L); // Target smooth 60fps
            }
        };

        public AiRobotBackgroundView(Context context) {
            super(context);
            init(context);
        }

        public AiRobotBackgroundView(Context context, AttributeSet attrs) {
            super(context, attrs);
            init(context);
        }

        private void init(Context context) {
            int resId = context.getResources().getIdentifier(
                    "forexpilot_ai_robot", "drawable", context.getPackageName());
            if (resId != 0) {
                try {
                    robotBitmap = BitmapFactory.decodeResource(context.getResources(), resId);
                } catch (Exception ignored) {
                    robotBitmap = null;
                }
            }
            scrimPaint.setStyle(Paint.Style.FILL);
            // Darken slightly so text remains prominently readable
            scrimPaint.setColor(Color.argb(125, 3, 5, 10)); // ~50% dark tint overlay
            startTime = SystemClock.uptimeMillis();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            running = true;
            startTime = SystemClock.uptimeMillis();
            animHandler.removeCallbacks(tickRunnable);
            animHandler.post(tickRunnable);
        }

        @Override
        protected void onDetachedFromWindow() {
            running = false;
            animHandler.removeCallbacks(tickRunnable);
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float d = getResources().getDisplayMetrics().density;
            canvas.drawColor(Color.parseColor("#04060A"));

            long elapsed = SystemClock.uptimeMillis() - startTime;
            // Extremely slow, breathing cycle (frequency reduced for micro-movement)
            double tBreath = elapsed * 0.0009;
            double tDriftX = elapsed * 0.0006;
            double tDriftY = elapsed * 0.0005;

            if (robotBitmap != null && !robotBitmap.isRecycled()) {
                float bw = robotBitmap.getWidth();
                float bh = robotBitmap.getHeight();
                if (bw > 0f && bh > 0f) {
                    // Full aspect cover fill
                    float coverScale = Math.max((float) w / bw, (float) h / bh);
                    // Very subtle breathing oscillation (within +/- 0.75% range)
                    float breathScale = 1.0f + 0.0075f * (float) Math.sin(tBreath);
                    float scale = coverScale * breathScale;

                    float scaledW = bw * scale;
                    float scaledH = bh * scale;

                    // Micro drift (capped at 3dp max so text stays still relative to the art)
                    float driftX = (float) Math.sin(tDriftX) * (2.2f * d);
                    float driftY = (float) Math.cos(tDriftY) * (3.5f * d);

                    float left = (w - scaledW) * 0.5f + driftX;
                    // Position slightly weighted upward to leave torso grounding room
                    float top = (h - scaledH) * 0.45f + driftY;

                    drawRect.set(left, top, left + scaledW, top + scaledH);

                    // Smooth alpha modulation
                    int baseAlpha = 160 + (int) (12 * Math.sin(tBreath * 0.8));
                    bitmapPaint.setAlpha(Math.max(145, Math.min(185, baseAlpha)));

                    canvas.drawBitmap(robotBitmap, null, drawRect, bitmapPaint);
                }
            }

            // Darken scrim over robot
            canvas.drawRect(0f, 0f, w, h, scrimPaint);

            // Subtle dark radial vignette to keep corners and text edges very contrasty
            RadialGradient vignette = new RadialGradient(
                    w * 0.5f, h * 0.5f, Math.max(w, h) * 0.75f,
                    new int[]{Color.TRANSPARENT, Color.argb(90, 0, 0, 0), Color.argb(190, 2, 3, 6)},
                    new float[]{0.0f, 0.65f, 1.0f},
                    Shader.TileMode.CLAMP
            );
            vignettePaint.setShader(vignette);
            canvas.drawRect(0f, 0f, w, h, vignettePaint);
        }
    }

    public static final class FlagPairBadge extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private String baseCode = "EU";
        private String quoteCode = "US";

        public FlagPairBadge(Context context) {
            super(context);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(dp(context, 1f));
            borderPaint.setColor(0x55FFFFFF);

            textPaint.setColor(COLOR_TEXT_PRIMARY);
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        public void setPair(String pair) {
            if (pair == null || pair.trim().isEmpty()) {
                baseCode = "FX";
                quoteCode = "AI";
                invalidate();
                return;
            }
            String clean = pair.trim().toUpperCase(Locale.US).replace("/", "");
            if (clean.length() >= 6) {
                baseCode = clean.substring(0, 3);
                quoteCode = clean.substring(3, 6);
            } else {
                baseCode = clean;
                quoteCode = "FX";
            }
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int desiredW = (int) dp(getContext(), 46);
            int desiredH = (int) dp(getContext(), 20);
            setMeasuredDimension(
                    resolveSize(desiredW, widthMeasureSpec),
                    resolveSize(desiredH, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            float radius = dp(getContext(), 4);
            float gap = dp(getContext(), 2);
            float halfW = (w - gap) / 2f;

            drawMiniFlag(canvas, 0f, 0f, halfW, h, radius, baseCode);
            drawMiniFlag(canvas, halfW + gap, 0f, halfW, h, radius, quoteCode);
        }

        private void drawMiniFlag(Canvas canvas, float left, float top, float width, float height, float radius, String code) {
            RectF rect = new RectF(left, top, left + width, top + height);
            int save = canvas.save();
            canvas.clipRect(rect);

            bgPaint.setStyle(Paint.Style.FILL);
            stripePaint.setStyle(Paint.Style.FILL);

            if (code.startsWith("EUR") || code.startsWith("EU")) {
                bgPaint.setColor(0xFF1D4ED8);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFFACC15);
                canvas.drawCircle(rect.centerX(), rect.centerY(), Math.min(width, height) * 0.24f, stripePaint);
            } else if (code.startsWith("USD") || code.startsWith("US")) {
                bgPaint.setColor(0xFFF8FAFC);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFDC2626);
                float stripeH = height / 5f;
                for (int i = 0; i < 5; i += 2) {
                    canvas.drawRect(left, top + i * stripeH, left + width, top + (i + 1) * stripeH, stripePaint);
                }
                bgPaint.setColor(0xFF1E3A8A);
                canvas.drawRect(left, top, left + width * 0.45f, top + height * 0.55f, bgPaint);
            } else if (code.startsWith("GBP") || code.startsWith("GB")) {
                bgPaint.setColor(0xFF1E3A8A);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFFFFFFF);
                canvas.drawRect(left, rect.centerY() - height * 0.14f, left + width, rect.centerY() + height * 0.14f, stripePaint);
                canvas.drawRect(rect.centerX() - width * 0.14f, top, rect.centerX() + width * 0.14f, top + height, stripePaint);
                stripePaint.setColor(0xFFDC2626);
                canvas.drawRect(left, rect.centerY() - height * 0.08f, left + width, rect.centerY() + height * 0.08f, stripePaint);
                canvas.drawRect(rect.centerX() - width * 0.08f, top, rect.centerX() + width * 0.08f, top + height, stripePaint);
            } else if (code.startsWith("JPY") || code.startsWith("JP")) {
                bgPaint.setColor(0xFFF8FAFC);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFDC2626);
                canvas.drawCircle(rect.centerX(), rect.centerY(), Math.min(width, height) * 0.28f, stripePaint);
            } else if (code.startsWith("XAU") || code.startsWith("AU")) {
                bgPaint.setColor(0xFF3A2A08);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(COLOR_GOLD);
                canvas.drawCircle(rect.centerX(), rect.centerY(), Math.min(width, height) * 0.25f, stripePaint);
            } else {
                bgPaint.setColor(0xFF1F2937);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
            }

            bgPaint.setColor(0x55000000);
            canvas.drawRect(rect, bgPaint);

            String shortLabel = code.length() > 2 ? code.substring(0, 2) : code;
            textPaint.setTextSize(dp(getContext(), 7.5f));
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float textY = rect.centerY() - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(shortLabel, rect.centerX(), textY, textPaint);

            canvas.drawRoundRect(rect, radius, radius, borderPaint);
            canvas.restoreToCount(save);
        }
    }

    public static final class SparklineView extends View {
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path linePath = new Path();
        private final List<Double> values = new ArrayList<>();
        private int strokeColor = COLOR_GOLD;

        public SparklineView(Context context) {
            super(context);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);
            linePaint.setStrokeWidth(dp(context, 1.8f));
            linePaint.setColor(strokeColor);

            dotPaint.setStyle(Paint.Style.FILL);
            dotPaint.setColor(strokeColor);
        }

        public void setSeries(List<Double> series, int color) {
            values.clear();
            if (series != null) {
                for (Double d : series) {
                    if (d != null && !Double.isNaN(d) && !Double.isInfinite(d)) {
                        values.add(d);
                    }
                }
            }
            strokeColor = color != 0 ? color : COLOR_GOLD;
            linePaint.setColor(strokeColor);
            dotPaint.setColor(strokeColor);
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int desiredW = (int) dp(getContext(), 56);
            int desiredH = (int) dp(getContext(), 22);
            setMeasuredDimension(
                    resolveSize(desiredW, widthMeasureSpec),
                    resolveSize(desiredH, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f || values.isEmpty()) return;

            float padX = dp(getContext(), 3);
            float padY = dp(getContext(), 4);
            float drawW = Math.max(1f, w - padX * 2f);
            float drawH = Math.max(1f, h - padY * 2f);

            if (values.size() == 1) {
                float cy = padY + drawH * 0.5f;
                canvas.drawCircle(padX + drawW * 0.5f, cy, dp(getContext(), 2.5f), dotPaint);
                return;
            }

            double minVal = values.get(0);
            double maxVal = values.get(0);
            for (double v : values) {
                if (v < minVal) minVal = v;
                if (v > maxVal) maxVal = v;
            }
            double span = maxVal - minVal;

            linePath.reset();
            float lastX = padX;
            float lastY = padY + drawH * 0.5f;

            for (int i = 0; i < values.size(); i++) {
                float x = padX + (drawW * i) / (values.size() - 1f);
                float norm = span > 0.0 ? (float) ((values.get(i) - minVal) / span) : 0.5f;
                float y = padY + drawH * (1f - norm);
                if (i == 0) {
                    linePath.moveTo(x, y);
                } else {
                    linePath.lineTo(x, y);
                }
                lastX = x;
                lastY = y;
            }

            canvas.drawPath(linePath, linePaint);
            canvas.drawCircle(lastX, lastY, dp(getContext(), 2.5f), dotPaint);
        }
    }
}
