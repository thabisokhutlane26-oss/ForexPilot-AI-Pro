package com.forexpilot.aipro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

public class TradeLevelView extends View {

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path markerPath = new Path();

    private final int buyGreen = Color.rgb(40, 220, 125);
    private final int sellRed = Color.rgb(255, 70, 80);
    private final int neutralGray = Color.rgb(145, 158, 175);

    private Signal signal;

    private double visibleHigh = Double.NaN;
    private double visibleLow = Double.NaN;

    private boolean showLabels = true;

    public TradeLevelView(Context context) {
        super(context);

        setBackgroundColor(Color.TRANSPARENT);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(1.25f));

        markerPaint.setStyle(Paint.Style.FILL);

        textPaint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextSize(sp(11f));

        setFocusable(true);
    }

    /**
     * Sets the real signal whose trade levels
     * should be displayed.
     */
    public void setSignal(Signal signal) {
        this.signal = signal;
        invalidate();
    }

    /**
     * Clears all trade levels.
     */
    public void clearSignal() {
        this.signal = null;
        invalidate();
    }

    /**
     * Sets the visible price range used to
     * convert prices into screen coordinates.
     */
    public void setPriceRange(double high, double low) {
        if (!isValidPrice(high) || !isValidPrice(low) || high <= low) {
            visibleHigh = Double.NaN;
            visibleLow = Double.NaN;
        } else {
            visibleHigh = high;
            visibleLow = low;
        }
        invalidate();
    }

    public void setShowLabels(boolean show) {
        showLabels = show;
        invalidate();
    }

    public boolean hasSignal() {
        return signal != null
                && signal.getDirection() != null
                && signal.getDirection() != Signal.Direction.WAIT;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (!hasSignal() || !hasValidRange()) {
            return;
        }

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        drawTradeLevels(canvas, width, height);
        drawSignalMarker(canvas, width, height);
    }

    private void drawTradeLevels(Canvas canvas, int width, int height) {
        Signal.Direction direction = signal.getDirection();
        int entryColor = getEntryColor(direction);

        double entry = signal.getEntry();
        double stopLoss = signal.getStopLoss();
        double tp1 = signal.getTakeProfit1();
        double tp2 = signal.getTakeProfit2();
        double tp3 = signal.getTakeProfit3();

        if (isValidPrice(entry)) {
            drawLevel(canvas, width, height, entry, entryColor, "ENTRY");
        }
        if (isValidPrice(stopLoss)) {
            drawLevel(canvas, width, height, stopLoss, sellRed, "SL");
        }
        if (isValidPrice(tp1)) {
            drawLevel(canvas, width, height, tp1, buyGreen, "TP1");
        }
        if (isValidPrice(tp2)) {
            drawLevel(canvas, width, height, tp2, buyGreen, "TP2");
        }
        if (isValidPrice(tp3)) {
            drawLevel(canvas, width, height, tp3, buyGreen, "TP3");
        }
    }

    private void drawLevel(
            Canvas canvas,
            int width,
            int height,
            double price,
            int color,
            String label
    ) {
        float y = priceToY(price, height);
        if (Float.isNaN(y)) {
            return;
        }

        linePaint.setColor(color);
        linePaint.setStrokeWidth(dp(1.25f));
        linePaint.setStyle(Paint.Style.STROKE);

        canvas.drawLine(0f, y, width, y, linePaint);

        if (!showLabels) {
            return;
        }

        textPaint.setColor(color);
        textPaint.setTextSize(sp(11f));
        textPaint.setStyle(Paint.Style.FILL);

        String formattedPrice = MarketPriceFormatter.format(signal.getSymbol(), price);
        String priceText = label + "  " + formattedPrice;

        float textWidth = textPaint.measureText(priceText);
        float pad = dp(6f);
        float x = Math.max(pad, width - textWidth - pad);
        float baseline = Math.max(sp(12f) + dp(2f), y - dp(4f));

        canvas.drawText(priceText, x, baseline, textPaint);
    }

    private void drawSignalMarker(Canvas canvas, int width, int height) {
        double entry = signal.getEntry();
        float y = priceToY(entry, height);
        if (Float.isNaN(y) || width <= 0) {
            return;
        }

        boolean buy = signal.getDirection() == Signal.Direction.BUY;
        int color = buy ? buyGreen : sellRed;

        markerPaint.setColor(color);
        markerPaint.setStyle(Paint.Style.FILL);

        markerPath.reset();
        float centerX = dp(18f);
        float halfSpan = dp(9f);
        float tipOffset = dp(6f);

        if (buy) {
            markerPath.moveTo(centerX, y - halfSpan);
            markerPath.lineTo(centerX - tipOffset, y);
            markerPath.lineTo(centerX, y + halfSpan);
        } else {
            markerPath.moveTo(centerX, y + halfSpan);
            markerPath.lineTo(centerX - tipOffset, y);
            markerPath.lineTo(centerX, y - halfSpan);
        }
        markerPath.close();

        canvas.drawPath(markerPath, markerPaint);

        textPaint.setColor(color);
        textPaint.setTextSize(sp(11f));
        canvas.drawText(buy ? "BUY" : "SELL", dp(30f), y + dp(4f), textPaint);
    }

    private float priceToY(double price, int height) {
        if (!hasValidRange() || !isValidPrice(price) || height <= 0) {
            return Float.NaN;
        }

        double span = visibleHigh - visibleLow;
        if (span <= 0.0 || !Double.isFinite(span)) {
            return Float.NaN;
        }

        double normalized = (price - visibleLow) / span;
        if (!Double.isFinite(normalized)) {
            return Float.NaN;
        }

        normalized = Math.max(0.0, Math.min(1.0, normalized));

        float pad = dp(6f);
        float top = pad;
        float bottom = Math.max(top + 1f, height - pad);

        return (float) (bottom - normalized * (bottom - top));
    }

    private boolean hasValidRange() {
        return isValidPrice(visibleHigh)
                && isValidPrice(visibleLow)
                && visibleHigh > visibleLow;
    }

    private boolean isValidPrice(double price) {
        return !Double.isNaN(price)
                && !Double.isInfinite(price)
                && price > 0.0;
    }

    private int getEntryColor(Signal.Direction direction) {
        if (direction == Signal.Direction.BUY) {
            return buyGreen;
        }
        if (direction == Signal.Direction.SELL) {
            return sellRed;
        }
        return neutralGray;
    }

    private float dp(float value) {
        return value * getContext().getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return value * getContext().getResources().getDisplayMetrics().scaledDensity;
    }
}
