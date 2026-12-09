package com.forexpilot.aipro;

import android.animation.ValueAnimator;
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
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ForexPilot AI PRO - Custom Visual & Animation Components for Android.
 * Draws accurate rounded-rectangle flags for EUR, GBP, USD, JPY, NZD,
 * a rich gold bullion bar emblem for XAU, and a bright, fast-looping
 * ForexPilot AI Robot background with energetic motion and scan sweep.
 */
public final class ForexPilotVisuals {

    // Translucent Reference Palette so the robot background shines clearly
    public static final int COLOR_BG = Color.parseColor("#B8080D1A");
    public static final int COLOR_CARD = Color.parseColor("#B8111A30");
    public static final int COLOR_BORDER = Color.parseColor("#382A4B7C");
    public static final int COLOR_GOLD = Color.parseColor("#F5B800");
    public static final int COLOR_CYAN = Color.parseColor("#00E5FF");
    public static final int COLOR_BUY = Color.parseColor("#00E676");
    public static final int COLOR_SELL = Color.parseColor("#FF3D00");
    public static final int COLOR_TEXT_PRIMARY = Color.parseColor("#F4F8FF");
    public static final int COLOR_TEXT_MUTED = Color.parseColor("#9FB0C8");

    private ForexPilotVisuals() {
    }

    public static int dp(Context context, float value) {
        if (context == null) {
            return (int) value;
        }
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static GradientDrawable createSurfaceDrawable(
            Context context, int fillColor, int strokeColor, int strokeDp, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != 0 && strokeDp > 0) {
            drawable.setStroke(dp(context, strokeDp), strokeColor);
        }
        return drawable;
    }

    public static void pulseView(View target) {
        if (target == null) return;
        target.animate().cancel();
        target.setScaleX(0.95f);
        target.setScaleY(0.95f);
        target.animate()
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(260)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .start();
    }

