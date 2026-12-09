package com.forexpilot.aipro;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class ForexPilotVisuals {

    // Signal & chart status colors
    public static final int COLOR_BUY = Color.parseColor("#00C853");
    public static final int COLOR_SELL = Color.parseColor("#FF1744");
    public static final int COLOR_ACTIVE = Color.parseColor("#2979FF");
    public static final int COLOR_NEUTRAL = Color.parseColor("#90A4AE");
    public static final int COLOR_DIVIDER = Color.parseColor("#26FFFFFF");
    public static final int COLOR_CARD_BG = Color.parseColor("#141A26");
    public static final int COLOR_ROBOT_PRIMARY = Color.parseColor("#38BDF8");
    public static final int COLOR_ROBOT_ACCENT = Color.parseColor("#00E676");

    private ForexPilotVisuals() {
        // Utility class
    }

    /**
     * Gentle breathing scale/alpha loop for the scan CTA button.
     */
    public static void startScanButtonBreath(final View scanButton) {
        if (scanButton == null) return;

        runOnUiThread(scanButton, () -> {
            scanButton.clearAnimation();
            scanButton.setScaleX(1.0f);
            scanButton.setScaleY(1.0f);
            scanButton.setAlpha(1.0f);

            ObjectAnimator scaleX = ObjectAnimator.ofFloat(scanButton, View.SCALE_X, 1.0f, 1.04f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(scanButton, View.SCALE_Y, 1.0f, 1.04f);
            ObjectAnimator alpha = ObjectAnimator.ofFloat(scanButton, View.ALPHA, 1.0f, 0.88f);

            ObjectAnimator[] animators = new ObjectAnimator[]{scaleX, scaleY, alpha};
            for (ObjectAnimator anim : animators) {
                anim.setDuration(1100L);
                anim.setRepeatCount(ValueAnimator.INFINITE);
                anim.setRepeatMode(ValueAnimator.REVERSE);
            }

            AnimatorSet set = new AnimatorSet();
            set.playTogether(scaleX, scaleY, alpha);
            set.start();
        });
    }

    /**
     * One-shot pulse animation for highlighting views on interaction or signal updates.
     */
    public static void pulseView(final View target) {
        if (target == null) return;

        runOnUiThread(target, () -> {
            ObjectAnimator scaleX = ObjectAnimator.ofFloat(target, View.SCALE_X, 1.0f, 1.08f, 1.0f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(target, View.SCALE_Y, 1.0f, 1.08f, 1.0f);
            scaleX.setDuration(260L);
            scaleY.setDuration(260L);

            AnimatorSet set = new AnimatorSet();
            set.playTogether(scaleX, scaleY);
            set.start();
        });
    }

    /**
     * Creates a compact pill badge showing multi-timeframe (MTF) scan progress.
     */
    public static TextView createMtfProgressBadge(Context context) {
        TextView badge = new TextView(context);
        badge.setText("MTF 0/0");
        badge.setTextSize(11f);
        badge.setTextColor(Color.WHITE);
        badge.setGravity(Gravity.CENTER);
        badge.setSingleLine(true);

        int hPad = dp(context, 10);
        int vPad = dp(context, 4);
        badge.setPadding(hPad, vPad, hPad, vPad);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 12));
        bg.setColor(COLOR_NEUTRAL);
        badge.setBackground(bg);

        return badge;
    }

    /**
     * Updates an existing MTF progress badge with completed/total timeframe counts.
     */
    public static void updateMtfProgressBadge(final TextView badge, final int completed, final int total) {
        if (badge == null) return;

        runOnUiThread(badge, () -> {
            int safeTotal = Math.max(0, total);
            int safeDone = Math.max(0, Math.min(completed, safeTotal));
            badge.setText("MTF " + safeDone + "/" + safeTotal);

            if (badge.getBackground() instanceof GradientDrawable) {
                GradientDrawable bg = (GradientDrawable) badge.getBackground().mutate();
                if (safeTotal > 0 && safeDone == safeTotal) {
                    bg.setColor(COLOR_BUY);
                } else if (safeDone > 0) {
                    bg.setColor(COLOR_ACTIVE);
                } else {
                    bg.setColor(COLOR_NEUTRAL);
                }
            }
        });
    }

    /**
     * Creates a thin horizontal divider line for cards and panels.
     */
    public static View createCardDivider(Context context) {
        View divider = new View(context);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, dp(context, 1))
        );
        int marginV = dp(context, 6);
        params.setMargins(0, marginV, 0, marginV);
        divider.setLayoutParams(params);
        divider.setBackgroundColor(COLOR_DIVIDER);
        return divider;
    }

    /**
     * Creates a styled card container with dark background and rounded corners.
     */
    public static LinearLayout createCardContainer(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);

        int pad = dp(context, 12);
        card.setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD_BG);
        bg.setCornerRadius(dp(context, 12));
        bg.setStroke(Math.max(1, dp(context, 1)), COLOR_DIVIDER);
        card.setBackground(bg);

        return card;
    }

    /**
     * Creates an animated robot background view for ForexPilot AI Pro screens.
     */
    public static RobotBackgroundView createRobotBackground(Context context) {
        return new RobotBackgroundView(context);
    }

    private static void runOnUiThread(View view, Runnable action) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
        } else {
            view.post(action);
        }
    }

    public static int dp(Context context, int value) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    /**
     * Custom animated robot & market-grid background view.
     */
    public static final class RobotBackgroundView extends View {
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint botStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint botGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final RectF headRect = new RectF();
        private final RectF leftEyeRect = new RectF();
        private final RectF rightEyeRect = new RectF();
        private final RectF bodyRect = new RectF();
        private final Path wavePath = new Path();

        private ValueAnimator loopAnimator;
        private float phase = 0f;

        public RobotBackgroundView(Context context) {
            super(context);
            initPaints();
            startAnimationLoop();
        }

        private void initPaints() {
            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setStrokeWidth(1.5f);
            gridPaint.setColor(Color.parseColor("#1438BDF8"));

            botStrokePaint.setStyle(Paint.Style.STROKE);
            botStrokePaint.setStrokeWidth(3.2f);
            botStrokePaint.setColor(COLOR_ROBOT_PRIMARY);

            botGlowPaint.setStyle(Paint.Style.FILL);
            botGlowPaint.setColor(COLOR_ROBOT_ACCENT);

            wavePaint.setStyle(Paint.Style.STROKE);
            wavePaint.setStrokeWidth(2.6f);
            wavePaint.setPathEffect(new DashPathEffect(new float[]{14f, 10f}, 0f));
        }

        private void startAnimationLoop() {
            loopAnimator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
            loopAnimator.setDuration(3200L);
            loopAnimator.setRepeatCount(ValueAnimator.INFINITE);
            loopAnimator.setRepeatMode(ValueAnimator.RESTART);
            loopAnimator.addUpdateListener(animation -> {
                phase = (float) animation.getAnimatedValue();
                invalidate();
            });
            loopAnimator.start();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (loopAnimator != null && !loopAnimator.isStarted()) {
                loopAnimator.start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            if (loopAnimator != null) {
                loopAnimator.cancel();
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            drawGrid(canvas, w, h);
            drawSignalWave(canvas, w, h);
            drawRobot(canvas, w, h);
        }

        private void drawGrid(Canvas canvas, int w, int h) {
            float step = Math.max(48f, w / 8f);
            for (float x = 0; x <= w; x += step) {
                canvas.drawLine(x, 0f, x, h, gridPaint);
            }
            for (float y = 0; y <= h; y += step) {
                canvas.drawLine(0f, y, w, y, gridPaint);
            }
        }

        private void drawSignalWave(Canvas canvas, int w, int h) {
            wavePath.reset();
            float midY = h * 0.68f;
            float amp = Math.min(w, h) * 0.06f;

            wavePaint.setShader(new LinearGradient(
                    0f, midY, w, midY,
                    new int[]{COLOR_SELL, COLOR_ACTIVE, COLOR_BUY},
                    null,
                    Shader.TileMode.CLAMP
            ));

            for (int x = 0; x <= w; x += 16) {
                float norm = (x / (float) Math.max(1, w)) * 6.2831853f;
                float y = midY + (float) Math.sin(norm * 2f + phase) * amp;
                if (x == 0) {
                    wavePath.moveTo(x, y);
                } else {
                    wavePath.lineTo(x, y);
                }
            }
            canvas.drawPath(wavePath, wavePaint);
        }

        private void drawRobot(Canvas canvas, int w, int h) {
            float cx = w * 0.5f;
            float bobOffset = (float) Math.sin(phase) * dp(getContext(), 6);
            float cy = h * 0.34f + bobOffset;

            float headW = Math.min(w, h) * 0.24f;
            float headH = headW * 0.72f;

            // Antenna
            float antennaTopY = cy - headH * 0.5f - dp(getContext(), 18);
            canvas.drawLine(cx, cy - headH * 0.5f, cx, antennaTopY, botStrokePaint);
            canvas.drawCircle(cx, antennaTopY, dp(getContext(), 5), botGlowPaint);

            // Head
            headRect.set(cx - headW * 0.5f, cy - headH * 0.5f, cx + headW * 0.5f, cy + headH * 0.5f);
            canvas.drawRoundRect(headRect, dp(getContext(), 14), dp(getContext(), 14), botStrokePaint);

            // Eyes
            float eyeW = headW * 0.18f;
            float eyeH = headH * 0.20f;
            float eyeY = cy - eyeH * 0.5f;
            leftEyeRect.set(cx - headW * 0.28f - eyeW * 0.5f, eyeY, cx - headW * 0.28f + eyeW * 0.5f, eyeY + eyeH);
            rightEyeRect.set(cx + headW * 0.28f - eyeW * 0.5f, eyeY, cx + headW * 0.28f + eyeW * 0.5f, eyeY + eyeH);
            canvas.drawRoundRect(leftEyeRect, 6f, 6f, botGlowPaint);
            canvas.drawRoundRect(rightEyeRect, 6f, 6f, botGlowPaint);

            // Torso / chest panel
            float bodyW = headW * 0.82f;
            float bodyH = headH * 0.65f;
            float bodyTop = headRect.bottom + dp(getContext(), 10);
            bodyRect.set(cx - bodyW * 0.5f, bodyTop, cx + bodyW * 0.5f, bodyTop + bodyH);
            canvas.drawRoundRect(bodyRect, dp(getContext(), 10), dp(getContext(), 10), botStrokePaint);
            canvas.drawCircle(cx, bodyRect.centerY(), dp(getContext(), 6), botGlowPaint);
        }
    }
}
