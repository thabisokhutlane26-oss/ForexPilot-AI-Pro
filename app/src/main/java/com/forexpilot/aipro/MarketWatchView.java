package com.forexpilot.aipro;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class MarketWatchView extends LinearLayout {

    public interface OnMarketSelectedListener {
        void onMarketSelected(String symbol);
    }

    private static final String[] SYMBOLS = {
            "XAU/USD", "EUR/USD", "GBP/USD",
            "USD/JPY", "NZD/USD"
    };

    private static final String[] TIMEFRAMES = {
            "5M", "15M", "30M", "1H", "4H", "1D"
    };

    private static final long REQUEST_GAP_MS = 8000L;

    private static final int BG = Color.rgb(8, 13, 22);
    private static final int CARD = Color.rgb(17, 26, 40);
    private static final int BORDER = Color.rgb(39, 54, 74);
    private static final int WHITE = Color.rgb(242, 247, 255);
    private static final int MUTED = Color.rgb(143, 159, 180);
    private static final int GREEN = Color.rgb(30, 205, 135);
    private static final int RED = Color.rgb(242, 83, 96);
    private static final int GOLD = Color.rgb(222, 178, 76);
    private static final int BLUE = Color.rgb(55, 145, 255);

    private final Activity activity;
    private final MarketDataProvider provider;
    private final OnMarketSelectedListener listener;
    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final MarketRow[] rows =
            new MarketRow[SYMBOLS.length];

    private Button scanButton;
    private TextView statusView;

    private int requestIndex;
    private int completedRequests;
    private int failedRequests;
    private int generation;
    private boolean scanning;
    private String lastError = "";

    private static class MarketRow {
        final String symbol;
        final String[] patternLines =
                new String[TIMEFRAMES.length];

        TextView price;
        TextView change;
        TextView direction;
        TextView structure;
        TextView patterns;

        MarketWatchEngine.Result marketResult;

        MarketRow(String symbol) {
            this.symbol = symbol;

            for (int i = 0; i < patternLines.length; i++) {
                if ("15M".equals(TIMEFRAMES[i])
                        || "1H".equals(TIMEFRAMES[i])) {
                    patternLines[i] =
                            TIMEFRAMES[i] + " • WAITING";
                } else {
                    patternLines[i] =
                            TIMEFRAMES[i] + " • TREND CONTEXT ONLY";
                }
            }
        }
    }

    public MarketWatchView(
            Activity activity,
            MarketDataProvider provider,
            OnMarketSelectedListener listener
    ) {
        super(activity);

        this.activity = activity;
        this.provider = provider;
        this.listener = listener;

        setOrientation(VERTICAL);
        setBackgroundColor(BG);
        setPadding(dp(9), dp(7), dp(9), dp(7));

        buildScreen();
    }

    private void buildScreen() {
        TextView title = text(
                "MARKET WATCH",
                20, WHITE, true
        );
        addView(title);

        TextView subtitle = text(
                "LIVE MARKETS  •  PRICE ACTION",
                10, BLUE, true
        );
        addView(subtitle, topParams(3));

        scanButton = new Button(activity);
        scanButton.setText("SCAN ALL 5 MARKETS");
        scanButton.setAllCaps(false);
        scanButton.setTextSize(12);
        scanButton.setTypeface(
                Typeface.DEFAULT, Typeface.BOLD);
        scanButton.setTextColor(Color.WHITE);
        scanButton.setBackground(round(BLUE, BLUE, 10));
        scanButton.setOnClickListener(v -> startScan());

        addView(scanButton, fixedParams(44, 8));

        statusView = text(
                "READY • Tap to scan market data",
                10, MUTED, false
        );
        addView(statusView, topParams(6));

        LinearLayout headings = new LinearLayout(activity);
        headings.setOrientation(HORIZONTAL);
        headings.setGravity(Gravity.CENTER_VERTICAL);
        headings.setPadding(dp(8), dp(7), dp(8), dp(7));
        headings.setBackground(round(CARD, BORDER, 8));

        TextView marketHeading = text(
                "MARKET / STRUCTURE", 9, MUTED, true);
        headings.addView(marketHeading,
                new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView changeHeading = text(
                "CHANGE", 9, MUTED, true);
        changeHeading.setGravity(Gravity.END);
        headings.addView(changeHeading);

        addView(headings, topParams(8));

        for (int i = 0; i < SYMBOLS.length; i++) {
            rows[i] = new MarketRow(SYMBOLS[i]);
            buildMarketRow(rows[i]);
        }

        TextView footer = text(
                "PATTERNS: 15M AND 1H ONLY  •  "
                        + "OTHER TIMEFRAMES: TREND CONTEXT",
                9, GOLD, true
        );
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(4), dp(7), dp(4), dp(4));
        addView(footer, topParams(5));
    }

    private void buildMarketRow(MarketRow row) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(9), dp(7), dp(9), dp(7));
        card.setBackground(round(CARD, BORDER, 9));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        0,
                        1f
                );
        cardParams.topMargin = dp(5);
        addView(card, cardParams);

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView symbol = text(
                row.symbol.replace("/", ""),
                13, WHITE, true
        );
        top.addView(symbol, new LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f));

        row.change = text("--", 12, MUTED, true);
        row.change.setGravity(Gravity.END);
        top.addView(row.change);

        card.addView(top);

        row.price = text(
                "PRICE  --",
                10, BLUE, true
        );
        card.addView(row.price, topParams(3));

        row.direction = text(
                "DIRECTION  WAITING",
                10, GOLD, true
        );
        card.addView(row.direction, topParams(2));

        row.structure = text(
                "STRUCTURE  WAITING",
                10, WHITE, false
        );
        card.addView(row.structure, topParams(2));

        row.patterns = text(
                "15M • WAITING     |     1H • WAITING",
                9, MUTED, false
        );
        card.addView(row.patterns, topParams(3));

        card.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMarketSelected(row.symbol);
            }
        });
    }

    private void startScan() {
        if (scanning) return;

        if (provider == null) {
            setStatus("MARKET DATA NOT CONNECTED", RED);
            return;
        }

        generation++;
        handler.removeCallbacksAndMessages(null);

        requestIndex = 0;
        completedRequests = 0;
        failedRequests = 0;
        lastError = "";
        scanning = true;

        for (MarketRow row : rows) {
            row.marketResult = null;

            for (int i = 0; i < TIMEFRAMES.length; i++) {
                if ("15M".equals(TIMEFRAMES[i])
                        || "1H".equals(TIMEFRAMES[i])) {
                    row.patternLines[i] =
                            TIMEFRAMES[i] + " • LOADING";
                } else {
                    row.patternLines[i] =
                            TIMEFRAMES[i] + " • TREND ONLY";
                }
            }

            updatePatternText(row);
            row.price.setText("PRICE  LOADING");
            row.change.setText("--");
            row.direction.setText("DIRECTION  SCANNING");
            row.structure.setText("STRUCTURE  SCANNING");
        }

        scanButton.setEnabled(false);
        scanButton.setAlpha(0.55f);
        scanButton.setText("SCANNING MARKETS...");

        setStatus("STARTING SCAN • 0 / 30", GOLD);
        requestNext();
    }

    private void requestNext() {
        if (!scanning) return;

        if (requestIndex >= SYMBOLS.length * TIMEFRAMES.length) {
            finishScan();
            return;
        }

        final int requestGeneration = generation;
        final int currentRequest = requestIndex++;

        final int marketIndex =
                currentRequest / TIMEFRAMES.length;
        final int timeframeIndex =
                currentRequest % TIMEFRAMES.length;

        final MarketRow row = rows[marketIndex];
        final String timeframe = TIMEFRAMES[timeframeIndex];

        setStatus(
                "SCANNING " + row.symbol + " • " + timeframe
                        + " • " + completedRequests + " / 30",
                GOLD
        );

        try {
            provider.requestCandles(
                    row.symbol,
                    timeframe,
                    new MarketDataManager.MarketDataCallback() {
                        @Override
                        public void onCandlesReceived(
                                List<Candle> candles) {
                            activity.runOnUiThread(() -> {
                                if (!isCurrent(requestGeneration)) {
                                    return;
                                }

                                handleCandles(
                                        row,
                                        timeframeIndex,
                                        timeframe,
                                        candles
                                );
                                completeRequest(requestGeneration);
                            });
                        }

                        @Override
                        public void onPriceReceived(double price) {
                            // Latest candle close is used for display.
                        }

                        @Override
                        public void onError(String message) {
                            activity.runOnUiThread(() -> {
                                if (!isCurrent(requestGeneration)) {
                                    return;
                                }

                                handleRequestError(
                                        row,
                                        timeframeIndex,
                                        timeframe,
                                        message
                                );
                                completeRequest(requestGeneration);
                            });
                        }
                    }
            );
        } catch (Exception exception) {
            handleRequestError(
                    row,
                    timeframeIndex,
                    timeframe,
                    exception.getMessage()
            );
            completeRequest(requestGeneration);
        }
    }

    private void handleCandles(
            MarketRow row,
            int timeframeIndex,
            String timeframe,
            List<Candle> candles
    ) {
        if (candles == null || candles.isEmpty()) {
            failedRequests++;
            lastError = "No candle data returned";
            if ("15M".equals(timeframe)
                    || "1H".equals(timeframe)) {
                row.patternLines[timeframeIndex] =
                        timeframe + " • NO DATA";
                updatePatternText(row);
            }
            return;
        }

        if ("15M".equals(timeframe)) {
            MarketWatchEngine.Result result =
                    MarketWatchEngine.analyze(
                            row.symbol,
                            candles,
                            24
                    );

            if (result != null) {
                row.marketResult = result;

                row.price.setText(
                        "PRICE  " + formatPrice(
                                row.symbol,
                                result.price
                        )
                );

                row.change.setText(
                        result.getChangeLabel()
                );

                row.change.setTextColor(
                        result.changePercent > 0
                                ? GREEN
                                : result.changePercent < 0
                                ? RED
                                : MUTED
                );

                row.direction.setText(
                        "DIRECTION  " + result.direction
                );

                row.direction.setTextColor(
                        directionColor(result.direction)
                );

                row.structure.setText(
                        "STRUCTURE  " + result.structure
                                + "  |  " + result.event
                );
            } else {
                failedRequests++;
                lastError = "Insufficient 15M candle data";
            }
        }

        if ("15M".equals(timeframe)
                || "1H".equals(timeframe)) {

            PriceActionPatternEngine.Result pattern =
                    PriceActionPatternEngine.analyze(
                            row.symbol,
                            timeframe,
                            candles
                    );

            if (pattern == null) {
                row.patternLines[timeframeIndex] =
                        timeframe + " • NOT ENOUGH DATA";
            } else {
                row.patternLines[timeframeIndex] =
                        timeframe + " • "
                                + pattern.pattern
                                + " • " + pattern.status
                                + " • " + pattern.direction
                                + " • " + pattern.getConfidenceLabel();
            }

            updatePatternText(row);
        } else {
            row.patternLines[timeframeIndex] =
                    timeframe + " • TREND CONTEXT ONLY";
        }
    }

    private void handleRequestError(
            MarketRow row,
            int timeframeIndex,
            String timeframe,
            String message
    ) {
        failedRequests++;

        String safeMessage = sanitizeError(message);
        lastError = safeMessage;

        if ("15M".equals(timeframe)
                || "1H".equals(timeframe)) {
            row.patternLines[timeframeIndex] =
                    timeframe + " • DATA ERROR";
            updatePatternText(row);
        }

        if (isTerminalError(message)) {
            stopScanForServiceError(safeMessage);
        }
    }

    private void completeRequest(int requestGeneration) {
        if (!isCurrent(requestGeneration)) {
            return;
        }

        completedRequests++;

        if (requestIndex >= SYMBOLS.length * TIMEFRAMES.length) {
            finishScan();
            return;
        }

        setStatus(
                "SCANNING • " + completedRequests
                        + " / 30 COMPLETED • "
                        + failedRequests + " FAILED",
                GOLD
        );

        handler.postDelayed(
                () -> requestNext(),
                REQUEST_GAP_MS
        );
    }

    private void finishScan() {
        if (!scanning) return;

        scanning = false;
        handler.removeCallbacksAndMessages(null);

        scanButton.setEnabled(true);
        scanButton.setAlpha(1f);
        scanButton.setText("SCAN ALL 5 MARKETS");

        if (failedRequests == 0) {
            setStatus(
                    "SCAN COMPLETE • 30 / 30 SUCCESSFUL",
                    GREEN
            );
        } else {
            setStatus(
                    "SCAN COMPLETE • "
                            + completedRequests + " COMPLETED • "
                            + failedRequests + " FAILED"
                            + (lastError.isEmpty()
                            ? ""
                            : " • " + lastError),
                    RED
            );
        }
    }

    private void stopScanForServiceError(String message) {
        if (!scanning) return;

        scanning = false;
        generation++;
        handler.removeCallbacksAndMessages(null);

        scanButton.setEnabled(true);
        scanButton.setAlpha(1f);
        scanButton.setText("SCAN ALL 5 MARKETS");

        setStatus(
                "SCAN PAUSED • " + message
                        + " • " + completedRequests + " / 30 PROCESSED",
                RED
        );
    }

    private boolean isCurrent(int requestGeneration) {
        return scanning && requestGeneration == generation;
    }

    private boolean isTerminalError(String message) {
        if (message == null) return false;

        String value = message.toLowerCase(Locale.US);

        return value.contains("429")
                || value.contains("rate limit")
                || value.contains("too many requests")
                || value.contains("401")
                || value.contains("403")
                || value.contains("unauthorized")
                || value.contains("forbidden")
                || value.contains("invalid api key")
                || value.contains("credit limit")
                || value.contains("subscription")
                || value.contains("access denied");
    }

    private String sanitizeError(String message) {
        if (message == null || message.trim().isEmpty()) {
            return "Market data request failed";
        }

        String value = message.trim();

        value = value.replaceAll(
                "(?i)twelve\\\\s*data",
                "market data service"
        );

        value = value.replaceAll(
                "(?i)api\\\\s*key\\\\s*[:=]\\\\s*\\\\S+",
                "API access unavailable"
        );

        if (value.length() > 65) {
            value = value.substring(0, 62) + "...";
        }

        return value;
    }

    private void updatePatternText(MarketRow row) {
        String fifteen = "15M • WAITING";
        String oneHour = "1H • WAITING";

        for (String line : row.patternLines) {
            if (line == null) continue;

            if (line.startsWith("15M")) {
                fifteen = line;
            } else if (line.startsWith("1H")) {
                oneHour = line;
            }
        }

        row.patterns.setText(
                fifteen + "\n" + oneHour
        );
    }

    private int directionColor(String direction) {
        if (direction == null) return MUTED;

        if (direction.contains("BULLISH")) {
            return GREEN;
        }

        if (direction.contains("BEARISH")) {
            return RED;
        }

        return GOLD;
    }

    private String formatPrice(String symbol, double price) {
        int decimals;

        if (symbol != null && symbol.contains("JPY")) {
            decimals = 3;
        } else if (symbol != null && symbol.contains("XAU")) {
            decimals = 2;
        } else {
            decimals = 5;
        }

        return String.format(
                Locale.US,
                "%." + decimals + "f",
                price
        );
    }

    private void setStatus(String message, int color) {
        if (statusView == null) return;

        statusView.setText(message);
        statusView.setTextColor(color);
    }

    private TextView text(
            String value,
            float size,
            int color,
            boolean bold
    ) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setIncludeFontPadding(false);
        view.setMaxLines(2);

        if (bold) {
            view.setTypeface(
                    Typeface.DEFAULT,
                    Typeface.BOLD
            );
        }

        return view;
    }

    private LayoutParams topParams(int topMargin) {
        LayoutParams params = new LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
        );

        params.topMargin = dp(topMargin);
        return params;
    }

    private LayoutParams fixedParams(
            int height,
            int topMargin
    ) {
        LayoutParams params = new LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(height)
        );

        params.topMargin = dp(topMargin);
        return params;
    }

    private int dp(float value) {
        return (int) (
                value * getResources()
                        .getDisplayMetrics().density + 0.5f
        );
    }

    private GradientDrawable round(
            int fillColor,
            int strokeColor,
            int radius
    ) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }
}

