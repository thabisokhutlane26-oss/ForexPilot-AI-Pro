package com.forexpilot.aipro;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class MarketWatchView extends ScrollView {

    public interface OnMarketSelectedListener {
        void onMarketSelected(String symbol);
    }

    private static final String[] SYMBOLS = {
            "XAU/USD",
            "EUR/USD",
            "GBP/USD",
            "USD/JPY",
            "NZD/USD"
    };

    private static final String[] TIMEFRAMES = {
            "5M", "15M", "30M", "1H", "4H", "1D"
    };

    private static final int BG = Color.rgb(7, 11, 18);
    private static final int CARD = Color.rgb(15, 22, 33);
    private static final int BORDER = Color.rgb(35, 47, 64);
    private static final int WHITE = Color.rgb(245, 248, 252);
    private static final int MUTED = Color.rgb(145, 158, 175);
    private static final int GREEN = Color.rgb(20, 190, 100);
    private static final int RED = Color.rgb(230, 65, 75);
    private static final int YELLOW = Color.rgb(225, 175, 45);
    private static final int BLUE = Color.rgb(45, 120, 230);

    private final Activity activity;
    private final MarketDataProvider provider;
    private final OnMarketSelectedListener listener;

    private final LinearLayout content;
    private final MarketRow[] rows =
            new MarketRow[SYMBOLS.length];

    private Button scanButton;
    private TextView statusView;

    private int requestIndex = 0;
    private int completedRequests = 0;
    private int failedRequests = 0;
    private int generation = 0;
    private boolean scanning = false;

    private static class MarketRow {
        final String symbol;

        TextView price;
        TextView change;
        TextView direction;
        TextView structure;
        TextView event;
        TextView levels;
        TextView patterns;

        MarketWatchEngine.Result marketResult;

        final String[] patternLines = new String[TIMEFRAMES.length];

        MarketRow(String symbol) {
            this.symbol = symbol;

            for (int i = 0; i < patternLines.length; i++) {
                patternLines[i] = TIMEFRAMES[i] + " • WAITING";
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

        setFillViewport(true);
        setBackgroundColor(BG);

        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(12), dp(12), dp(20));

        addView(content, new LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
        ));

        buildScreen();
    }

    private void buildScreen() {
        TextView title = text(
                "MARKET WATCH",
                23,
                WHITE,
                true
        );
        content.addView(title);

        addTop(text(
                "LIVE PRICE ACTION • TWELVE DATA",
                11,
                BLUE,
                true
        ), 4);

        addTop(text(
                "Five markets • Six timeframes • Real candle data",
                12,
                MUTED,
                false
        ), 8);

        TextView information = text(
                "SCAN ALL MARKETS",
                12,
                YELLOW,
                true
        );
        information.setPadding(
                dp(12), dp(11), dp(12), dp(11)
        );
        information.setBackground(round(CARD, BORDER, 10));
        addTop(information, 12);

        TextView explanation = text(
                "A full scan requests up to 30 market/timeframe "
                        + "datasets. Scanning is manual to protect "
                        + "your Twelve Data credits.",
                11,
                MUTED,
                false
        );
        addTop(explanation, 7);

        scanButton = new Button(activity);
        scanButton.setText("SCAN ALL 5 MARKETS • 6 TIMEFRAMES");
        scanButton.setAllCaps(false);
        scanButton.setTextColor(Color.WHITE);
        scanButton.setTextSize(12);
        scanButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        scanButton.setBackground(round(BLUE, BLUE, 10));
        scanButton.setOnClickListener(v -> startScan());

        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        dp(48)
                );
        buttonParams.topMargin = dp(12);
        content.addView(scanButton, buttonParams);

        statusView = text(
                "READY • Tap scan when you want fresh data.",
                11,
                MUTED,
                false
        );
        addTop(statusView, 8);

        TextView guide = text(
                "PRICE CHANGE • 15M LOOKBACK: LAST 24 CANDLES "
                        + "(ABOUT 6 HOURS)",
                10,
                YELLOW,
                true
        );
        guide.setPadding(dp(10), dp(10), dp(10), dp(10));
        guide.setBackground(round(CARD, BORDER, 9));
        addTop(guide, 12);

        for (int i = 0; i < SYMBOLS.length; i++) {
            rows[i] = new MarketRow(SYMBOLS[i]);
            buildMarketCard(i);
        }

        TextView structureGuide = text(
                "MARKET STRUCTURE GUIDE\n"
                        + "HH = Higher High\n"
                        + "HL = Higher Low\n"
                        + "LH = Lower High\n"
                        + "LL = Lower Low\n"
                        + "BOS = Break of Structure\n"
                        + "CHoCH = Change of Character\n\n"
                        + "PATTERN STATUS\n"
                        + "FORMING = Pattern candidate developing\n"
                        + "CONFIRMED = Completed candle closed beyond "
                        + "the detected breakout level\n"
                        + "INVALIDATED = Price crossed its invalidation "
                        + "level\n"
                        + "NOT DETECTED = No qualifying pattern found\n\n"
                        + "Pattern labels are technical estimates, "
                        + "not guaranteed trade signals.",
                11,
                MUTED,
                false
        );
        structureGuide.setPadding(
                dp(12), dp(12), dp(12), dp(12)
        );
        structureGuide.setBackground(round(CARD, BORDER, 12));
        addTop(structureGuide, 12);
    }

    private void buildMarketCard(int index) {
        final MarketRow row = rows[index];

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(13), dp(13), dp(13));
        card.setBackground(round(CARD, BORDER, 13));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );
        cardParams.topMargin = dp(11);
        content.addView(card, cardParams);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView symbol = text(
                row.symbol,
                18,
                WHITE,
                true
        );

        header.addView(symbol, new LinearLayout.LayoutParams(
                0,
                LayoutParams.WRAP_CONTENT,
                1
        ));

        row.change = text("--", 15, MUTED, true);
        header.addView(row.change);
        card.addView(header);

        row.price = text(
                "PRICE • NOT SCANNED",
                13,
                BLUE,
                true
        );
        addToCard(card, row.price, 9);

        row.direction = text(
                "DIRECTION • WAITING",
                12,
                YELLOW,
                true
        );
        addToCard(card, row.direction, 7);

        row.structure = text(
                "STRUCTURE • WAITING",
                12,
                WHITE,
                true
        );
        addToCard(card, row.structure, 6);

        row.event = text(
                "MARKET EVENT • WAITING",
                11,
                MUTED,
                true
        );
        addToCard(card, row.event, 6);

        row.levels = text(
                "SUPPORT • --\nRESISTANCE • --",
                11,
                MUTED,
                false
        );
        addToCard(card, row.levels, 7);

        TextView patternTitle = text(
                "CONTINUATION & REVERSAL PATTERNS",
                10,
                BLUE,
                true
        );
        addToCard(card, patternTitle, 12);

        row.patterns = text(
                buildPatternText(row),
                11,
                MUTED,
                false
        );
        row.patterns.setPadding(
                dp(10), dp(10), dp(10), dp(10)
        );
        row.patterns.setBackground(round(
                Color.rgb(10, 16, 25),
                BORDER,
                9
        ));
        addToCard(card, row.patterns, 6);

        card.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMarketSelected(row.symbol);
            }
        });
    }

    private void startScan() {
        if (scanning) return;

        if (provider == null) {
            setStatus(
                    "DATA PROVIDER NOT CONNECTED",
                    RED
            );
            return;
        }

        generation++;
        requestIndex = 0;
        completedRequests = 0;
        failedRequests = 0;
        scanning = true;

        for (MarketRow row : rows) {
            row.marketResult = null;

            for (int i = 0; i < TIMEFRAMES.length; i++) {
                row.patternLines[i] =
                        TIMEFRAMES[i] + " • LOADING";
            }

            updatePatternView(row);
            showMarketLoading(row);
        }

        scanButton.setEnabled(false);
        scanButton.setAlpha(0.55f);
        scanButton.setText("SCANNING 30 DATASETS...");

        setStatus(
                "Starting manual scan • 0 / 30 completed",
                YELLOW
        );

        requestNext();
    }

    private void requestNext() {
        if (!scanning) return;

        if (requestIndex >= SYMBOLS.length * TIMEFRAMES.length) {
            finishScan();
            return;
        }

        final int currentGeneration = generation;
        final int currentRequest = requestIndex++;

        final int marketIndex =
                currentRequest / TIMEFRAMES.length;

        final int timeframeIndex =
                currentRequest % TIMEFRAMES.length;

        final MarketRow row = rows[marketIndex];
        final String timeframe = TIMEFRAMES[timeframeIndex];

        setStatus(
                "Scanning " + row.symbol + " • " + timeframe
                        + " • " + completedRequests + " / 30",
                YELLOW
        );

        try {
            provider.requestCandles(
                    row.symbol,
                    timeframe,
                    new MarketDataManager.MarketDataCallback() {

                @Override
                public void onCandlesReceived(List<Candle> candles) {
                    activity.runOnUiThread(() -> {
                        if (!isCurrent(currentGeneration)) return;

                        handleCandles(
                                row,
                                timeframeIndex,
                                timeframe,
                                candles
                        );

                        completeRequest(currentGeneration);
                    });
                }

                @Override
                public void onPriceReceived(double price) {
                    // The latest candle close is used for display.
                }

                @Override
                public void onError(String message) {
                    activity.runOnUiThread(() -> {
                        if (!isCurrent(currentGeneration)) return;

                        row.patternLines[timeframeIndex] =
                                timeframe + " • DATA ERROR";

                        if ("15M".equals(timeframe)) {
                            showMarketUnavailable(
                                    row,
                                    "15M DATA UNAVAILABLE"
                            );
                        }

                        updatePatternView(row);
                        failedRequests++;

                        completeRequest(currentGeneration);
                    });
                }
            });

        } catch (Exception exception) {
            if (!isCurrent(currentGeneration)) return;

            row.patternLines[timeframeIndex] =
                    timeframe + " • REQUEST FAILED";

            if ("15M".equals(timeframe)) {
                showMarketUnavailable(
                        row,
                        "15M REQUEST FAILED"
                );
            }

            updatePatternView(row);
            failedRequests++;

            completeRequest(currentGeneration);
        }
    }

    private void handleCandles(
            MarketRow row,
            int timeframeIndex,
            String timeframe,
            List<Candle> candles
    ) {
        PriceActionPatternEngine.Result pattern =
                PriceActionPatternEngine.analyze(
                        row.symbol,
                        timeframe,
                        candles
                );

        if (pattern == null) {
            row.patternLines[timeframeIndex] =
                    timeframe + " • INSUFFICIENT VALID DATA";
        } else {
            row.patternLines[timeframeIndex] =
                    timeframe + " • " + pattern.pattern
                            + "\n   " + pattern.category
                            + " • " + pattern.direction
                            + " • " + pattern.status
                            + confidenceText(pattern);
        }

        if ("15M".equals(timeframe)) {
            MarketWatchEngine.Result market =
                    MarketWatchEngine.analyze(
                            row.symbol,
                            candles,
                            24
                    );

            if (market == null) {
                showMarketUnavailable(
                        row,
                        "NOT ENOUGH VALID 15M CANDLES"
                );
            } else {
                row.marketResult = market;
                showMarketResult(row, market);
            }
        }

        updatePatternView(row);
    }

    private String confidenceText(
            PriceActionPatternEngine.Result result
    ) {
        if ("NOT DETECTED".equals(result.status)) {
            return "";
        }

        return " • EST. " + result.getConfidenceLabel();
    }

    private void completeRequest(int requestGeneration) {
        if (!isCurrent(requestGeneration)) return;

        completedRequests++;

        if (completedRequests >= SYMBOLS.length * TIMEFRAMES.length) {
            finishScan();
        } else {
            requestNext();
        }
    }

    private void finishScan() {
        if (!scanning) return;

        scanning = false;

        scanButton.setEnabled(true);
        scanButton.setAlpha(1f);
        scanButton.setText("SCAN ALL 5 MARKETS • 6 TIMEFRAMES");

        SimpleDateFormat format =
                new SimpleDateFormat(
                        "HH:mm:ss",
                        Locale.ENGLISH
                );
        format.setTimeZone(
                TimeZone.getTimeZone("Africa/Johannesburg")
        );

        String time = format.format(new Date());

        if (failedRequests == 0) {
            setStatus(
                    "SCAN COMPLETE • 30 / 30 • " + time + " SAST",
                    GREEN
            );
        } else {
            setStatus(
                    "SCAN FINISHED • " + completedRequests
                            + " COMPLETED • " + failedRequests
                            + " FAILED • " + time + " SAST",
                    YELLOW
            );
        }
    }

    private boolean isCurrent(int requestGeneration) {
        return scanning && generation == requestGeneration;
    }

    private void showMarketResult(
            MarketRow row,
            MarketWatchEngine.Result result
    ) {
        row.price.setText(
                "PRICE • " + formatPrice(
                        row.symbol,
                        result.price
                )
        );
        row.price.setTextColor(BLUE);

        row.change.setText(result.getChangeLabel());

        row.change.setTextColor(
                result.changePercent > 0 ? GREEN
                        : result.changePercent < 0 ? RED
                        : MUTED
        );

        row.direction.setText(
                "DIRECTION • " + result.direction
        );

        row.direction.setTextColor(
                "BULLISH".equals(result.direction) ? GREEN
                        : "BEARISH".equals(result.direction)
                        ? RED : YELLOW
        );

        row.structure.setText(
                "STRUCTURE • " + result.structure
        );

        row.event.setText(
                "MARKET EVENT • " + result.event
        );

        row.event.setTextColor(
                result.event.contains("BULLISH") ? GREEN
                        : result.event.contains("BEARISH")
                        ? RED : MUTED
        );

        row.levels.setText(
                "SUPPORT • " + formatPrice(
                        row.symbol,
                        result.support
                )
                + "\nRESISTANCE • " + formatPrice(
                        row.symbol,
                        result.resistance
                )
        );
    }

    private void showMarketLoading(MarketRow row) {
        row.price.setText("PRICE • WAITING FOR 15M DATA");
        row.price.setTextColor(BLUE);

        row.change.setText("--");
        row.change.setTextColor(MUTED);

        row.direction.setText("DIRECTION • SCANNING");
        row.direction.setTextColor(YELLOW);

        row.structure.setText("STRUCTURE • SCANNING");
        row.event.setText("MARKET EVENT • SCANNING");

        row.levels.setText(
                "SUPPORT • --\nRESISTANCE • --"
        );
    }

    private void showMarketUnavailable(
            MarketRow row,
            String message
    ) {
        row.price.setText("PRICE • " + message);
        row.price.setTextColor(RED);

        row.change.setText("--");
        row.change.setTextColor(MUTED);

        row.direction.setText("DIRECTION • UNAVAILABLE");
        row.direction.setTextColor(MUTED);

        row.structure.setText("STRUCTURE • UNAVAILABLE");
        row.event.setText("MARKET EVENT • UNAVAILABLE");

        row.levels.setText(
                "SUPPORT • --\nRESISTANCE • --"
        );
    }

    private void updatePatternView(MarketRow row) {
        row.patterns.setText(buildPatternText(row));
    }

    private String buildPatternText(MarketRow row) {
        StringBuilder builder = new StringBuilder();

        for (int i = 0; i < row.patternLines.length; i++) {
            if (i > 0) {
                builder.append("\n\n");
            }

            builder.append(row.patternLines[i]);
        }

        return builder.toString();
    }

    private String formatPrice(String symbol, double value) {
        if (Double.isNaN(value)
                || Double.isInfinite(value)
                || value <= 0) {
            return "--";
        }

        if ("USD/JPY".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.3f", value);
        }

        if ("XAU/USD".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.2f", value);
        }

        return String.format(Locale.US, "%.5f", value);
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

        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }

        return view;
    }

    private void addTop(View view, int margin) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        params.topMargin = dp(margin);
        content.addView(view, params);
    }

    private void addToCard(
            LinearLayout card,
            View view,
            int margin
    ) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        params.topMargin = dp(margin);
        card.addView(view, params);
    }

    private GradientDrawable round(
            int fill,
            int stroke,
            int radius
    ) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(float value) {
        return (int) (
                value * activity.getResources()
                        .getDisplayMetrics().density + 0.5f
        );
    }
}
