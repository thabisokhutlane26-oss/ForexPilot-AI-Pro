package com.forexpilot.aipro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RsiChartView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path rsiPath = new Path();

    private final List<Double> rsiValues = new ArrayList<>();

    private final int bgColor = Color.rgb(10, 15, 25);
    private final int borderColor = Color.rgb(45, 55, 70);
    private final int overboughtColor = Color.rgb(255, 80, 90);
    private final int overboughtLabelColor = Color.rgb(255, 100, 110);
    private final int midLineColor = Color.rgb(80, 100, 125);
    private final int oversoldColor = Color.rgb(40, 220, 125);
    private final int labelMutedColor = Color.rgb(145, 158, 175);
    private final int rsiLineColor = Color.rgb(70, 150, 255);

    private static final double RSI_MIN = 0.0;
    private static final double RSI_MAX = 100.0;
    private static final double RSI_OVERBOUGHT = 70.0;
    private static final double RSI_MID = 50.0;
    private static final double RSI_OVERSOLD = 30.0;

    public RsiChartView(Context context) {
        super(context);

        setBackgroundColor(bgColor);
        paint.setStrokeWidth(dp(1.25f));
        setFocusable(true);
    }

    /**
     * Updates the RSI panel with real RSI values.
     */
    public void setRsiValues(List<Double> values) {
        rsiValues.clear();

        if (values != null) {
            for (Double value : values) {
                if (value != null && Double.isFinite(value)) {
                    double safeValue = Math.max(
                            RSI_MIN,
                            Math.min(RSI_MAX, value)
                    );
                    rsiValues.add(safeValue);
                }
            }
        }

        invalidate();
    }

    /**
     * Calculates the RSI series directly from candles.
     *
     * This allows the component to work independently
     * before MainActivity integration.
     */
    public void setCandles(List<Candle> candles, int period) {
        rsiValues.clear();

        if (candles == null
                || period <= 0
                || candles.size() <= period) {
            invalidate();
            return;
        }

        for (int end = period; end < candles.size(); end++) {
            List<Candle> section = candles.subList(0, end + 1);
            double rsi = IndicatorEngine.rsi(section, period);

            if (Double.isFinite(rsi)) {
                double safeValue = Math.max(
                        RSI_MIN,
                        Math.min(RSI_MAX, rsi)
                );
                rsiValues.add(safeValue);
            }
        }

        invalidate();
    }

    public void clearRsi() {
        rsiValues.clear();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth = MeasureSpec.getSize(widthMeasureSpec);
        if (desiredWidth <= 0) {
            desiredWidth = dp(320f);
        }

        int desiredHeight = dp(130f);
        int resolvedWidth = resolveSize(desiredWidth, widthMeasureSpec);
        int resolvedHeight = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(resolvedWidth, resolvedHeight);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        float left = dp(24f);
        float right = dp(12f);
        float top = dp(14f);
        float bottom = dp(16f);

        float chartWidth = width - left - right;
        float chartHeight = height - top - bottom;
        if (chartWidth <= 1f || chartHeight <= 1f) {
            return;
        }

        drawBackground(canvas, width, left, top, right, bottom);
        drawReferenceLines(canvas, left, right, top, chartHeight);
        drawLabels(canvas, left, top, chartHeight);

        if (rsiValues.isEmpty()) {
            drawWaitingMessage(canvas, width, height);
            return;
        }

        drawRsiLine(canvas, left, top, chartWidth, chartHeight);
    }

    private void drawBackground(
            Canvas canvas,
            int width,
            float left,
            float top,
            float right,
            float bottom
    ) {
        canvas.drawColor(bgColor);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(borderColor);

        canvas.drawRect(
                left,
                top,
                width - right,
                bottom,
                paint
        );

        paint.setStyle(Paint.Style.FILL);
    }

    private void drawReferenceLines(
            Canvas canvas,
            float left,
            float right,
            float top,
            float chartHeight
    ) {
        float y70 = rsiToY(RSI_OVERBOUGHT, top, chartHeight);
        float y50 = rsiToY(RSI_MID, top, chartHeight);
        float y30 = rsiToY(RSI_OVERSOLD, top, chartHeight);

        drawReferenceLine(canvas, left, right, y70, overboughtColor);
        drawReferenceLine(canvas, left, right, y50, midLineColor);
        drawReferenceLine(canvas, left, right, y30, oversoldColor);
    }

    private void drawReferenceLine(
            Canvas canvas,
            float left,
            float right,
            float y,
            int color
    ) {
        if (!Float.isFinite(y)) {
            return;
        }

        paint.setColor(color);
        paint.setStrokeWidth(dp(1f));
        paint.setStyle(Paint.Style.STROKE);

        canvas.drawLine(
                left,
                y,
                getWidth() - right,
                y,
                paint
        );

        paint.setStyle(Paint.Style.FILL);
    }

    private void drawLabels(
            Canvas canvas,
            float left,
            float top,
            float chartHeight
    ) {
        float levelSize = sp(10f);
        float verticalOffset = levelSize * 0.35f;
        float xLabel = dp(3f);

        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(levelSize);
        paint.setStyle(Paint.Style.FILL);

        paint.setColor(overboughtLabelColor);
        canvas.drawText(
                "70",
                xLabel,
                rsiToY(RSI_OVERBOUGHT, top, chartHeight) + verticalOffset,
                paint
        );

        paint.setColor(labelMutedColor);
        canvas.drawText(
                "50",
                xLabel,
                rsiToY(RSI_MID, top, chartHeight) + verticalOffset,
                paint
        );

        paint.setColor(oversoldColor);
        canvas.drawText(
                "30",
                xLabel,
                rsiToY(RSI_OVERSOLD, top, chartHeight) + verticalOffset,
                paint
        );

        paint.setColor(labelMutedColor);
        paint.setTextSize(sp(10f));
        canvas.drawText(
                "RSI 14",
                left + dp(6f),
                top + sp(12f),
                paint
        );
    }

    private void drawRsiLine(
            Canvas canvas,
            float left,
            float top,
            float chartWidth,
            float chartHeight
    ) {
        if (rsiValues.size() < 2) {
            return;
        }

        float step = chartWidth / (rsiValues.size() - 1);
        rsiPath.reset();

        boolean hasPoint = false;
        float lastX = left;
        float lastY = top;

        for (int i = 0; i < rsiValues.size(); i++) {
            double value = rsiValues.get(i);
            if (!Double.isFinite(value)) {
                continue;
            }

            float x = left + i * step;
            float y = rsiToY(value, top, chartHeight);
            if (!Float.isFinite(x) || !Float.isFinite(y)) {
                continue;
            }

            if (!hasPoint) {
                rsiPath.moveTo(x, y);
                hasPoint = true;
            } else {
                rsiPath.lineTo(x, y);
            }

            lastX = x;
            lastY = y;
        }

        if (!hasPoint) {
            return;
        }

        paint.setColor(rsiLineColor);
        paint.setStrokeWidth(dp(1.75f));
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawPath(rsiPath, paint);

        paint.setStyle(Paint.Style.FILL);

        double latest = rsiValues.get(rsiValues.size() - 1);
        if (!Double.isFinite(latest)) {
            return;
        }

        float latestX = left + chartWidth;
        float latestY = rsiToY(latest, top, chartHeight);
        if (!Float.isFinite(lastX) || !Float.isFinite(lastY)) {
            latestX = lastX;
            latestY = lastY;
        }

        paint.setColor(Color.WHITE);
        canvas.drawCircle(latestX, latestY, dp(3f), paint);

        paint.setTextSize(sp(10.5f));
        String latestText = String.format(Locale.US, "%.2f", latest);
        float textWidth = paint.measureText(latestText);
        float textX = Math.max(
                left + dp(4f),
                Math.min(latestX - textWidth - dp(6f), left + chartWidth - textWidth - dp(4f))
        );
        float textY = Math.max(top + sp(12f), latestY - dp(6f));

        canvas.drawText(latestText, textX, textY, paint);
    }

    private float rsiToY(double rsi, float top, float chartHeight) {
        double clamped = Math.max(RSI_MIN, Math.min(RSI_MAX, rsi));
        double normalized = (clamped - RSI_MIN) / (RSI_MAX - RSI_MIN);
        return (float) (top + chartHeight * (1.0 - normalized));
    }

    private void drawWaitingMessage(Canvas canvas, int width, int height) {
        paint.setColor(labelMutedColor);
        paint.setTextSize(sp(12f));
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);

        canvas.drawText(
                "WAITING FOR RSI DATA",
                width / 2f,
                height / 2f + sp(4f),
                paint
        );

        paint.setTextAlign(Paint.Align.LEFT);
    }

    private int dp(float value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    private float sp(float value) {
        return value * getContext().getResources().getDisplayMetrics().scaledDensity;
    }
}
