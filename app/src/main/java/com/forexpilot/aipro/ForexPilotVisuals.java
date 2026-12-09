package com.forexpilot.aipro;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

public final class ForexPilotVisuals {

    private ForexPilotVisuals() { }

    public static final int COLOR_BUY = Color.rgb(0, 230, 118);
    public static final int COLOR_SELL = Color.rgb(255, 61, 70);
    public static final int COLOR_GOLD = Color.rgb(245, 184, 0);
    public static final int COLOR_CYAN = Color.rgb(0, 220, 255);

    public static final int COLOR_BG = Color.rgb(8, 13, 26);
    public static final int COLOR_CARD = Color.rgb(17, 26, 48);
    public static final int COLOR_BORDER = Color.rgb(30, 45, 74);
    public static final int COLOR_TEXT_PRIMARY = Color.rgb(245, 248, 255);
    public static final int COLOR_TEXT_MUTED = Color.rgb(143, 155, 179);

    public static void pulseView(View view) {
        if (view == null) return;

        view.animate().cancel();
        view.setScaleX(1f);
        view.setScaleY(1f);

        view.animate()
                .scaleX(0.96f)
                .scaleY(0.96f)
                .setDuration(90)
                .withEndAction(() -> {
                    if (view.getParent() != null) {
                        view.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(130)
                                .start();
                    }
                })
                .start();
    }

    public static ValueAnimator startScanButtonBreath(View view) {
        if (view == null) return null;

        ValueAnimator animator = ValueAnimator.ofFloat(1f, 1.035f);
        animator.setDuration(950);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());

        animator.addUpdateListener(animation -> {
            float scale = (Float) animation.getAnimatedValue();
            view.setScaleX(scale);
            view.setScaleY(scale);
        });

