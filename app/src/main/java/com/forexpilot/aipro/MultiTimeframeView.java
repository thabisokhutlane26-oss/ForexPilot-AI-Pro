package com.forexpilot.aipro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MultiTimeframeView extends View {

    private static final int EXPECTED_TIMEFRAMES = 6;

    private static final String[] TIMEFRAMES = {
            "5M",
            "15M",
            "30M",
            "1H",
            "4H",
            "1D"
    };

    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint timeframePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint signalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint detailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<MultiTimeframeEngine.TimeframeResult> results = new ArrayList<>();

    private final int panelColor = Color.rgb(14, 20, 31);
    private final int dividerColor = Color.rgb(28, 40, 60);
    private final int titleColor = Color.rgb(230, 238, 248);
    private final int timeframeColor = Color.rgb(175, 188, 205);
    private final int mutedColor = Color.rgb(145, 158, 175);
    private final int detailColor = Color.rgb(120, 136, 158);
    private final int buyColor = Color.rgb(40, 220, 125);
    private final int sellColor = Color.rgb(255, 70, 80);

    public MultiTimeframeView(Context context) {
        super(context);

        backgroundPaint.setStyle(Paint.Style.FILL);
        dividerPaint.setStyle(Paint.Style.STROKE);
        dividerPaint.setStrokeWidth(dp(1f));
        dividerPaint.setColor(dividerColor);

        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        timeframePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        signalPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        setBackgroundColor(Color.TRANSPARENT);
        setFocusable(true);
    }

    /**
     * Supplies the real MTF results.
     */
    public void setResults(List<MultiTimeframeEngine.TimeframeResult> newResults) {
        results.clear();
        if (newResults != null) {
            for (MultiTimeframeEngine.TimeframeResult r : newResults) {
                if (r != null) {
                    results.add(r);
                }
            }
        }
        invalidate();
    }

    /**
     * Clears all MTF results.
     */
    public void clearResults() {
        results.clear();
        invalidate();
    }

    public int getResultCount() {
        return results.size();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth = MeasureSpec.getSize(widthMeasureSpec);
        if (desiredWidth <= 0) {
            desiredWidth = dp(320f);
        }

        int desiredHeight = dp(340f);
        int resolvedWidth = resolveSize(desiredWidth, widthMeasureSpec);
        int resolvedHeight = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(resolvedWidth, resolvedHeight);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();
        if (width <= 0f || height <= 0f) {
            return;
        }

        float margin = dp(8f);
        float radius = dp(18f);
        float left = margin;
        float top = margin;
        float right = width - margin;
        float bottom = height - margin;

        if (right <= left || bottom <= top) {
            return;
        }

        backgroundPaint.setColor(panelColor);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, backgroundPaint);

        drawTitle(canvas, left, top);

        if (results.isEmpty()) {
            drawWaiting(canvas, left, top, right, bottom);
            return;
        }

        float headerBottomY = top + dp(40f);
        float footerTopY = bottom - dp(66f);
        float availableRowsHeight = Math.max(dp(120f), footerTopY - headerBottomY);
        float rowHeight = availableRowsHeight / TIMEFRAMES.length;

        drawTimeframes(canvas, left, right, headerBottomY, rowHeight);
        drawConfluence(canvas, left, right, footerTopY);
    }

    private void drawTitle(Canvas canvas, float left, float top) {
        titlePaint.setColor(titleColor);
        titlePaint.setTextSize(sp(14f));
        canvas.drawText(
                "MULTI-TIMEFRAME INTELLIGENCE",
                left + dp(12f),
                top + dp(24f),
                titlePaint
        );
    }

    private void drawTimeframes(
            Canvas canvas,
            float left,
            float right,
            float startY,
            float rowHeight
    ) {
        float xTf = left + dp(14f);
        float xDir = left + dp(88f);
        float xDetail = left + dp(156f);

        for (int i = 0; i < TIMEFRAMES.length; i++) {
            String timeframe = TIMEFRAMES[i];
            MultiTimeframeEngine.TimeframeResult result = findResult(timeframe);
            float centerY = startY + (i + 0.65f) * rowHeight;

            drawRow(canvas, timeframe, result, xTf, xDir, xDetail, centerY);
        }
    }

    private void drawRow(
            Canvas canvas,
            String timeframe,
            MultiTimeframeEngine.TimeframeResult result,
            float xTf,
            float xDir,
            float xDetail,
            float y
    ) {
        timeframePaint.setColor(timeframeColor);
        timeframePaint.setTextSize(sp(13f));
        canvas.drawText(timeframe, xTf, y, timeframePaint);

        String directionText = "WAIT";
        int directionColor = mutedColor;
        String detailText = "PENDING";

        if (result != null) {
            Signal.Direction direction = result.getDirection();
            if (direction == Signal.Direction.BUY) {
                directionText = "BUY";
                directionColor = buyColor;
                detailText = formatRowDetail(result, "CONFIRMED");
            } else if (direction == Signal.Direction.SELL) {
                directionText = "SELL";
                directionColor = sellColor;
                detailText = formatRowDetail(result, "CONFIRMED");
            } else {
                detailText = formatRowDetail(result, "WAIT");
            }
        }

        signalPaint.setColor(directionColor);
        signalPaint.setTextSize(sp(13f));
        canvas.drawText(directionText, xDir, y, signalPaint);

        detailPaint.setColor(detailColor);
        detailPaint.setTextSize(sp(11f));
        canvas.drawText(detailText, xDetail, y, detailPaint);
    }

    private String formatRowDetail(
            MultiTimeframeEngine.TimeframeResult result,
            String fallbackStatus
    ) {
        double rsi = result.getRsi();
        if (!Double.isNaN(rsi) && !Double.isInfinite(rsi) && rsi >= 0.0 && rsi <= 100.0) {
            return String.format(Locale.US, "%s • RSI %.0f", fallbackStatus, rsi);
        }
        return fallbackStatus;
    }

    private void drawConfluence(
            Canvas canvas,
            float left,
            float right,
            float footerTopY
    ) {
        canvas.drawLine(left + dp(12f), footerTopY - dp(6f), right - dp(12f), footerTopY - dp(6f), dividerPaint);

        MultiTimeframeEngine.ConfluenceResult confluence =
                MultiTimeframeEngine.calculateConfluence(results);

        if (confluence == null) {
            return;
        }

        int buy = confluence.getBuyCount();
        int sell = confluence.getSellCount();
        int wait = confluence.getWaitCount();
        int strength = confluence.getStrength();
        Signal.Direction direction = confluence.getDirection();

        String directionText = "WAIT";
        int directionColor = mutedColor;

        if (direction == Signal.Direction.BUY) {
            directionText = "BUY";
            directionColor = buyColor;
        } else if (direction == Signal.Direction.SELL) {
            directionText = "SELL";
            directionColor = sellColor;
        }

        float xLeft = left + dp(12f);
        float countsY = footerTopY + dp(14f);
        float summaryY = footerTopY + dp(38f);

        detailPaint.setColor(timeframeColor);
        detailPaint.setTextSize(sp(12f));
        canvas.drawText(
                String.format(
                        Locale.US,
                        "BUY %d   SELL %d   WAIT %d   (%d/%d)",
                        buy,
                        sell,
                        wait,
                        Math.min(results.size(), EXPECTED_TIMEFRAMES),
                        EXPECTED_TIMEFRAMES
                ),
                xLeft,
                countsY,
                detailPaint
        );

        signalPaint.setColor(directionColor);
        signalPaint.setTextSize(sp(14f));
        canvas.drawText("CONFLUENCE  " + directionText, xLeft, summaryY, signalPaint);

        detailPaint.setColor(timeframeColor);
        detailPaint.setTextSize(sp(12f));
        canvas.drawText(
                "STRENGTH  " + strength + "/6",
                xLeft + dp(155f),
                summaryY,
                detailPaint
        );
    }

    private void drawWaiting(
            Canvas canvas,
            float left,
            float top,
            float right,
            float bottom
    ) {
        detailPaint.setColor(mutedColor);
        detailPaint.setTextSize(sp(13f));
        float centerY = (top + bottom) / 2f + dp(4f);
        canvas.drawText("WAITING FOR MTF DATA", left + dp(14f), centerY, detailPaint);
    }

    private MultiTimeframeEngine.TimeframeResult findResult(String timeframe) {
        for (MultiTimeframeEngine.TimeframeResult result : results) {
            if (result == null) {
                continue;
            }
            if (timeframe.equalsIgnoreCase(result.getTimeframe())) {
                return result;
            }
        }
        return null;
    }

    private int dp(float value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    private float sp(float value) {
        return value * getContext().getResources().getDisplayMetrics().scaledDensity;
    }
}