    public static ValueAnimator startScanButtonBreath(final View scanButton) {
        if (scanButton == null) return null;
        ValueAnimator animator = ValueAnimator.ofFloat(0.985f, 1.015f);
        animator.setDuration(1400);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            float scale = (float) anim.getAnimatedValue();
            scanButton.setScaleX(scale);
            scanButton.setScaleY(scale);
        });
        animator.start();
        return animator;
    }

    public static TextView createMtfProgressBadge(Context context) {
        TextView badge = new TextView(context);
        badge.setText("MTF 0/6");
        badge.setTextSize(10f);
        badge.setTextColor(COLOR_CYAN);
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setPadding(dp(context, 8f), dp(context, 2f), dp(context, 8f), dp(context, 2f));
        badge.setBackground(createSurfaceDrawable(context, COLOR_CARD, COLOR_CYAN, 1, 10f));
        return badge;
    }

    public static void updateMtfProgressBadge(
            Context context, TextView badge, int completedSteps, int totalSteps, boolean scanning, boolean confirmed) {
        if (badge == null) return;
        int safeTotal = Math.max(1, totalSteps);
        int safeCompleted = Math.max(0, Math.min(completedSteps, safeTotal));
        badge.setText(String.format(Locale.US, "MTF %d/%d", safeCompleted, safeTotal));

        int textColor;
        int strokeColor;
        if (confirmed) {
            textColor = COLOR_BUY;
            strokeColor = COLOR_BUY;
        } else if (scanning) {
            textColor = COLOR_GOLD;
            strokeColor = COLOR_GOLD;
        } else {
            textColor = COLOR_CYAN;
            strokeColor = COLOR_CYAN;
        }

        badge.setTextColor(textColor);
        badge.setBackground(createSurfaceDrawable(context, COLOR_CARD, strokeColor, 1, 10f));
        pulseView(badge);
    }

    public static View createCardDivider(Context context) {
        View divider = new View(context);
        divider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1f)));
        params.topMargin = dp(context, 5f);
        params.bottomMargin = dp(context, 3f);
        divider.setLayoutParams(params);
        return divider;
    }

    public static FrameLayout wrapWithAiRobotBackdrop(Context context, View foregroundPage) {
        FrameLayout wrapper = new FrameLayout(context);
        // Keep wrapper transparent so AiRobotBackgroundView is clearly visible underneath
        wrapper.setBackgroundColor(Color.TRANSPARENT);

        AiRobotBackgroundView robotBg = new AiRobotBackgroundView(context);
        wrapper.addView(robotBg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        wrapper.addView(foregroundPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return wrapper;
    }

    /**
     * Fast, bright looping ForexPilot AI Robot background.
     * Motion speed boosted to 0.08f (~2x faster drift and breathing cycles)
     * with high-visibility robot rendering and rapid horizontal scan sweep.
     */
    public static class AiRobotBackgroundView extends View {
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint scanLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint robotStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint robotFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint eyePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wavePath = new Path();
        private final RectF drawRect = new RectF();

        private Bitmap robotBitmap;
        private final Handler animHandler = new Handler(Looper.getMainLooper());
        private float phase = 0f;
        private boolean running = false;

        private final Runnable tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                phase += 0.08f;
                if (phase > (float) (Math.PI * 200.0)) {
                    phase = 0f;
                }
                invalidate();
                animHandler.postDelayed(this, 28L);
            }
        };

        public AiRobotBackgroundView(Context context) {
            super(context);
            float d = context.getResources().getDisplayMetrics().density;

            int resId = context.getResources().getIdentifier(
                    "forexpilot_ai_robot", "drawable", context.getPackageName());
            if (resId != 0) {
                try {
                    robotBitmap = BitmapFactory.decodeResource(context.getResources(), resId);
                } catch (Exception ignored) {
                    robotBitmap = null;
                }
            }

            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setStrokeWidth(Math.max(1f, 0.8f * d));
            gridPaint.setColor(Color.argb(24, 0, 229, 255));

            scanLinePaint.setStyle(Paint.Style.FILL);

            robotStrokePaint.setStyle(Paint.Style.STROKE);
            robotStrokePaint.setStrokeWidth(Math.max(1.5f, 1.4f * d));
            robotStrokePaint.setStrokeCap(Paint.Cap.ROUND);
            robotStrokePaint.setStrokeJoin(Paint.Join.ROUND);
            robotStrokePaint.setColor(Color.argb(95, 245, 184, 0));

            robotFillPaint.setStyle(Paint.Style.FILL);
            robotFillPaint.setColor(Color.argb(45, 17, 26, 48));

            eyePaint.setStyle(Paint.Style.FILL);
            eyePaint.setColor(Color.argb(165, 0, 229, 255));

            wavePaint.setStyle(Paint.Style.STROKE);
            wavePaint.setStrokeWidth(Math.max(1.5f, 1.3f * d));
            wavePaint.setStrokeCap(Paint.Cap.ROUND);
            wavePaint.setColor(Color.argb(72, 0, 230, 118));
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            running = true;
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

            // Clean dark base without heavy blue wash
            canvas.drawColor(Color.parseColor("#070B14"));

            if (robotBitmap != null && !robotBitmap.isRecycled()) {
                float bw = robotBitmap.getWidth();
                float bh = robotBitmap.getHeight();
                if (bw > 0f && bh > 0f) {
                    float baseScale = Math.max(w / bw, h / bh);
                    float breathScale = 1.03f + 0.025f * (float) Math.sin(phase * 1.2f);
                    float scale = baseScale * breathScale;

                    float scaledW = bw * scale;
                    float scaledH = bh * scale;

                    float driftX = (float) Math.sin(phase * 0.9f) * (12f * d);
                    float driftY = (float) Math.cos(phase * 1.1f) * (10f * d);

                    float left = (w - scaledW) * 0.5f + driftX;
                    float top = (h - scaledH) * 0.5f + driftY;
                    drawRect.set(left, top, left + scaledW, top + scaledH);

                    // Bright, clear robot visibility
                    int alpha = (int) (175 + 20 * (float) Math.sin(phase * 1.4f));
                    bitmapPaint.setAlpha(Math.max(145, Math.min(210, alpha)));
                    canvas.drawBitmap(robotBitmap, null, drawRect, bitmapPaint);
                }
            } else {
                drawFallbackVectorRobot(canvas, w, h, d);
            }

            float step = 36f * d;
            float gridShiftX = ((phase * 12f * d) % step);
            for (float x = -step + gridShiftX; x < w + step; x += step) {
                canvas.drawLine(x, 0, x, h, gridPaint);
            }
            for (float y = 0; y < h; y += step) {
                canvas.drawLine(0, y, w, y, gridPaint);
            }

            float glowCx = w * 0.5f;
            float glowCy = h * 0.48f;
            float auraRadius = Math.min(w, h) * (0.44f + 0.05f * (float) Math.sin(phase * 1.6f));
            RadialGradient aura = new RadialGradient(
                    glowCx, glowCy, auraRadius,
                    new int[]{
                            Color.argb(38, 0, 229, 255),
                            Color.argb(24, 245, 184, 0),
                            Color.argb(0, 7, 11, 20)
                    },
                    new float[]{0f, 0.58f, 1f},
                    Shader.TileMode.CLAMP);
            glowPaint.setShader(aura);
            canvas.drawCircle(glowCx, glowCy, auraRadius, glowPaint);

            float loopProgress = (phase * 0.35f) % 1.0f;
            if (loopProgress < 0f) loopProgress += 1.0f;
            float bandH = 34f * d;
            float scanY = -bandH + loopProgress * (h + bandH * 2f);
            LinearGradient scanGrad = new LinearGradient(
                    0f, scanY - bandH * 0.5f, 0f, scanY + bandH * 0.5f,
                    new int[]{
                            Color.argb(0, 0, 229, 255),
                            Color.argb(52, 0, 229, 255),
                            Color.argb(0, 0, 229, 255)
                    },
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP);
            scanLinePaint.setShader(scanGrad);
            canvas.drawRect(0f, scanY - bandH * 0.5f, w, scanY + bandH * 0.5f, scanLinePaint);
        }

        private void drawFallbackVectorRobot(Canvas canvas, int w, int h, float d) {
            float cx = w * 0.50f + (float) Math.sin(phase * 0.6f) * (10f * d);
            float cy = h * 0.46f + (float) Math.cos(phase * 0.8f) * (12f * d);

            wavePath.reset();
            float waveBaseY = h * 0.52f;
            int segments = 32;
            for (int i = 0; i <= segments; i++) {
                float t = i / (float) segments;
                float wx = t * w;
                float wy = waveBaseY
                        + (float) Math.sin(t * Math.PI * 3.0 + phase * 1.4f) * (18f * d)
                        + (float) Math.cos(t * Math.PI * 5.0 - phase) * (7f * d);
                if (i == 0) wavePath.moveTo(wx, wy);
                else wavePath.lineTo(wx, wy);
            }
            canvas.drawPath(wavePath, wavePaint);

            float headW = Math.min(w * 0.34f, 132f * d);
            float headH = headW * 0.78f;
            float left = cx - headW * 0.5f;
            float top = cy - headH * 0.65f;
            RectF headRect = new RectF(left, top, left + headW, top + headH);

            float antTipY = top - 22f * d + (float) Math.sin(phase * 2.2f) * (3f * d);
            canvas.drawLine(cx, top, cx, antTipY, robotStrokePaint);
            canvas.drawCircle(cx, antTipY, 4.2f * d, eyePaint);

            canvas.drawRoundRect(headRect, 22f * d, 22f * d, robotFillPaint);
            canvas.drawRoundRect(headRect, 22f * d, 22f * d, robotStrokePaint);

            RectF visorRect = new RectF(
                    left + headW * 0.14f,
                    top + headH * 0.24f,
                    left + headW * 0.86f,
                    top + headH * 0.64f);
            canvas.drawRoundRect(visorRect, 10f * d, 10f * d, robotFillPaint);
            canvas.drawRoundRect(visorRect, 10f * d, 10f * d, robotStrokePaint);

            float blinkScale = 0.75f + 0.25f * (float) Math.sin(phase * 1.8f);
            float eyeY = visorRect.centerY();
            float leftEyeX = visorRect.left + visorRect.width() * 0.28f;
            float rightEyeX = visorRect.left + visorRect.width() * 0.72f;
            float eyeRx = 8f * d;
            float eyeRy = 5.5f * d * blinkScale;

            canvas.drawOval(new RectF(leftEyeX - eyeRx, eyeY - eyeRy, leftEyeX + eyeRx, eyeY + eyeRy), eyePaint);
            canvas.drawOval(new RectF(rightEyeX - eyeRx, eyeY - eyeRy, rightEyeX + eyeRx, eyeY + eyeRy), eyePaint);

            float neckTop = headRect.bottom;
            float neckBottom = neckTop + 14f * d;
            canvas.drawRect(cx - 14f * d, neckTop, cx + 14f * d, neckBottom, robotFillPaint);
            canvas.drawRect(cx - 14f * d, neckTop, cx + 14f * d, neckBottom, robotStrokePaint);

            float shoulderW = headW * 1.48f;
            float shoulderH = headH * 0.72f;
            RectF torsoRect = new RectF(
                    cx - shoulderW * 0.5f,
                    neckBottom,
                    cx + shoulderW * 0.5f,
                    neckBottom + shoulderH);
            canvas.drawRoundRect(torsoRect, 26f * d, 26f * d, robotFillPaint);
            canvas.drawRoundRect(torsoRect, 26f * d, 26f * d, robotStrokePaint);

            float coreR = 11f * d + 2f * d * (float) Math.sin(phase * 2.5f);
            canvas.drawCircle(cx, torsoRect.centerY(), coreR, robotStrokePaint);
            canvas.drawCircle(cx, torsoRect.centerY(), coreR * 0.45f, eyePaint);
        }
    }

    /**
     * Crisp twin flag/gold-bar emblems using explicit canvas transforms (no nested save/restore bugs).
     */
    public static class FlagPairBadge extends View {
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String pair = "EUR/USD";

        public FlagPairBadge(Context context) {
            super(context);
            float d = context.getResources().getDisplayMetrics().density;
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(Math.max(1.2f, 1.2f * d));
            borderPaint.setColor(Color.argb(170, 255, 255, 255));

            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.BUTT);
        }

        public void setPair(String pairSymbol) {
            if (pairSymbol != null && !pairSymbol.trim().isEmpty()) {
                this.pair = pairSymbol.trim().toUpperCase(Locale.US);
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float d = getResources().getDisplayMetrics().density;
            float badgeH = Math.min(h * 0.78f, 18f * d);
            float badgeW = badgeH * 1.42f;
            float cy = h * 0.5f;
            float top = cy - badgeH * 0.5f;
            float bottom = cy + badgeH * 0.5f;

            float left1 = 1.5f * d;
            float right1 = left1 + badgeW;
            float left2 = Math.min(w - badgeW - 1.5f * d, left1 + badgeW * 0.68f);
            float right2 = left2 + badgeW;

            String base = "EUR";
            String quote = "USD";
            String[] parts = pair.split("/");
            if (parts.length == 2) {
                base = parts[0].trim();
                quote = parts[1].trim();
            }

            drawFlagRect(canvas, left1, top, right1, bottom, base, d);
            drawFlagRect(canvas, left2, top, right2, bottom, quote, d);
        }

        private void drawFlagRect(Canvas canvas, float left, float top, float right, float bottom, String code, float d) {
            float fw = right - left;
            float fh = bottom - top;
            float radius = Math.min(fw, fh) * 0.22f;

            fillPaint.setShader(null);
            fillPaint.setColor(COLOR_BG);
            canvas.drawRoundRect(new RectF(left - 1f * d, top - 1f * d, right + 1f * d, bottom + 1f * d),
                    radius + 1f * d, radius + 1f * d, fillPaint);

            if ("EUR".equals(code)) {
                fillPaint.setColor(Color.parseColor("#003399"));
                canvas.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, fillPaint);

                fillPaint.setColor(Color.parseColor("#FFCC00"));
                float cx = (left + right) * 0.5f;
                float cy = (top + bottom) * 0.5f;
                float sr = Math.min(fw, fh) * 0.28f;
                for (int i = 0; i < 8; i++) {
                    double angle = (Math.PI * 2.0 * i) / 8.0;
                    float sx = cx + (float) Math.cos(angle) * sr;
                    float sy = cy + (float) Math.sin(angle) * sr;
                    canvas.drawCircle(sx, sy, Math.max(1.0f, 1.15f * d), fillPaint);
                }
            } else if ("GBP".equals(code)) {
                fillPaint.setColor(Color.parseColor("#012169"));
                canvas.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, fillPaint);

                float cx = (left + right) * 0.5f;
                float cy = (top + bottom) * 0.5f;

                strokePaint.setColor(Color.WHITE);
                strokePaint.setStrokeWidth(Math.max(1.5f, 2.2f * d));
                canvas.drawLine(left + 1f * d, top + 1f * d, right - 1f * d, bottom - 1f * d, strokePaint);
                canvas.drawLine(right - 1f * d, top + 1f * d, left + 1f * d, bottom - 1f * d, strokePaint);

                strokePaint.setColor(Color.parseColor("#C8102E"));
                strokePaint.setStrokeWidth(Math.max(1.0f, 1.1f * d));
                canvas.drawLine(left + 1f * d, top + 1f * d, right - 1f * d, bottom - 1f * d, strokePaint);
                canvas.drawLine(right - 1f * d, top + 1f * d, left + 1f * d, bottom - 1f * d, strokePaint);

                float armW = Math.max(2.0f, fh * 0.34f);
                float redW = Math.max(1.2f, fh * 0.20f);

                fillPaint.setColor(Color.WHITE);
                canvas.drawRect(left, cy - armW * 0.5f, right, cy + armW * 0.5f, fillPaint);
                canvas.drawRect(cx - armW * 0.5f, top, cx + armW * 0.5f, bottom, fillPaint);

                fillPaint.setColor(Color.parseColor("#C8102E"));
                canvas.drawRect(left, cy - redW * 0.5f, right, cy + redW * 0.5f, fillPaint);
                canvas.drawRect(cx - redW * 0.5f, top, cx + redW * 0.5f, bottom, fillPaint);
            } else if ("JPY".equals(code)) {
                fillPaint.setColor(Color.WHITE);
                canvas.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, fillPaint);

                fillPaint.setColor(Color.parseColor("#BC002D"));
                float cx = (left + right) * 0.5f;
                float cy = (top + bottom) * 0.5f;
                canvas.drawCircle(cx, cy, Math.min(fw, fh) * 0.28f, fillPaint);
            } else if ("XAU".equals(code)) {
                LinearGradient barGrad = new LinearGradient(
                        left, top, right, bottom,
                        new int[]{
                                Color.parseColor("#FFF099"),
                                Color.parseColor("#F5B800"),
                                Color.parseColor("#B57C00")
                        },
                        new float[]{0f, 0.52f, 1f},
                        Shader.TileMode.CLAMP);
                fillPaint.setShader(barGrad);
                canvas.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, fillPaint);
                fillPaint.setShader(null);

                strokePaint.setColor(Color.argb(170, 255, 248, 190));
                strokePaint.setStrokeWidth(Math.max(1.0f, 1.0f * d));
                canvas.drawRoundRect(
                        new RectF(left + 2.2f * d, top + 2.2f * d, right - 2.2f * d, bottom - 2.2f * d),
                        Math.max(1.5f, radius * 0.6f), Math.max(1.5f, radius * 0.6f), strokePaint);
            } else if ("NZD".equals(code)) {
                fillPaint.setColor(Color.parseColor("#00247D"));
                canvas.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, fillPaint);

                float starX = left + fw * 0.72f;
                float cy = (top + bottom) * 0.5f;
                fillPaint.setColor(Color.parseColor("#CC142B"));
                canvas.drawCircle(starX, cy - fh * 0.18f, Math.max(1.1f, 1.2f * d), fillPaint);
                canvas.drawCircle(starX, cy + fh * 0.20f, Math.max(1.1f, 1.2f * d), fillPaint);
            } else {
                int stripes = 7;
                float stripeH = fh / stripes;
                for (int i = 0; i < stripes; i++) {
                    fillPaint.setColor(i % 2 == 0 ? Color.parseColor("#B22234") : Color.WHITE);
                    float sy1 = top + i * stripeH;
                    float sy2 = top + (i + 1) * stripeH;
                    canvas.drawRect(left, sy1, right, sy2, fillPaint);
                }
                fillPaint.setColor(Color.parseColor("#3C3B6E"));
                canvas.drawRect(left, top, left + fw * 0.48f, top + fh * 0.56f, fillPaint);
            }

            canvas.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, borderPaint);
        }
    }

    public static class SparklineView extends View {
        private final List<Double> values = new ArrayList<>();
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path sparkPath = new Path();
        private int strokeColor = COLOR_BUY;

        public SparklineView(Context context) {
            super(context);
            float density = context.getResources().getDisplayMetrics().density;
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(2f, 1.8f * density));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);

            dotPaint.setStyle(Paint.Style.FILL);
        }

        public void setSeries(List<Double> series, int color) {
            values.clear();
            if (series != null) {
                for (Double item : series) {
                    if (item != null && !Double.isNaN(item) && !Double.isInfinite(item)) {
                        values.add(item);
                    }
                }
            }
            strokeColor = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int count = values.size();
            if (count < 2) return;

            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < count; i++) {
                double v = values.get(i);
                if (v < min) min = v;
                if (v > max) max = v;
            }
            if (!Double.isFinite(min) || !Double.isFinite(max)) return;

            double span = (max - min) == 0.0 ? 1.0 : (max - min);

            linePaint.setColor(strokeColor);
            dotPaint.setColor(strokeColor);
            sparkPath.reset();

            float density = getResources().getDisplayMetrics().density;
            float pad = 2.5f * density;
            float usableW = Math.max(1f, w - pad * 2f);
            float usableH = Math.max(1f, h - pad * 2f);

            float lastX = pad;
            float lastY = h - pad;

            for (int i = 0; i < count; i++) {
                float x = (i / (float) (count - 1)) * usableW + pad;
                float norm = (float) ((values.get(i) - min) / span);
                float y = h - pad - norm * usableH;
                if (i == 0) {
                    sparkPath.moveTo(x, y);
                } else {
                    sparkPath.lineTo(x, y);
                }
                lastX = x;
                lastY = y;
            }

            canvas.drawPath(sparkPath, linePaint);
            canvas.drawCircle(lastX, lastY, Math.max(2.5f, 2.6f * density), dotPaint);
        }
    }
}