        animator.start();
        return animator;
    }

    public static View createCardDivider(Context context) {
        View divider = new View(context);
        divider.setBackgroundColor(COLOR_BORDER);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1));
        params.topMargin = dp(context, 7);
        params.bottomMargin = dp(context, 5);
        divider.setLayoutParams(params);

        return divider;
    }

    public static TextView createMtfProgressBadge(Context context) {
        TextView badge = new TextView(context);
        badge.setText("MTF 0/6");
        badge.setTextSize(9);
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setTextColor(COLOR_CYAN);
        badge.setGravity(android.view.Gravity.CENTER);
        badge.setPadding(dp(context, 7), dp(context, 4),
                dp(context, 7), dp(context, 4));

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(13, 42, 59));
        background.setCornerRadius(dp(context, 9));
        background.setStroke(dp(context, 1), COLOR_CYAN);
        badge.setBackground(background);

        return badge;
    }

    public static void updateMtfProgressBadge(
            Context context,
            TextView badge,
            int completed,
            int total,
            boolean scanning,
            boolean confirmed) {

        if (badge == null) return;

        int safeTotal = Math.max(1, total);
        int safeCompleted = Math.max(0, Math.min(completed, safeTotal));

        String label;
        int accent;

        if (confirmed) {
            label = "✓ MTF CONFIRMED";
            accent = COLOR_BUY;
        } else if (scanning) {
            label = "SCANNING " + safeCompleted + "/" + safeTotal;
            accent = COLOR_CYAN;
        } else {
            label = "MTF " + safeCompleted + "/" + safeTotal;
            accent = COLOR_GOLD;
        }

        badge.setText(label);
        badge.setTextColor(accent);

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.argb(35,
                Color.red(accent), Color.green(accent), Color.blue(accent)));
        background.setCornerRadius(dp(context, 9));
        background.setStroke(dp(context, 1), accent);
        badge.setBackground(background);
    }

    public static FrameLayout wrapWithAiRobotBackdrop(
            Context context, View content) {

        FrameLayout frame = new FrameLayout(context);
        frame.setBackgroundColor(COLOR_BG);

        AiRobotBackdrop backdrop = new AiRobotBackdrop(context);
        frame.addView(backdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        if (content.getParent() instanceof ViewGroup) {
            ((ViewGroup) content.getParent()).removeView(content);
        }

        frame.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        return frame;
    }

    public static class FlagPairBadge extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String pair = "EUR/USD";

        public FlagPairBadge(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        public void setPair(String value) {
            pair = value == null ? "" : value.toUpperCase();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            String[] currencies = pair.split("/");
            String first = currencies.length > 0 ? currencies[0] : "";
            String second = currencies.length > 1 ? currencies[1] : "";

            float flagW = w * 0.43f;
            float flagH = h * 0.78f;
            float top = (h - flagH) / 2f;

            drawFlag(canvas, 1f, top, flagW, flagH, first);
            drawFlag(canvas, w - flagW - 1f, top, flagW, flagH, second);
        }

        private void drawFlag(
                Canvas canvas, float x, float y,
                float w, float h, String currency) {

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(30, 42, 62));
            canvas.drawRoundRect(
                    new RectF(x, y, x + w, y + h),
                    3f, 3f, paint);

            int code = currency.hashCode();
            int color1 = flagColor(currency, 0);
            int color2 = flagColor(currency, 1);
            int color3 = flagColor(currency, 2);

            paint.setColor(color1);
            canvas.drawRect(x + 1, y + 1, x + w - 1, y + h / 3f, paint);

            paint.setColor(color2);
            canvas.drawRect(x + 1, y + h / 3f, x + w - 1,
                    y + 2f * h / 3f, paint);

            paint.setColor(color3);
            canvas.drawRect(x + 1, y + 2f * h / 3f,
                    x + w - 1, y + h - 1, paint);

            paint.setColor(Color.argb(90, 255, 255, 255));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            canvas.drawRoundRect(
                    new RectF(x, y, x + w, y + h),
                    3f, 3f, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private int flagColor(String currency, int index) {
            if ("USD".equals(currency)) {
                return new int[] {
                        Color.rgb(190, 35, 48),
                        Color.WHITE,
                        Color.rgb(35, 55, 115)
                }[index];
            }

            if ("EUR".equals(currency)) {
                return new int[] {
                        Color.rgb(25, 45, 145),
                        Color.rgb(245, 205, 40),
                        Color.rgb(25, 45, 145)
                }[index];
            }

            if ("GBP".equals(currency)) {
                return new int[] {
                        Color.rgb(25, 45, 110),
                        Color.WHITE,
                        Color.rgb(190, 35, 48)
                }[index];
            }

            if ("JPY".equals(currency)) {
                return new int[] {
                        Color.WHITE,
                        Color.rgb(190, 35, 48),
                        Color.WHITE
                }[index];
            }

            if ("NZD".equals(currency)) {
                return new int[] {
                        Color.rgb(20, 40, 100),
                        Color.rgb(190, 35, 48),
                        Color.WHITE
                }[index];
            }

            return new int[] {
                    Color.rgb(35, 75, 130),
                    Color.WHITE,
                    Color.rgb(35, 75, 130)
            }[index];
        }
    }

    public static class SparklineView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Double> values;
        private int lineColor = COLOR_CYAN;

        public SparklineView(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        public void setSeries(List<Double> series, int color) {
            values = series;
            lineColor = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            if (values == null || values.size() < 2) return;

            float min = Float.MAX_VALUE;
            float max = -Float.MAX_VALUE;

            for (Double value : values) {
                if (value == null || value.isNaN() || value.isInfinite()) continue;
                min = Math.min(min, value.floatValue());
                max = Math.max(max, value.floatValue());
            }

            if (min == Float.MAX_VALUE) return;

            float range = max - min;
            if (range == 0f) range = 1f;

            float pad = dp(getContext(), 2);
            float width = getWidth() - pad * 2;
            float height = getHeight() - pad * 2;

            if (width <= 0 || height <= 0) return;

            Path path = new Path();
            boolean started = false;
            int count = values.size();

            for (int i = 0; i < count; i++) {
                Double value = values.get(i);
                if (value == null || value.isNaN() || value.isInfinite()) continue;

                float x = pad + (width * i / (count - 1f));
                float y = pad + height
                        - ((value.floatValue() - min) / range) * height;

                if (!started) {
                    path.moveTo(x, y);
                    started = true;
                } else {
                    path.lineTo(x, y);
                }
            }

            if (!started) return;

            paint.setColor(lineColor);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(getContext(), 1.8f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private static class AiRobotBackdrop extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        AiRobotBackdrop(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            float w = getWidth();
            float h = getHeight();

            if (w <= 0 || h <= 0) return;

            float cx = w * 0.84f;
            float cy = h * 0.42f;
            float radius = Math.min(w, h) * 0.23f;

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(getContext(), 1f));
            paint.setColor(Color.argb(23, 0, 220, 255));

            for (int i = 0; i < 4; i++) {
                canvas.drawCircle(cx, cy, radius * (0.65f + i * 0.18f), paint);
            }

            paint.setColor(Color.argb(28, 245, 184, 0));
            canvas.drawCircle(cx, cy, radius * 1.35f, paint);

            paint.setColor(Color.argb(32, 0, 220, 255));
            canvas.drawLine(cx - radius * 1.5f, cy,
                    cx + radius * 1.5f, cy, paint);
            canvas.drawLine(cx, cy - radius * 1.5f,
                    cx, cy + radius * 1.5f, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(18, 0, 220, 255));

            RectF head = new RectF(
                    cx - radius * 0.55f,
                    cy - radius * 0.48f,
                    cx + radius * 0.55f,
                    cy + radius * 0.45f);

            canvas.drawRoundRect(head, radius * 0.22f, radius * 0.22f, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(getContext(), 2f));
            paint.setColor(Color.argb(65, 0, 220, 255));
            canvas.drawRoundRect(head, radius * 0.22f, radius * 0.22f, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(85, 0, 220, 255));

            float eyeY = cy - radius * 0.08f;
            canvas.drawCircle(cx - radius * 0.23f, eyeY, radius * 0.07f, paint);
            canvas.drawCircle(cx + radius * 0.23f, eyeY, radius * 0.07f, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(getContext(), 1.5f));
            paint.setColor(Color.argb(55, 245, 184, 0));

            Path mouth = new Path();
            mouth.moveTo(cx - radius * 0.17f, cy + radius * 0.20f);
            mouth.lineTo(cx + radius * 0.17f, cy + radius * 0.20f);
            canvas.drawPath(mouth, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(60, 0, 220, 255));

            for (int i = 0; i < 12; i++) {
                float angle = (float) (Math.PI * 2 * i / 12);
                float x = cx + (float) Math.cos(angle) * radius * 1.12f;
                float y = cy + (float) Math.sin(angle) * radius * 1.12f;
                canvas.drawCircle(x, y, dp(getContext(), 2f), paint);
            }
        }
    }

    private static int dp(Context context, float value) {
        return (int) (value
                * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
