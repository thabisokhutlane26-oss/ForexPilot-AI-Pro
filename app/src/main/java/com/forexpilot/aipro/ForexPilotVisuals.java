
package com.forexpilot.aipro;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ForexPilotVisuals {

    public static final int COLOR_BUY = Color.parseColor("#00C853");
    public static final int COLOR_SELL = Color.parseColor("#FF1744");
    public static final int COLOR_GOLD = Color.parseColor("#FFD54F");
    public static final int COLOR_CYAN = Color.parseColor("#38BDF8");
    public static final int COLOR_ACTIVE = Color.parseColor("#2979FF");
    public static final int COLOR_NEUTRAL = Color.parseColor("#90A4AE");
    public static final int COLOR_DIVIDER = Color.parseColor("#26FFFFFF");
    public static final int COLOR_CARD_BG = Color.parseColor("#141A26");
    public static final int COLOR_TEXT_PRIMARY = Color.WHITE;
    public static final int COLOR_TEXT_MUTED = Color.parseColor("#B0BEC5");
    public static final int COLOR_ROBOT_PRIMARY = Color.parseColor("#38BDF8");
    public static final int COLOR_ROBOT_ACCENT = Color.parseColor("#00E676");

    private static final String[] ROBOT_DRAWABLE_CANDIDATES = {
            "forexpilot_ai_robot",
            "robot_backdrop",
            "ai_robot",
            "forex_robot",
            "robot_bg"
    };

    private ForexPilotVisuals() {
    }

    public static ValueAnimator startScanButtonBreath(final View scanButton) {
        if (scanButton == null) return null;

        final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1400L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);

        animator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            float scale = 1.0f + (0.04f * t);
            float alpha = 1.0f - (0.14f * t);
            scanButton.setScaleX(scale);
            scanButton.setScaleY(scale);
            scanButton.setAlpha(alpha);
        });

        runOnUiThread(scanButton, () -> {
            scanButton.clearAnimation();
            animator.start();
        });

        return animator;
    }

    public static void pulseView(final View target) {
        if (target == null) return;

        runOnUiThread(target, () -> {
            ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                    target, View.SCALE_X, 1.0f, 1.07f, 1.0f
            );
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                    target, View.SCALE_Y, 1.0f, 1.07f, 1.0f
            );

            scaleX.setDuration(240L);
            scaleY.setDuration(240L);
            scaleX.start();
            scaleY.start();
        });
    }

    public static TextView createMtfProgressBadge(Context context) {
        TextView badge = new TextView(context);
        badge.setText("MTF 0/0");
        badge.setTextSize(10f);
        badge.setTextColor(COLOR_TEXT_MUTED);
        badge.setGravity(Gravity.CENTER);
        badge.setSingleLine(true);

        badge.setPadding(
                dp(context, 8), dp(context, 3),
                dp(context, 8), dp(context, 3)
        );

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 10));
        bg.setColor(Color.parseColor("#22141A26"));
        bg.setStroke(Math.max(1, dp(context, 1)), COLOR_DIVIDER);
        badge.setBackground(bg);

        return badge;
    }

    public static void updateMtfProgressBadge(
            Context context,
            final TextView badge,
            final int completed,
            final int total,
            final boolean scanning,
            final boolean confirmed) {

        if (badge == null) return;

        runOnUiThread(badge, () -> {
            int safeTotal = Math.max(0, total);
            int safeDone = Math.max(0, Math.min(completed, safeTotal));

            String label;
            int textColor;
            int bgColor;

            if (confirmed) {
                label = String.format(
                        Locale.US, "MTF %d/%d ✓", safeDone, safeTotal
                );
                textColor = COLOR_BUY;
                bgColor = Color.parseColor("#2800C853");

            } else if (scanning) {
                label = String.format(
                        Locale.US, "MTF %d/%d…", safeDone, safeTotal
                );
                textColor = COLOR_GOLD;
                bgColor = Color.parseColor("#28FFD54F");

            } else {
                label = String.format(
                        Locale.US, "MTF %d/%d", safeDone, safeTotal
                );
                textColor = COLOR_TEXT_MUTED;
                bgColor = Color.parseColor("#22141A26");
            }

            badge.setText(label);
            badge.setTextColor(textColor);

            if (badge.getBackground() instanceof GradientDrawable) {
                GradientDrawable bg =
                        (GradientDrawable) badge.getBackground().mutate();

                bg.setColor(bgColor);
                bg.setStroke(
                        Math.max(1, dp(
                                context != null ? context : badge.getContext(), 1
                        )),
                        textColor
                );
            }
        });
    }

    public static View createCardDivider(Context context) {
        View divider = new View(context);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, dp(context, 1))
                );

        int marginV = dp(context, 4);
        params.setMargins(0, marginV, 0, marginV);

        divider.setLayoutParams(params);
        divider.setBackgroundColor(COLOR_DIVIDER);

        return divider;
    }

    public static FrameLayout wrapWithAiRobotBackdrop(
            Context context,
            View contentView) {

        FrameLayout container = new FrameLayout(context);

        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        container.setBackgroundColor(Color.parseColor("#0B0F17"));

        FrameLayout.LayoutParams matchParams =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                );

        Drawable uploadedRobot = findUploadedRobotDrawable(context);

        if (uploadedRobot != null) {
            ImageView imageBackdrop = new ImageView(context);

            imageBackdrop.setLayoutParams(matchParams);
            imageBackdrop.setImageDrawable(uploadedRobot);
            imageBackdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
            imageBackdrop.setAlpha(0.38f);

            container.addView(imageBackdrop);

            RobotActiveOverlayView liveOverlay =
                    new RobotActiveOverlayView(context, imageBackdrop);

            liveOverlay.setLayoutParams(matchParams);
            container.addView(liveOverlay);

        } else {
            RobotBackgroundView canvasBackdrop =
                    new RobotBackgroundView(context);

            canvasBackdrop.setLayoutParams(matchParams);
            container.addView(canvasBackdrop);
        }

        if (contentView != null) {
            if (contentView.getParent() instanceof ViewGroup) {
                ((ViewGroup) contentView.getParent())
                        .removeView(contentView);
            }

            ViewGroup.LayoutParams existing =
                    contentView.getLayoutParams();

            if (existing != null) {
                container.addView(contentView, existing);
            } else {
                container.addView(
                        contentView,
                        new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                        )
                );
            }
        }

        return container;
    }

    private static Drawable findUploadedRobotDrawable(Context context) {
        if (context == null) return null;

        String pkg = context.getPackageName();

        for (String name : ROBOT_DRAWABLE_CANDIDATES) {
            int resId = context.getResources().getIdentifier(
                    name, "drawable", pkg
            );

            if (resId != 0) {
                Drawable drawable =
                        context.getResources().getDrawable(
                                resId, context.getTheme()
                        );

                if (drawable != null) return drawable;
            }
        }

        return null;
    }

    private static void runOnUiThread(View view, Runnable action) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
        } else {
            view.post(action);
        }
    }

    public static int dp(Context context, int value) {
        float density =
                context.getResources().getDisplayMetrics().density;

        return Math.round(value * density);
    }

    /**
     * Robot overlay coordinates are normalized against the original image.
     * ImageView's image matrix maps those coordinates through CENTER_CROP.
     */
    public static final class RobotActiveOverlayView extends View {

        private final ImageView imageView;

        private final Paint eyeGlowPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint coreGlowPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint scanLinePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint ringPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private ValueAnimator pulseAnimator;
        private float phase = 0f;

        // Normalized positions measured against forexpilot_ai_robot.jpg.
        private static final float LEFT_EYE_U = 0.572f;
        private static final float LEFT_EYE_V = 0.215f;

        private static final float RIGHT_EYE_U = 0.676f;
        private static final float RIGHT_EYE_V = 0.219f;

        private static final float CHEST_U = 0.623f;
        private static final float CHEST_V = 0.532f;

        public RobotActiveOverlayView(
                Context context,
                ImageView imageView) {

            super(context);

            this.imageView = imageView;

            init();
            startPulseLoop();
        }

        private void init() {
            eyeGlowPaint.setStyle(Paint.Style.FILL);
            coreGlowPaint.setStyle(Paint.Style.FILL);

            scanLinePaint.setStyle(Paint.Style.STROKE);
            scanLinePaint.setStrokeWidth(dp(getContext(), 2));

            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(getContext(), 1));
            ringPaint.setColor(Color.argb(48, 56, 189, 248));
        }

        private void startPulseLoop() {
            pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
            pulseAnimator.setDuration(2600L);
            pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnimator.setRepeatMode(ValueAnimator.RESTART);

            pulseAnimator.addUpdateListener(anim -> {
                phase = (float) anim.getAnimatedValue();
                invalidate();
            });

            pulseAnimator.start();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();

            if (pulseAnimator != null &&
                    !pulseAnimator.isStarted()) {
                pulseAnimator.start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            if (pulseAnimator != null) {
                pulseAnimator.cancel();
            }

            super.onDetachedFromWindow();
        }

        /**
         * Converts a normalized point in the original image into
         * the overlay's screen coordinates using ImageView's matrix.
         */
        private float[] mapImagePoint(float u, float v) {
            float[] point = new float[2];

            if (imageView == null ||
                    imageView.getDrawable() == null) {
                return point;
            }

            Drawable drawable = imageView.getDrawable();

            float imageWidth = drawable.getIntrinsicWidth();
            float imageHeight = drawable.getIntrinsicHeight();

            if (imageWidth <= 0f || imageHeight <= 0f) {
                return point;
            }

            point[0] = u * imageWidth;
            point[1] = v * imageHeight;

            imageView.getImageMatrix().mapPoints(point);

            point[0] += imageView.getPaddingLeft()
                    + imageView.getLeft() - getLeft();

            point[1] += imageView.getPaddingTop()
                    + imageView.getTop() - getTop();

            return point;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            int w = getWidth();
            int h = getHeight();

            if (w <= 0 || h <= 0 || imageView == null) {
                return;
            }

            float wave = 0.5f + 0.5f *
                    (float) Math.sin(phase * Math.PI * 2.0);

            float[] leftEye =
                    mapImagePoint(LEFT_EYE_U, LEFT_EYE_V);

            float[] rightEye =
                    mapImagePoint(RIGHT_EYE_U, RIGHT_EYE_V);

            float[] chest =
                    mapImagePoint(CHEST_U, CHEST_V);

            float eyeRadius = dp(getContext(), 14)
                    + wave * dp(getContext(), 5);

            int eyeColor = Color.argb(
                    (int) (45 + wave * 55),
                    56, 189, 248
            );

            drawGlowSpot(
                    canvas,
                    leftEye[0],
                    leftEye[1],
                    eyeRadius,
                    eyeColor,
                    eyeGlowPaint
            );

            drawGlowSpot(
                    canvas,
                    rightEye[0],
                    rightEye[1],
                    eyeRadius,
                    eyeColor,
                    eyeGlowPaint
            );

            float coreRadius = dp(getContext(), 22)
                    + wave * dp(getContext(), 10);

            drawGlowSpot(
                    canvas,
                    chest[0],
                    chest[1],
                    coreRadius,
                    Color.argb(
                            (int) (35 + wave * 55),
                            0, 230, 118
                    ),
                    coreGlowPaint
            );

            float ringRadius =
                    coreRadius * (0.65f + 0.45f * wave);

            canvas.drawCircle(
                    chest[0],
                    chest[1],
                    ringRadius,
                    ringPaint
            );

            // Original radar scan line animation.
            float scanY = h * (0.14f + 0.72f * phase);

            scanLinePaint.setShader(new LinearGradient(
                    0f,
                    scanY,
                    w,
                    scanY,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(95, 56, 189, 248),
                            Color.argb(120, 255, 213, 79),
                            Color.argb(95, 56, 189, 248),
                            Color.TRANSPARENT
                    },
                    null,
                    Shader.TileMode.CLAMP
            ));

            canvas.drawLine(
                    0f, scanY, w, scanY, scanLinePaint
            );
        }

        private void drawGlowSpot(
                Canvas canvas,
                float x,
                float y,
                float radius,
                int color,
                Paint paint) {

            if (radius <= 0f) return;

            paint.setShader(new RadialGradient(
                    x,
                    y,
                    radius,
                    new int[]{
                            color,
                            Color.TRANSPARENT
                    },
                    null,
                    Shader.TileMode.CLAMP
            ));

            canvas.drawCircle(x, y, radius, paint);
        }
    }

    public static final class FlagPairBadge extends LinearLayout {

        private final TextView labelView;

        public FlagPairBadge(Context context) {
            super(context);

            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER);

            setPadding(
                    dp(context, 4), dp(context, 1),
                    dp(context, 4), dp(context, 1)
            );

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(context, 6));
            bg.setColor(Color.parseColor("#24182236"));
            bg.setStroke(
                    Math.max(1, dp(context, 1)),
                    COLOR_DIVIDER
            );

            setBackground(bg);

            labelView = new TextView(context);
            labelView.setText("FX");
            labelView.setTextSize(9f);
            labelView.setTextColor(COLOR_GOLD);
            labelView.setSingleLine(true);
            labelView.setGravity(Gravity.CENTER);

            addView(labelView);
        }

        public void setPair(String pair) {
            if (TextUtils.isEmpty(pair)) {
                labelView.setText("FX");
                return;
            }

            String clean = pair.trim().toUpperCase(Locale.US);

            if (clean.startsWith("XAU")) {
                labelView.setText("AU");

            } else if (clean.contains("/")) {
                String[] parts = clean.split("/");

                labelView.setText(
                        parts[0].substring(
                                0, Math.min(2, parts[0].length())
                        )
                        + parts[1].substring(
                                0, Math.min(2, parts[1].length())
                        )
                );

            } else {
                labelView.setText(
                        clean.substring(0, Math.min(4, clean.length()))
                );
            }
        }
    }

    public static final class SparklineView extends View {

        private final Paint linePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint fillPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Path linePath = new Path();
        private final Path fillPath = new Path();

        private final List<Double> series = new ArrayList<>();

        public SparklineView(Context context) {
            super(context);
            init();
        }

        private void init() {
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);
            linePaint.setStrokeWidth(dp(getContext(), 2));
            linePaint.setColor(COLOR_CYAN);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Color.argb(40, 56, 189, 248));
        }

        public void setSeries(
                List<Double> values,
                int strokeColor) {

            series.clear();

            if (values != null) {
                for (Double val : values) {
                    if (val != null &&
                            !Double.isNaN(val) &&
                            !Double.isInfinite(val)) {
                        series.add(val);
                    }
                }
            }

            linePaint.setColor(strokeColor);

            fillPaint.setColor(Color.argb(
                    42,
                    Color.red(strokeColor),
                    Color.green(strokeColor),
                    Color.blue(strokeColor)
            ));

            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            if (series.size() < 2) return;

            int w = getWidth();
            int h = getHeight();

            if (w <= 0 || h <= 0) return;

            float padV = dp(getContext(), 2);
            float usableH = Math.max(1f, h - padV * 2f);

            double min = Double.MAX_VALUE;
            double max = -Double.MAX_VALUE;

            for (double v : series) {
                if (v < min) min = v;
                if (v > max) max = v;
            }

            double span = max - min;

            if (span == 0.0) {
                span = 1.0;
            }

            linePath.reset();
            fillPath.reset();

            int count = series.size();

            for (int i = 0; i < count; i++) {
                float x = (i / (float) (count - 1)) * w;

                float normY = (float)
                        ((series.get(i) - min) / span);

                float y = padV + (1f - normY) * usableH;

                if (i == 0) {
                    linePath.moveTo(x, y);
                    fillPath.moveTo(x, h);
                    fillPath.lineTo(x, y);
                } else {
                    linePath.lineTo(x, y);
                    fillPath.lineTo(x, y);
                }
            }

            fillPath.lineTo(w, h);
            fillPath.close();

            canvas.drawPath(fillPath, fillPaint);
            canvas.drawPath(linePath, linePaint);
        }
    }

    public static final class RobotBackgroundView extends View {

        private final Paint gridPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint botStrokePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint botGlowPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint wavePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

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
            wavePaint.setPathEffect(
                    new DashPathEffect(
                            new float[]{14f, 10f}, 0f
                    )
            );
        }

        private void startAnimationLoop() {
            loopAnimator = ValueAnimator.ofFloat(
                    0f, (float) (Math.PI * 2)
            );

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

            if (loopAnimator != null &&
                    !loopAnimator.isStarted()) {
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

        private void drawSignalWave(
                Canvas canvas,
                int w,
                int h) {

            wavePath.reset();

            float midY = h * 0.68f;
            float amp = Math.min(w, h) * 0.06f;

            wavePaint.setShader(new LinearGradient(
                    0f,
                    midY,
                    w,
                    midY,
                    new int[]{
                            COLOR_SELL,
                            COLOR_ACTIVE,
                            COLOR_BUY
                    },
                    null,
                    Shader.TileMode.CLAMP
            ));

            for (int x = 0; x <= w; x += 16) {
                float norm =
                        (x / (float) Math.max(1, w)) * 6.2831853f;

                float y = midY +
                        (float) Math.sin(norm * 2f + phase) * amp;

                if (x == 0) {
                    wavePath.moveTo(x, y);
                } else {
                    wavePath.lineTo(x, y);
                }
            }

            canvas.drawPath(wavePath, wavePaint);
        }

        private void drawRobot(
                Canvas canvas,
                int w,
                int h) {

            float cx = w * 0.5f;

            float bobOffset =
                    (float) Math.sin(phase) * dp(getContext(), 6);

            float cy = h * 0.34f + bobOffset;

            float headW = Math.min(w, h) * 0.24f;
            float headH = headW * 0.72f;

            float antennaTopY =
                    cy - headH * 0.5f - dp(getContext(), 18);

            canvas.drawLine(
                    cx,
                    cy - headH * 0.5f,
                    cx,
                    antennaTopY,
                    botStrokePaint
            );

            canvas.drawCircle(
                    cx,
                    antennaTopY,
                    dp(getContext(), 5),
                    botGlowPaint
            );

            headRect.set(
                    cx - headW * 0.5f,
                    cy - headH * 0.5f,
                    cx + headW * 0.5f,
                    cy + headH * 0.5f
            );

            canvas.drawRoundRect(
                    headRect,
                    dp(getContext(), 14),
                    dp(getContext(), 14),
                    botStrokePaint
            );

            float eyeW = headW * 0.18f;
            float eyeH = headH * 0.20f;
            float eyeY = cy - eyeH * 0.5f;

            leftEyeRect.set(
                    cx - headW * 0.28f - eyeW * 0.5f,
                    eyeY,
                    cx - headW * 0.28f + eyeW * 0.5f,
                    eyeY + eyeH
            );

            rightEyeRect.set(
                    cx + headW * 0.28f - eyeW * 0.5f,
                    eyeY,
                    cx + headW * 0.28f + eyeW * 0.5f,
                    eyeY + eyeH
            );

            canvas.drawRoundRect(
                    leftEyeRect, 6f, 6f, botGlowPaint
            );

            canvas.drawRoundRect(
                    rightEyeRect, 6f, 6f, botGlowPaint
            );

            float bodyW = headW * 0.82f;
            float bodyH = headH * 0.65f;

            float bodyTop = headRect.bottom + dp(getContext(), 10);

            bodyRect.set(
                    cx - bodyW * 0.5f,
                    bodyTop,
                    cx + bodyW * 0.5f,
                    bodyTop + bodyH
            );

            canvas.drawRoundRect(
                    bodyRect,
                    dp(getContext(), 10),
                    dp(getContext(), 10),
                    botStrokePaint
            );

            canvas.drawCircle(
                    cx,
                    bodyRect.centerY(),
                    dp(getContext(), 6),
                    botGlowPaint
            );
        }
    }
}
