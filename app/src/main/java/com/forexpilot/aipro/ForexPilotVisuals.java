package com.forexpilot.aipro;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ForexPilotVisuals {

    public static final int COLOR_BG_DEEP = 0xFF060911;
    public static final int COLOR_BG_ELEVATED = 0xFF0D1322;
    public static final int COLOR_CARD_BG = 0xCC11192E;
    public static final int COLOR_CARD_GLASS = 0xB3151F38;
    public static final int COLOR_CARD_BORDER = 0x3364748B;
    public static final int COLOR_CARD_BORDER_GOLD = 0x66F59E0B;

    public static final int COLOR_TEXT_PRIMARY = 0xFFF8FAFC;
    public static final int COLOR_TEXT_SECONDARY = 0xFFCBD5E1;
    public static final int COLOR_TEXT_MUTED = 0xFF94A3B8;

    public static final int COLOR_GOLD = 0xFFF59E0B;
    public static final int COLOR_GOLD_BRIGHT = 0xFFFBBF24;
    public static final int COLOR_GOLD_SOFT = 0x33F59E0B;

    public static final int COLOR_BUY = 0xFF10B981;
    public static final int COLOR_BUY_SOFT = 0x2610B981;
    public static final int COLOR_SELL = 0xFFEF4444;
    public static final int COLOR_SELL_SOFT = 0x26EF4444;
    public static final int COLOR_WAIT = 0xFFF59E0B;
    public static final int COLOR_WAIT_SOFT = 0x26F59E0B;
    public static final int COLOR_CYAN = 0xFF38BDF8;
    public static final int COLOR_CYAN_SOFT = 0x2638BDF8;

    private ForexPilotVisuals() {
    }

    public static int dp(Context context, float value) {
        if (context == null) return Math.round(value * 2f);
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable createScreenBackground(boolean lightMode) {
        int topColor = lightMode ? 0xFFF8FAFC : 0xFF050811;
        int midColor = lightMode ? 0xFFEFF6FF : 0xFF0B1224;
        int botColor = lightMode ? 0xFFE2E8F0 : 0xFF070B14;
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{topColor, midColor, botColor});
        gd.setCornerRadius(0f);
        return gd;
    }

    public static GradientDrawable createCardDrawable(boolean lightMode, boolean highlighted) {
        int fill = lightMode ? 0xE6FFFFFF : COLOR_CARD_BG;
        int stroke = highlighted
                ? (lightMode ? 0xFFD97706 : COLOR_CARD_BORDER_GOLD)
                : (lightMode ? 0x220F172A : COLOR_CARD_BORDER);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(16f);
        gd.setStroke(highlighted ? 2 : 1, stroke);
        return gd;
    }

    public static GradientDrawable createHeroBannerDrawable(boolean lightMode) {
        int start = lightMode ? 0xFFFFFBEB : 0xFF1A160B;
        int end = lightMode ? 0xFFEFF6FF : 0xFF0E172A;
        int stroke = lightMode ? 0x44D97706 : 0x66F59E0B;
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        gd.setCornerRadius(18f);
        gd.setStroke(2, stroke);
        return gd;
    }

    public static GradientDrawable createPillDrawable(
            int bgColor, int strokeColor, float radiusDp, Context ctx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        if (strokeColor != Color.TRANSPARENT) {
            gd.setStroke(Math.max(1, dp(ctx, 1f)), strokeColor);
        }
        return gd;
    }

    public static GradientDrawable createScanButtonDrawable(boolean lightMode) {
        int start = lightMode ? 0xFFF59E0B : 0xFFD97706;
        int end = lightMode ? 0xFFD97706 : 0xFFB45309;
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{start, end});
        gd.setCornerRadius(14f);
        gd.setStroke(1, 0x88FDE68A);
        return gd;
    }

    public static GradientDrawable createNavBarDrawable(boolean lightMode) {
        int bg = lightMode ? 0xF2FFFFFF : 0xF0090E1A;
        int stroke = lightMode ? 0x220F172A : 0x33334155;
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(20f);
        gd.setStroke(1, stroke);
        return gd;
    }

    public static View createCardDivider(Context context) {
        View divider = new View(context);
        divider.setBackgroundColor(0x2294A3B8);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1f)));
        params.topMargin = dp(context, 8f);
        params.bottomMargin = dp(context, 8f);
        divider.setLayoutParams(params);
        return divider;
    }

    public static TextView createMtfProgressBadge(Context context) {
        TextView badge = new TextView(context);
        badge.setText("MTF 0/6");
        badge.setTextSize(10f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextColor(COLOR_TEXT_SECONDARY);
        badge.setPadding(dp(context, 8f), dp(context, 3f),
                dp(context, 8f), dp(context, 3f));
        badge.setBackground(createPillDrawable(
                0x2264748B, 0x4494A3B8, 10f, context));
        return badge;
    }

    public static void updateMtfProgressBadge(
            Context context, TextView badge, int completedCount,
            int totalCount, boolean scanning, boolean confirmed) {
        if (badge == null) return;
        int safeTotal = Math.max(1, totalCount);
        int safeDone = Math.max(0, Math.min(completedCount, safeTotal));
        if (confirmed) {
            badge.setText("MTF " + safeDone + "/" + safeTotal + " ✓");
            badge.setTextColor(COLOR_BUY);
            badge.setBackground(createPillDrawable(
                    COLOR_BUY_SOFT, COLOR_BUY, 10f, context));
        } else if (scanning) {
            badge.setText("MTF " + safeDone + "/" + safeTotal + " •");
            badge.setTextColor(COLOR_GOLD_BRIGHT);
            badge.setBackground(createPillDrawable(
                    COLOR_GOLD_SOFT, COLOR_GOLD, 10f, context));
        } else if (safeDone > 0) {
            badge.setText("MTF " + safeDone + "/" + safeTotal);
            badge.setTextColor(COLOR_CYAN);
            badge.setBackground(createPillDrawable(
                    COLOR_CYAN_SOFT, COLOR_CYAN, 10f, context));
        } else {
            badge.setText("MTF 0/" + safeTotal);
            badge.setTextColor(COLOR_TEXT_MUTED);
            badge.setBackground(createPillDrawable(
                    0x2264748B, 0x4494A3B8, 10f, context));
        }
    }

    public static void pulseView(View view) {
        if (view == null) return;
        view.animate().cancel();
        view.setScaleX(1f);
        view.setScaleY(1f);
        AnimatorSet set = new AnimatorSet();
        ObjectAnimator sx = ObjectAnimator.ofFloat(
                view, View.SCALE_X, 1f, 0.96f, 1.02f, 1f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(
                view, View.SCALE_Y, 1f, 0.96f, 1.02f, 1f);
        set.playTogether(sx, sy);
        set.setDuration(240);
        set.setInterpolator(new AccelerateDecelerateInterpolator());
        set.start();
    }

    public static ValueAnimator startScanButtonBreath(View button) {
        if (button == null) return null;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1800);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            float scale = 1f + (0.015f * t);
            button.setScaleX(scale);
            button.setScaleY(scale);
        });
        animator.start();
        return animator;
    }

    // Adds the uploaded robot image as a moving background behind screen content.
    public static View wrapWithAiRobotBackdrop(Context context, View foregroundContent) {
        FrameLayout wrapper = new FrameLayout(context);
        wrapper.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        AiRobotBackdropView robotView = new AiRobotBackdropView(context);
        wrapper.addView(robotView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        if (foregroundContent != null) {
            if (foregroundContent.getParent() instanceof ViewGroup) {
                ((ViewGroup) foregroundContent.getParent()).removeView(foregroundContent);
            }
            wrapper.addView(foregroundContent, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return wrapper;
    }

    public static final class AiRobotBackdropView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint imagePaint =
                new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint scanPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint robotFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint robotStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint visorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint eyePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Path wavePath = new Path();
        private final Path antennaPath = new Path();

        private final Bitmap robotBitmap;
        private final ValueAnimator backgroundAnimator;
        private float animationPhase = 0f;

        public AiRobotBackdropView(Context context) {
            super(context);

            int imageId = context.getResources().getIdentifier(
                    "forexpilot_ai_robot", "drawable", context.getPackageName());
            Bitmap decoded = imageId == 0
                    ? null : BitmapFactory.decodeResource(context.getResources(), imageId);
            robotBitmap = decoded;

            imagePaint.setAlpha(178);
            scanPaint.setColor(0x8838BDF8);
            scanPaint.setStrokeWidth(dp(context, 2f));

            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setStrokeWidth(1f);
            gridPaint.setColor(0x1438BDF8);

            wavePaint.setStyle(Paint.Style.STROKE);
            wavePaint.setStrokeWidth(2.5f);

            robotFillPaint.setStyle(Paint.Style.FILL);
            robotFillPaint.setColor(0xFF0E1628);

            robotStrokePaint.setStyle(Paint.Style.STROKE);
            robotStrokePaint.setStrokeWidth(2.5f);
            robotStrokePaint.setColor(0x6638BDF8);

            visorPaint.setStyle(Paint.Style.FILL);
            visorPaint.setColor(0xFF060B16);

            eyePaint.setStyle(Paint.Style.FILL);
            eyePaint.setColor(COLOR_GOLD_BRIGHT);

            accentPaint.setStyle(Paint.Style.FILL);
            accentPaint.setColor(0x44F59E0B);

            backgroundAnimator = ValueAnimator.ofFloat(0f, 1f);
            backgroundAnimator.setDuration(3200L);
            backgroundAnimator.setRepeatCount(ValueAnimator.INFINITE);
            backgroundAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            backgroundAnimator.addUpdateListener(animation -> {
                animationPhase = (float) animation.getAnimatedValue();
                invalidate();
            });
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (backgroundAnimator != null && !backgroundAnimator.isStarted()) {
                backgroundAnimator.start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            if (backgroundAnimator != null) backgroundAnimator.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            bgPaint.setShader(new LinearGradient(
                    0f, 0f, w * 0.6f, h,
                    new int[]{0xFF050811, 0xFF091224, 0xFF060913},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, bgPaint);

            // Draw the user's actual uploaded robot artwork when available.
            if (robotBitmap != null && !robotBitmap.isRecycled()) {
                float scale = Math.max(
                        w / robotBitmap.getWidth(), h / robotBitmap.getHeight());
                float drawW = robotBitmap.getWidth() * scale;
                float drawH = robotBitmap.getHeight() * scale;
                float breathing = 1f + 0.012f
                        * (float) Math.sin(animationPhase * Math.PI * 2d);
                float offsetY = dp(getContext(), 5f)
                        * (float) Math.sin(animationPhase * Math.PI * 2d);

                canvas.save();
                canvas.translate(
                        (w - drawW) * 0.5f,
                        (h - drawH) * 0.5f + offsetY);
                canvas.scale(breathing, breathing,
                        drawW * 0.5f, drawH * 0.5f);
                canvas.drawBitmap(robotBitmap, null,
                        new RectF(0f, 0f, drawW, drawH), imagePaint);
                canvas.restore();
            }

            float step = dp(getContext(), 32f);
            for (float x = 0f; x < w; x += step) {
                canvas.drawLine(x, 0f, x, h, gridPaint);
            }
            for (float y = 0f; y < h; y += step) {
                canvas.drawLine(0f, y, w, y, gridPaint);
            }

            wavePaint.setColor(0x2810B981);
            wavePath.reset();
            float baseY = h * 0.72f;
            for (float x = 0f; x <= w; x += 16f) {
                float y = baseY
                        - (float) Math.sin(x * 0.012f) * dp(getContext(), 28f)
                        - (float) Math.cos(x * 0.025f) * dp(getContext(), 12f);
                if (x == 0f) wavePath.moveTo(x, y);
                else wavePath.lineTo(x, y);
            }
            canvas.drawPath(wavePath, wavePaint);

            if (robotBitmap != null && !robotBitmap.isRecycled()) {
                float scanY = (float) (h * (0.22d + 0.56d * animationPhase));
                canvas.drawLine(0f, scanY, w, scanY, scanPaint);
                return;
            }

            // Safe fallback robot if the uploaded drawable cannot be found.
            float d = getContext().getResources().getDisplayMetrics().density;
            float cx = w * 0.5f;
            float cy = h * 0.46f;
            float haloRadius = Math.min(w, h) * 0.34f;
            canvas.drawCircle(cx, cy, haloRadius, accentPaint);

            float headW = Math.min(w * 0.42f, 170f * d);
            float headH = headW * 0.78f;
            float headLeft = cx - headW * 0.5f;
            float headTop = cy - headH * 0.65f;
            RectF headRect = new RectF(
                    headLeft, headTop, headLeft + headW, headTop + headH);

            antennaPath.reset();
            antennaPath.moveTo(cx, headTop);
            antennaPath.lineTo(cx, headTop - 22f * d);
            canvas.drawPath(antennaPath, robotStrokePaint);
            canvas.drawCircle(cx, headTop - 26f * d, 5f * d, eyePaint);

            canvas.drawRoundRect(headRect, 24f * d, 24f * d, robotFillPaint);
            canvas.drawRoundRect(headRect, 24f * d, 24f * d, robotStrokePaint);

            float visorPadX = headW * 0.14f;
            float visorTop = headTop + headH * 0.24f;
            float visorBottom = headTop + headH * 0.72f;
            RectF visorRect = new RectF(
                    headLeft + visorPadX, visorTop,
                    headLeft + headW - visorPadX, visorBottom);
            canvas.drawRoundRect(visorRect, 14f * d, 14f * d, visorPaint);

            float eyeY = (visorTop + visorBottom) * 0.5f;
            float eyeOffsetX = headW * 0.16f;
            float eyeRadius = Math.max(5f * d, headW * 0.055f);
            canvas.drawCircle(cx - eyeOffsetX, eyeY, eyeRadius, eyePaint);
            canvas.drawCircle(cx + eyeOffsetX, eyeY, eyeRadius, eyePaint);

            float neckTop = headTop + headH;
            float neckBottom = neckTop + 14f * d;
            canvas.drawLine(cx - 10f * d, neckTop,
                    cx - 10f * d, neckBottom, robotStrokePaint);
            canvas.drawLine(cx + 10f * d, neckTop,
                    cx + 10f * d, neckBottom, robotStrokePaint);

            float torsoW = headW * 1.18f;
            float torsoH = headH * 1.15f;
            RectF torsoRect = new RectF(
                    cx - torsoW * 0.5f, neckBottom,
                    cx + torsoW * 0.5f, neckBottom + torsoH);
            canvas.drawRoundRect(torsoRect, 20f * d, 20f * d, robotFillPaint);
            canvas.drawRoundRect(torsoRect, 20f * d, 20f * d, robotStrokePaint);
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
            textPaint.setTypeface(Typeface.create(
                    Typeface.SANS_SERIF, Typeface.BOLD));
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
            int desiredW = dp(getContext(), 44);
            int desiredH = dp(getContext(), 22);
            setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec),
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
            drawMiniFlag(canvas, 0f, 0f, halfW, h, radius, baseCode, true);
            drawMiniFlag(canvas, halfW + gap, 0f, halfW, h, radius, quoteCode, false);
        }

        private void drawMiniFlag(Canvas canvas, float left, float top,
                float width, float height, float radius, String code, boolean isBase) {
            RectF rect = new RectF(left, top, left + width, top + height);
            int save = canvas.save();
            canvas.clipRect(rect);
            bgPaint.setStyle(Paint.Style.FILL);
            stripePaint.setStyle(Paint.Style.FILL);

            if (code.startsWith("EUR")) {
                bgPaint.setColor(0xFF1D4ED8);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFFACC15);
                canvas.drawCircle(rect.centerX(), rect.centerY(),
                        Math.min(width, height) * 0.24f, stripePaint);
            } else if (code.startsWith("USD") || code.startsWith("US")) {
                bgPaint.setColor(0xFFF8FAFC);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFDC2626);
                float stripeH = height / 5f;
                for (int i = 0; i < 5; i += 2) {
                    canvas.drawRect(left, top + i * stripeH,
                            left + width, top + (i + 1) * stripeH, stripePaint);
                }
                bgPaint.setColor(0xFF1E3A8A);
                canvas.drawRect(left, top, left + width * 0.45f,
                        top + height * 0.55f, bgPaint);
            } else if (code.startsWith("GBP") || code.startsWith("GB")) {
                bgPaint.setColor(0xFF1E3A8A);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(Color.WHITE);
                canvas.drawRect(left, rect.centerY() - height * 0.14f,
                        left + width, rect.centerY() + height * 0.14f, stripePaint);
                canvas.drawRect(rect.centerX() - width * 0.14f, top,
                        rect.centerX() + width * 0.14f, top + height, stripePaint);
                stripePaint.setColor(0xFFDC2626);
                canvas.drawRect(left, rect.centerY() - height * 0.08f,
                        left + width, rect.centerY() + height * 0.08f, stripePaint);
                canvas.drawRect(rect.centerX() - width * 0.08f, top,
                        rect.centerX() + width * 0.08f, top + height, stripePaint);
            } else if (code.startsWith("JPY") || code.startsWith("JP")) {
                bgPaint.setColor(0xFFF8FAFC);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFDC2626);
                canvas.drawCircle(rect.centerX(), rect.centerY(),
                        Math.min(width, height) * 0.28f, stripePaint);
            } else if (code.startsWith("XAU") || code.startsWith("AU")) {
                bgPaint.setColor(0xFF3A2A08);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(COLOR_GOLD);
                canvas.drawCircle(rect.centerX(), rect.centerY(),
                        Math.min(width, height) * 0.25f, stripePaint);
            } else if (code.startsWith("NZD") || code.startsWith("NZ")) {
                bgPaint.setColor(0xFF1E3A8A);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
                stripePaint.setColor(0xFFDC2626);
                canvas.drawCircle(left + width * 0.72f, top + height * 0.35f,
                        dp(getContext(), 2f), stripePaint);
                canvas.drawCircle(left + width * 0.72f, top + height * 0.70f,
                        dp(getContext(), 2f), stripePaint);
            } else {
                bgPaint.setColor(isBase ? 0xFF1F2937 : 0xFF111827);
                canvas.drawRoundRect(rect, radius, radius, bgPaint);
            }

            bgPaint.setColor(0x66000000);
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
            int desiredW = dp(getContext(), 48);
            int desiredH = dp(getContext(), 18);
            setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec),
                    resolveSize(desiredH, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f || values.isEmpty()) return;

            float padX = dp(getContext(), 2);
            float padY = dp(getContext(), 3);
            float drawW = Math.max(1f, w - padX * 2f);
            float drawH = Math.max(1f, h - padY * 2f);

            if (values.size() == 1) {
                float cy = padY + drawH * 0.5f;
                canvas.drawCircle(padX + drawW * 0.5f, cy,
                        dp(getContext(), 2.2f), dotPaint);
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
                float norm = span > 0.0
                        ? (float) ((values.get(i) - minVal) / span) : 0.5f;
                float y = padY + drawH * (1f - norm);
                if (i == 0) linePath.moveTo(x, y);
                else linePath.lineTo(x, y);
                lastX = x;
                lastY = y;
            }
            canvas.drawPath(linePath, linePaint);
            canvas.drawCircle(lastX, lastY, dp(getContext(), 2.2f), dotPaint);
        }
    }
}
