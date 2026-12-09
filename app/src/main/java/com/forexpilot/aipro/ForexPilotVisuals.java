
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

public final class ForexPilotVisuals {

    public static final int COLOR_BUY = Color.parseColor("#00C853");
    public static final int COLOR_SELL = Color.parseColor("#FF1744");
    public static final int COLOR_ACTIVE = Color.parseColor("#2979FF");
    public static final int COLOR_NEUTRAL = Color.parseColor("#90A4AE");
    public static final int COLOR_DIVIDER = Color.parseColor("#26FFFFFF");
    public static final int COLOR_CARD_BG = Color.parseColor("#141A26");
    public static final int COLOR_ROBOT_PRIMARY = Color.parseColor("#38BDF8");
    public static final int COLOR_ROBOT_ACCENT = Color.parseColor("#00E676");

    private static final String[] ROBOT_DRAWABLE_CANDIDATES = {
            "robot_backdrop",
            "ai_robot",
            "forex_robot",
            "robot_bg"
    };

    private ForexPilotVisuals() {
    }

    public static void startScanButtonBreath(final View scanButton) {
        if (scanButton == null) return;

        runOnUiThread(scanButton, () -> {
            scanButton.clearAnimation();
            scanButton.setScaleX(1.0f);
            scanButton.setScaleY(1.0f);
            scanButton.setAlpha(1.0f);

            ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                    scanButton, View.SCALE_X, 1.0f, 1.04f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                    scanButton, View.SCALE_Y, 1.0f, 1.04f);
            ObjectAnimator alpha = ObjectAnimator.ofFloat(
                    scanButton, View.ALPHA, 1.0f, 0.88f);

            ObjectAnimator[] animators = {scaleX, scaleY, alpha};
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

    public static void pulseView(final View target) {
        if (target == null) return;

        runOnUiThread(target, () -> {
            ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                    target, View.SCALE_X, 1.0f, 1.08f, 1.0f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                    target, View.SCALE_Y, 1.0f, 1.08f, 1.0f);
            scaleX.setDuration(260L);
            scaleY.setDuration(260L);

            AnimatorSet set = new AnimatorSet();
            set.playTogether(scaleX, scaleY);
            set.start();
        });
    }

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

    // Original three-argument method retained for existing callers.
    public static void updateMtfProgressBadge(
            final TextView badge,
            final int completed,
            final int total) {

        if (badge == null) return;

        runOnUiThread(badge, () -> {
            int safeTotal = Math.max(0, total);
            int safeDone = Math.max(0, Math.min(completed, safeTotal));

            badge.setText("MTF " + safeDone + "/" + safeTotal);

            if (badge.getBackground() instanceof GradientDrawable) {
                GradientDrawable bg =
                        (GradientDrawable) badge.getBackground().mutate();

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

    // Six-argument overload used by MainActivity.syncLatestSignalCard().
    public static void updateMtfProgressBadge(
            final Context context,
            final TextView badge,
            final int completed,
            final int total,
            final boolean scanning,
            final boolean confirmed) {

        if (badge == null) return;

        runOnUiThread(badge, () -> {
            int safeTotal = Math.max(0, total);
            int safeDone = Math.max(0, Math.min(completed, safeTotal));

            String state;
            int color;

            if (confirmed) {
                state = "MTF CONFIRMED";
                color = COLOR_BUY;
            } else if (scanning) {
                state = "MTF SCANNING";
                color = COLOR_ACTIVE;
            } else if (safeDone > 0) {
                state = "MTF ALIGNING";
                color = COLOR_ACTIVE;
            } else {
                state = "MTF WAITING";
                color = COLOR_NEUTRAL;
            }

            badge.setText(state + " " + safeDone + "/" + safeTotal);
            badge.setTextColor(Color.WHITE);
            badge.setContentDescription(
                    state + ", " + safeDone + " of " + safeTotal
                            + " timeframes completed");

            if (badge.getBackground() instanceof GradientDrawable) {
                GradientDrawable bg =
                        (GradientDrawable) badge.getBackground().mutate();
                bg.setColor(color);
            }
        });
    }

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

    public static FrameLayout wrapWithAiRobotBackdrop(
            Context context, View contentView) {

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
            imageBackdrop.setAlpha(0.32f);
            container.addView(imageBackdrop);
        } else {
            RobotBackgroundView canvasBackdrop =
                    new RobotBackgroundView(context);
            canvasBackdrop.setLayoutParams(matchParams);
            container.addView(canvasBackdrop);
        }

        if (contentView != null) {
            if (contentView.getParent() instanceof ViewGroup) {
                ((ViewGroup) contentView.getParent()).removeView(contentView);
            }

            ViewGroup.LayoutParams existing =
                    contentView.getLayoutParams();

            if (existing != null) {
                container.addView(contentView, existing);
            } else {
                container.addView(contentView,
                        new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                        ));
            }
        }

        return container;
    }

    private static Drawable findUploadedRobotDrawable(Context context) {
        if (context == null) return null;

        String pkg = context.getPackageName();

        for (String name : ROBOT_DRAWABLE_CANDIDATES) {
            int resId = context.getResources().getIdentifier(
                    name, "drawable", pkg);

            if (resId != 0) {
                Drawable drawable =
                        context.getResources().getDrawable(
                                resId, context.getTheme());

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

    public static final class FlagPairBadge extends LinearLayout {
        private final TextView pairText;
        private final TextView sideText;

        public FlagPairBadge(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);

            int hPad = dp(context, 10);
            int vPad = dp(context, 5);
            setPadding(hPad, vPad, hPad, vPad);

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(context, 14));
            bg.setColor(Color.parseColor("#1A2234"));
            bg.setStroke(Math.max(1, dp(context, 1)), COLOR_DIVIDER);
            setBackground(bg);

            pairText = new TextView(context);
            pairText.setText("EUR/USD");
            pairText.setTextSize(12f);
            pairText.setTextColor(Color.WHITE);
            pairText.setSingleLine(true);
            addView(pairText);

            sideText = new TextView(context);
            sideText.setTextSize(10f);
            sideText.setSingleLine(true);
            sideText.setVisibility(View.GONE);

            LinearLayout.LayoutParams sideParams =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
            sideParams.setMarginStart(dp(context, 6));
            sideText.setLayoutParams(sideParams);
            addView(sideText);
        }

        public void setPair(String pair) {
            if (!TextUtils.isEmpty(pair)) {
                pairText.setText(pair.trim().toUpperCase());
            }
        }

        public void setPair(String baseCurrency, String quoteCurrency) {
            String base = baseCurrency == null
                    ? "" : baseCurrency.trim().toUpperCase();
            String quote = quoteCurrency == null
                    ? "" : quoteCurrency.trim().toUpperCase();

            if (!base.isEmpty() && !quote.isEmpty()) {
                pairText.setText(base + "/" + quote);
            } else {
                setPair(base + quote);
            }
        }

        public void setDirection(String direction) {
            if (TextUtils.isEmpty(direction)) {
                sideText.setVisibility(View.GONE);
                return;
            }

            String normalized = direction.trim().toUpperCase();
            sideText.setText(normalized);
            sideText.setVisibility(View.VISIBLE);

            if (normalized.contains("BUY")
                    || normalized.contains("LONG")) {
                sideText.setTextColor(COLOR_BUY);
            } else if (normalized.contains("SELL")
                    || normalized.contains("SHORT")) {
                sideText.setTextColor(COLOR_SELL);
            } else {
                sideText.setTextColor(COLOR_ACTIVE);
            }
        }

        public void setPairAndDirection(String pair, String direction) {
            setPair(pair);
            setDirection(direction);
        }
    }

    public static final class SparklineView extends View {
        private final Paint linePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path linePath = new Path();
        private final Path fillPath = new Path();
        private final List<Float> values = new ArrayList<>();

        private int lineColor = COLOR_ACTIVE;

        public SparklineView(Context context) {
            super(context);
            init();
        }

        private void init() {
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);
            linePaint.setStrokeWidth(dp(getContext(), 2));
            linePaint.setColor(lineColor);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Color.parseColor("#222979FF"));
        }

        public void setLineColor(int color) {
            this.lineColor = color;
            linePaint.setColor(color);

            int fillColor = Color.argb(
                    38,
                    Color.red(color),
                    Color.green(color),
                    Color.blue(color)
            );

            fillPaint.setColor(fillColor);
            invalidate();
        }

        public void setValues(List<Float> newValues) {
            values.clear();

            if (newValues != null) {
                for (Float v : newValues) {
                    if (v != null
                            && !Float.isNaN(v)
                            && !Float.isInfinite(v)) {
                        values.add(v);
                    }
                }
            }

            if (values.size() >= 2) {
                float first = values.get(0);
                float last = values.get(values.size() - 1);

                if (last > first) {
                    setLineColor(COLOR_BUY);
                } else if (last < first) {
                    setLineColor(COLOR_SELL);
                } else {
                    setLineColor(COLOR_ACTIVE);
                }
            }

            invalidate();
        }

        public void setValues(float[] newValues) {
            List<Float> list = new ArrayList<>();

            if (newValues != null) {
                for (float v : newValues) {
                    list.add(v);
                }
            }

            setValues(list);
        }

        public void addValue(float value) {
            if (Float.isNaN(value) || Float.isInfinite(value)) return;

            values.add(value);

            if (values.size() > 60) {
                values.remove(0);
            }

            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            if (values.size() < 2) return;

            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float padV = dp(getContext(), 4);
            float usableH = Math.max(1f, h - padV * 2f);

            float min = Float.MAX_VALUE;
            float max = -Float.MAX_VALUE;

            for (float v : values) {
                if (v < min) min = v;
                if (v > max) max = v;
            }

            float span = max - min;
            if (span == 0f) span = 1f;

            linePath.reset();
            fillPath.reset();

            int count = values.size();

            for (int i = 0; i < count; i++) {
                float x = (i / (float) (count - 1)) * w;
                float normY = (values.get(i) - min) / span;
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
                    new DashPathEffect(new float[]{14f, 10f}, 0f));
        }

        private void startAnimationLoop() {
            loopAnimator = ValueAnimator.ofFloat(
                    0f, (float) (Math.PI * 2));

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
                float norm =
                        (x / (float) Math.max(1, w)) * 6.2831853f;
                float y = midY
                        + (float) Math.sin(norm * 2f + phase) * amp;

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
            float bobOffset =
                    (float) Math.sin(phase) * dp(getContext(), 6);
            float cy = h * 0.34f + bobOffset;

            float headW = Math.min(w, h) * 0.24f;
            float headH = headW * 0.72f;

            float antennaTopY =
                    cy - headH * 0.5f - dp(getContext(), 18);

            canvas.drawLine(
                    cx, cy - headH * 0.5f,
                    cx, antennaTopY,
                    botStrokePaint
            );

            canvas.drawCircle(
                    cx, antennaTopY,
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
                    leftEyeRect, 6f, 6f, botGlowPaint);
            canvas.drawRoundRect(
                    rightEyeRect, 6f, 6f, botGlowPaint);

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
