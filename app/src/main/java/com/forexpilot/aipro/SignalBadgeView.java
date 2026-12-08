package com.forexpilot.aipro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

public class SignalBadgeView extends View {

    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint detailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final int bgColor = Color.rgb(14, 20, 31);
    private final int buyColor = Color.rgb(40, 220, 125);
    private final int sellColor = Color.rgb(255, 70, 80);
    private final int neutralColor = Color.rgb(145, 158, 175);
    private final int timeframeColor = Color.rgb(180, 190, 205);
    private final int mutedDetailColor = Color.rgb(120, 132, 150);

    private Signal signal;

    public SignalBadgeView(Context context) {
        super(context);

        setBackgroundColor(Color.TRANSPARENT);

        backgroundPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.5f));

        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        detailPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        setFocusable(true);
    }

    /**
     * Displays a real signal.
     */
    public void setSignal(Signal signal) {
        this.signal = signal;
        invalidate();
    }

    /**
     * Clears the displayed signal.
     */
    public void clearSignal() {
        this.signal = null;
        invalidate();
    }

    public boolean hasSignal() {
        return signal != null;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth = MeasureSpec.getSize(widthMeasureSpec);
        if (desiredWidth <= 0) {
            desiredWidth = dp(280f);
        }

        int desiredHeight = dp(96f);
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

        float inset = dp(4f);
        float radius = dp(12f);
        float left = inset;
        float top = inset;
        float right = width - inset;
        float bottom = height - inset;

        if (right <= left || bottom <= top) {
            return;
        }

        int accentColor = getAccentColor();

        backgroundPaint.setColor(bgColor);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, backgroundPaint);

        borderPaint.setColor(accentColor);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, borderPaint);

        if (signal == null) {
            drawWaiting(canvas, left, top, right, bottom);
            return;
        }

        Signal.Direction direction = signal.getDirection();
        String directionText;
        if (direction == Signal.Direction.BUY) {
            directionText = "BUY";
        } else if (direction == Signal.Direction.SELL) {
            directionText = "SELL";
        } else {
            directionText = "WAIT";
        }

        float padX = dp(14f);
        float maxDirectionSize = sp(24f);
        float directionSize = Math.min(maxDirectionSize, (bottom - top) * 0.42f);
        titlePaint.setColor(accentColor);
        titlePaint.setTextSize(directionSize);

        float directionY = top + directionSize + dp(6f);
        canvas.drawText(directionText, left + padX, directionY, titlePaint);

        detailPaint.setColor(timeframeColor);
        detailPaint.setTextSize(sp(12f));

        String timeframe = signal.getTimeframe();
        if (timeframe == null || timeframe.trim().isEmpty()) {
            timeframe = "UNKNOWN";
        } else {
            timeframe = timeframe.trim().toUpperCase(Locale.US);
        }

        canvas.drawText(
                "TIMEFRAME  " + timeframe,
                left + padX,
                bottom - dp(10f),
                detailPaint
        );

        double entry = signal.getEntry();
        if (MarketPriceFormatter.isValid(entry)) {
            String formattedPrice = MarketPriceFormatter.format(signal.getSymbol(), entry);
            String entryText = "ENTRY  " + formattedPrice;

            detailPaint.setTextSize(sp(12f));
            float textWidth = detailPaint.measureText(entryText);
            float xPos = Math.max(left + padX, right - padX - textWidth);
            float yPos = top + dp(20f);

            canvas.drawText(entryText, xPos, yPos, detailPaint);
        }
    }

    private void drawWaiting(
            Canvas canvas,
            float left,
            float top,
            float right,
            float bottom
    ) {
        float padX = dp(14f);

        titlePaint.setColor(neutralColor);
        titlePaint.setTextSize(Math.min(sp(20f), (bottom - top) * 0.36f));
        canvas.drawText("WAIT", left + padX, top + titlePaint.getTextSize() + dp(6f), titlePaint);

        detailPaint.setColor(mutedDetailColor);
        detailPaint.setTextSize(sp(11f));
        canvas.drawText("NO CONFIRMED SIGNAL", left + padX, bottom - dp(10f), detailPaint);
    }

    private int getAccentColor() {
        if (signal == null) {
            return neutralColor;
        }

        Signal.Direction direction = signal.getDirection();
        if (direction == Signal.Direction.BUY) {
            return buyColor;
        }
        if (direction == Signal.Direction.SELL) {
            return sellColor;
        }
        return neutralColor;
    }

    private int dp(float value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    private float sp(float value) {
        return value * getContext().getResources().getDisplayMetrics().scaledDensity;
    }
}
