package com.forexpilot.aipro;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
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

import java.util.Locale;

/**
 * ForexPilot AI PRO - Visuals & Looping Robot Backdrop.
 * Uses transparent surfaces, high-contrast text colors, and a sleek/skinny
 * centered robot loop without bulky stretching or blue tinting.
 */
public final class ForexPilotVisuals {

    // Transparent surfaces so floating text sits directly over the robot
    public static final int COLOR_BG = Color.TRANSPARENT;
    public static final int COLOR_CARD = Color.TRANSPARENT;
    public static final int COLOR_BORDER = Color.TRANSPARENT;

    // High-contrast text & action colors for clear readability over the robot
    public static final int COLOR_GOLD = Color.parseColor("#FFD23F");
    public static final int COLOR_CYAN = Color.parseColor("#FFFFFF");
    public static final int COLOR_BUY = Color.parseColor("#18FF7A");
    public static final int COLOR_SELL = Color.parseColor("#FF5252");
    public static final int COLOR_TEXT_PRIMARY = Color.parseColor("#FFFFFF");
    public static final int COLOR_TEXT_MUTED = Color.parseColor("#D4D8E0");

    private ForexPilotVisuals() {
    }

    public static int dp(Context context, float value) {
        if (context == null) {
            return (int) value;
        }
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static void applyClearTextStyle(TextView tv, int color, float spSize, boolean bold) {
        if (tv == null) return;
        tv.setTextColor(color);
        tv.setTextSize(spSize);
        tv.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        tv.setBackgroundColor(Color.TRANSPARENT);
        tv.setShadowLayer(6f, 0f, 2f, Color.BLACK);
    }

    public static GradientDrawable createSurfaceDrawable(
            Context context, int fillColor, int strokeColor, int strokeDp, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(Color.TRANSPARENT);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    public static void pulseView(View target) {
        if (target == null) return;
        target.animate().cancel();
        target.setScaleX(0.96f);
        target.setScaleY(0.96f);
        target.animate()
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(240)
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
        applyClearTextStyle(badge, COLOR_GOLD, 11f, true);
        badge.setPadding(dp(context, 4f), dp(context, 2f), dp(context, 4f), dp(context, 2f));
        return badge;
    }

    public static void updateMtfProgressBadge(
            Context context, TextView badge, int completedSteps, int totalSteps, boolean scanning, boolean confirmed) {
        if (badge == null) return;
        int safeTotal = Math.max(1, totalSteps);
        int safeCompleted = Math.max(0, Math.min(completedSteps, safeTotal));
        badge.setText(String.format(Locale.US, "MTF %d/%d", safeCompleted, safeTotal));

        int textColor;
        if (confirmed) {
            textColor = COLOR_BUY;
        } else if (scanning) {
            textColor = COLOR_GOLD;
        } else {
            textColor = COLOR_TEXT_PRIMARY;
        }

        applyClearTextStyle(badge, textColor, 11f, true);
        pulseView(badge);
    }

    public static View createCardDivider(Context context) {
        View divider = new View(context);
        divider.setBackgroundColor(Color.argb(45, 255, 255, 255));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1f)));
        params.topMargin = dp(context, 6f);
        params.bottomMargin = dp(context, 6f);
        divider.setLayoutParams(params);
        return divider;
    }

    public static FrameLayout wrapWithAiRobotBackdrop(Context context, View foregroundPage) {
        FrameLayout wrapper = new FrameLayout(context);
        wrapper.setBackgroundColor(Color.BLACK);

        AiRobotBackgroundView robotBg = new AiRobotBackgroundView(context);
        wrapper.addView(robotBg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        wrapper.addView(foregroundPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return wrapper;
    }

    /**
     * Fast, clean looping ForexPilot AI Robot background with a sleek/skinny
     * centered fit and subtle natural float motion.
     */
    public static class AiRobotBackgroundView extends View {
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint robotStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint robotFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint eyePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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

            robotStrokePaint.setStyle(Paint.Style.STROKE);
            robotStrokePaint.setStrokeWidth(Math.max(1.5f, 1.4f * d));
            robotStrokePaint.setStrokeCap(Paint.Cap.ROUND);
            robotStrokePaint.setStrokeJoin(Paint.Join.ROUND);
            robotStrokePaint.setColor(Color.argb(120, 255, 210, 63));

            robotFillPaint.setStyle(Paint.Style.FILL);
            robotFillPaint.setColor(Color.argb(40, 20, 20, 24));

            eyePaint.setStyle(Paint.Style.FILL);
            eyePaint.setColor(Color.argb(190, 255, 210, 63));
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
            canvas.drawColor(Color.parseColor("#060608"));

            if (robotBitmap != null && !robotBitmap.isRecycled()) {
                float bw = robotBitmap.getWidth();
                float bh = robotBitmap.getHeight();
                if (bw > 0f && bh > 0f) {
                    // Slimmer/sleeker fit so the robot stays defined and unstretched
                    float fitScale = Math.min(w / bw, h / bh) * 1.12f;
                    float breathScale = 1.0f + 0.015f * (float) Math.sin(phase * 1.2f);
                    float scale = fitScale * breathScale;

                    float scaledW = bw * scale;
                    float scaledH = bh * scale;

                    float driftX = (float) Math.sin(phase * 0.8f) * (6f * d);
                    float driftY = (float) Math.cos(phase * 1.1f) * (10f * d);

                    float left = (w - scaledW) * 0.5f + driftX;
                    float top = (h - scaledH) * 0.5f + driftY;
                    drawRect.set(left, top, left + scaledW, top + scaledH);

                    int alpha = (int) (185 + 15 * (float) Math.sin(phase * 1.3f));
                    bitmapPaint.setAlpha(Math.max(160, Math.min(215, alpha)));
                    canvas.drawBitmap(robotBitmap, null, drawRect, bitmapPaint);
                }
            } else {
                drawFallbackSlimRobot(canvas, w, h, d);
            }
        }

        private void drawFallbackSlimRobot(Canvas canvas, int w, int h, float d) {
            float cx = w * 0.50f + (float) Math.sin(phase * 0.8f) * (6f * d);
            float cy = h * 0.48f + (float) Math.cos(phase * 1.1f) * (10f * d);

            float headW = Math.min(w * 0.24f, 96f * d);
            float headH = headW * 0.92f;
            float left = cx - headW * 0.5f;
            float top = cy - headH * 0.7f;
            RectF headRect = new RectF(left, top, left + headW, top + headH);

            float antTipY = top - 20f * d + (float) Math.sin(phase * 2.0f) * (3f * d);
            canvas.drawLine(cx, top, cx, antTipY, robotStrokePaint);
            canvas.drawCircle(cx, antTipY, 3.8f * d, eyePaint);

            canvas.drawRoundRect(headRect, 18f * d, 18f * d, robotFillPaint);
            canvas.drawRoundRect(headRect, 18f * d, 18f * d, robotStrokePaint);

            RectF visorRect = new RectF(
                    left + headW * 0.16f,
                    top + headH * 0.28f,
                    left + headW * 0.84f,
                    top + headH * 0.62f);
            canvas.drawRoundRect(visorRect, 8f * d, 8f * d, robotStrokePaint);

            float eyeY = visorRect.centerY();
            float leftEyeX = visorRect.left + visorRect.width() * 0.30f;
            float rightEyeX = visorRect.left + visorRect.width() * 0.70f;
            canvas.drawCircle(leftEyeX, eyeY, 4.2f * d, eyePaint);
            canvas.drawCircle(rightEyeX, eyeY, 4.2f * d, eyePaint);

            float neckTop = headRect.bottom;
            float neckBottom = neckTop + 12f * d;
            canvas.drawRect(cx - 10f * d, neckTop, cx + 10f * d, neckBottom, robotStrokePaint);

            float torsoW = headW * 1.18f;
            float torsoH = headH * 1.15f;
            RectF torsoRect = new RectF(
                    cx - torsoW * 0.5f,
                    neckBottom,
                    cx + torsoW * 0.5f,
                    neckBottom + torsoH);
            canvas.drawRoundRect(torsoRect, 20f * d, 20f * d, robotFillPaint);
            canvas.drawRoundRect(torsoRect, 20f * d, 20f * d, robotStrokePaint);
        }
    }
}
