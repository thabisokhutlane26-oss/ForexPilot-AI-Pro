package com.forexpilot.aipro;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class MarketWatchView extends ScrollView {

    public interface OnMarketSelectedListener {
        void onMarketSelected(String symbol);
    }

    private static final String[] MARKETS = {
            "XAU/USD",
            "EUR/USD",
            "GBP/USD",
            "USD/JPY",
            "NZD/USD"
    };

    private static final String[] TIMEFRAMES = {
            "5M", "15M", "30M", "1H", "4H", "1D"
    };

    private static final long REQUEST_TIMEOUT =
            25_000L;

    // Space API requests to protect the available request allowance.
    private static final long REQUEST_SPACING =
            20_000L;

    private final Activity activity;
    private final MarketDataProvider provider;
    private final MarketDataManager dataManager;
    private final OnMarketSelectedListener listener;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final int backgroundColor =
            Color.rgb(5, 9, 20);

    private final int cardColor =
            Color.rgb(12, 20, 37);

    private final int borderColor =
            Color.rgb(30, 48, 75);

    private final int white =
            Color.rgb(241, 246, 255);

    private final int muted =
            Color.rgb(139, 157, 184);

    private final int blue =
            Color.rgb(45, 135, 255);

    private final int green =
            Color.rgb(30, 205, 135);

    private final int red =
            Color.rgb(245, 75, 90);

    private final int gold =
            Color.rgb(235, 185, 75);

    private final LinearLayout content;
    private final LinearLayout marketRows;

    private final Map<String, MarketRow> rows =
            new LinkedHashMap<>();

    private final List<String> requestQueue =
            new ArrayList<>();

    private Spinner timeframeSpinner;
    private TextView scanStatus;
    private Button refreshButton;

    private String selectedTimeframe = "15M";

    private int requestIndex = 0;
    private int scanGeneration = 0;

    private boolean scanning = false;

    private static class MarketRow {

        LinearLayout card;

        TextView symbol;
        TextView price;
        TextView change;
        TextView quoteTime;

        TextView direction;
        TextView structure;
        TextView event;

        TextView pattern;
        TextView patternStatus;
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

        dataManager = new MarketDataManager(provider);

        setFillViewport(true);
        setBackgroundColor(backgroundColor);

        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(
                dp(12),
                dp(12),
                dp(12),
                dp(20)
        );

        addView(
                content,
                new ScrollView.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                )
        );

        marketRows = new LinearLayout(activity);
        marketRows.setOrientation(LinearLayout.VERTICAL);

                buildHeader();
        buildMarketRows();

        // Start the first scan after the view is created.
        handler.post(this::refreshMarkets);
    }

    private void buildHeader() {

        TextView title = text(
                "MARKET WATCH",
                21,
                white,
                true
        );

        content.addView(title);

        TextView subtitle = text(
                "LIVE QUOTES • MARKET STRUCTURE",
                10,
                blue,
                true
        );

        addViewWithTopMargin(content, subtitle, 4);

        LinearLayout controls =
                new LinearLayout(activity);

        controls.setOrientation(
                LinearLayout.HORIZONTAL
        );

        controls.setGravity(
                Gravity.CENTER_VERTICAL
        );

        timeframeSpinner = new Spinner(activity);

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        activity,
                        android.R.layout.simple_spinner_item,
                        TIMEFRAMES
                );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        timeframeSpinner.setAdapter(adapter);
        timeframeSpinner.setSelection(1);

        controls.addView(
                timeframeSpinner,
                new LinearLayout.LayoutParams(
                        0,
                        dp(46),
                        1
                )
        );

        refreshButton = new Button(activity);

        refreshButton.setText("REFRESH");
        refreshButton.setTextColor(Color.WHITE);
        refreshButton.setTextSize(11);
        refreshButton.setAllCaps(false);
        refreshButton.setBackground(
                rounded(blue, 10)
        );

        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(
                        dp(105),
                        dp(44)
                );

        buttonParams.leftMargin = dp(8);

        controls.addView(
                refreshButton,
                buttonParams
        );

        addViewWithTopMargin(content, controls, 12);

        scanStatus = text(
                "WAITING FOR LIVE MARKET DATA",
                10,
                gold,
                true
        );

        addViewWithTopMargin(content, scanStatus, 8);

        TextView note = text(
                "Daily change uses the previous close. "
                        + "Patterns are evaluated only on 15M and 1H.",
                10,
                muted,
                false
        );

        addViewWithTopMargin(content, note, 5);

        addViewWithTopMargin(content, marketRows, 12);

        timeframeSpinner.setOnItemSelectedListener(
                new android.widget.AdapterView
                        .OnItemSelectedListener() {

            @Override
            public void onItemSelected(
                    android.widget.AdapterView<?> parent,
                    View view,
                    int position,
                    long id
            ) {

                if (position < 0
                        || position >= TIMEFRAMES.length) {
                    return;
                }

                String newTimeframe =
                        TIMEFRAMES[position];

                if (!newTimeframe.equals(
                        selectedTimeframe)) {

                    selectedTimeframe = newTimeframe;
                    refreshMarkets();
                }
            }

            @Override
            public void onNothingSelected(
                    android.widget.AdapterView<?> parent
            ) {
            }
        });

        refreshButton.setOnClickListener(
                v -> refreshMarkets()
        );
    }

    private void buildMarketRows() {

        marketRows.removeAllViews();
        rows.clear();

        for (String symbol : MARKETS) {

            MarketRow row = createMarketRow(symbol);

            rows.put(symbol, row);
            marketRows.addView(row.card);
        }
    }

    private MarketRow createMarketRow(String symbol) {

        MarketRow row = new MarketRow();

        row.card = new LinearLayout(activity);
        row.card.setOrientation(
                LinearLayout.VERTICAL
        );

        row.card.setPadding(
                dp(13),
                dp(12),
                dp(13),
                dp(12)
        );

        row.card.setBackground(
                roundedCard(
                        cardColor,
                        borderColor,
                        12
                )
        );

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(9);

        row.card.setLayoutParams(cardParams);

        LinearLayout top =
                new LinearLayout(activity);

        top.setOrientation(
                LinearLayout.HORIZONTAL
        );

        top.setGravity(
                Gravity.CENTER_VERTICAL
        );

        row.symbol = text(
                symbol,
                15,
                white,
                true
        );

        top.addView(
                row.symbol,
                new LinearLayout.LayoutParams(
                        0,
                        LayoutParams.WRAP_CONTENT,
                        1
                )
        );

        row.price = text(
                "--",
                15,
                white,
                true
        );

        top.addView(row.price);
        row.card.addView(top);

        LinearLayout second =
                new LinearLayout(activity);

        second.setOrientation(
                LinearLayout.HORIZONTAL
        );

        second.setGravity(
                Gravity.CENTER_VERTICAL
        );

        row.change = text(
                "DAILY: --",
                11,
                muted,
                true
        );

        second.addView(
                row.change,
                new LinearLayout.LayoutParams(
                        0,
                        LayoutParams.WRAP_CONTENT,
                        1
                )
        );

        row.direction = text(
                "WAIT",
                10,
                gold,
                true
        );

        second.addView(row.direction);

        addViewWithTopMargin(row.card, second, 7);

        row.quoteTime = text(
                "QUOTE: NOT UPDATED",
                9,
                muted,
                false
        );

        addViewWithTopMargin(
                row.card,
                row.quoteTime,
                5
        );

        row.structure = text(
                "STRUCTURE: WAITING FOR DATA",
                10,
                muted,
                false
        );

        addViewWithTopMargin(
                row.card,
                row.structure,
                8
        );

        row.event = text(
                "EVENT: NOT AVAILABLE",
                10,
                muted,
                false
        );

        addViewWithTopMargin(
                row.card,
                row.event,
                5
        );

        row.pattern = text(
                "PATTERN: WAITING FOR DATA",
                10,
                gold,
                true
        );

        addViewWithTopMargin(
                row.card,
                row.pattern,
                8
        );

        row.patternStatus = text(
                "STATUS: --",
                10,
                muted,
                false
        );

        addViewWithTopMargin(
                row.card,
                row.patternStatus,
                4
        );

        row.card.setOnClickListener(v -> {

            if (listener != null) {
                listener.onMarketSelected(symbol);
            }
        });

        return row;
    }

    public void refreshMarkets() {

        if (provider == null) {

            setScanStatus(
                    "MARKET DATA PROVIDER NOT AVAILABLE",
                    red
            );

            showAllErrors("Provider unavailable");
            return;
        }

        scanGeneration++;

        final int generation = scanGeneration;

        handler.removeCallbacksAndMessages(null);
        requestQueue.clear();

        for (String symbol : MARKETS) {

            requestQueue.add(symbol);

            MarketRow row = rows.get(symbol);

            if (row != null) {

                row.price.setText("--");
                row.price.setTextColor(white);

                row.change.setText("DAILY: LOADING");
                row.change.setTextColor(muted);

                row.quoteTime.setText(
                        "QUOTE: REQUESTING"
                );

                row.direction.setText("LOADING");

                row.structure.setText(
                        "STRUCTURE: FETCHING CANDLES"
                );

                row.event.setText("EVENT: WAITING");

                row.pattern.setText(
                        "PATTERN: ANALYZING"
                );

                row.patternStatus.setText(
                        "STATUS: WAITING"
                );
            }
        }

        requestIndex = 0;
        scanning = true;

        if (refreshButton != null) {
            refreshButton.setEnabled(false);
            refreshButton.setText("SCANNING...");
        }

        setScanStatus(
                "FETCHING LIVE QUOTES AND "
                        + selectedTimeframe + " CANDLES...",
                blue
        );

        requestNextMarket(generation);
    }

    private void requestNextMarket(int generation) {

        if (generation != scanGeneration || !scanning) {
            return;
        }

        if (requestIndex >= requestQueue.size()) {

            scanning = false;

            if (refreshButton != null) {
                refreshButton.setEnabled(true);
                refreshButton.setText("REFRESH");
            }

            setScanStatus(
                    "SCAN COMPLETE • " + selectedTimeframe,
                    green
            );

            return;
        }

        final String symbol =
                requestQueue.get(requestIndex++);

        final AtomicBoolean quoteFinished =
                new AtomicBoolean(false);

        final AtomicBoolean candlesFinished =
                new AtomicBoolean(false);

        final AtomicBoolean marketFinished =
                new AtomicBoolean(false);

        final Runnable finishMarket = () -> {

            if (generation != scanGeneration || !scanning) {
                return;
            }

            if (quoteFinished.get()
                    && candlesFinished.get()
                    && marketFinished.compareAndSet(
                    false, true)) {
           
                handler.postDelayed(
                        () -> requestNextMarket(generation),
                        REQUEST_SPACING
                );
            }
        };

        final Runnable timeoutRunnable = () -> {

            if (generation != scanGeneration || !scanning) {
                return;
            }

            if (!quoteFinished.get()) {

                quoteFinished.set(true);

                MarketRow row = rows.get(symbol);

                if (row != null) {
                    row.quoteTime.setText(
                            "QUOTE: REQUEST TIMED OUT"
                    );
                }
            }

            if (!candlesFinished.get()) {

                candlesFinished.set(true);

                showAnalysisUnavailable(
                        symbol,
                        "Candle request timed out"
                );
            }

            finishMarket.run();
        };

        handler.postDelayed(
                timeoutRunnable,
                REQUEST_TIMEOUT
        );

        // Request the real quote independently of candle analysis.
        try {

            dataManager.requestQuote(
                    symbol,
                    new MarketQuoteProvider.QuoteCallback() {

                @Override
                public void onQuoteReceived(
                        String receivedSymbol,
                        double price,
                        long timestamp
                ) {

                    onQuoteReceived(
                            receivedSymbol,
                            price,
                            Double.NaN,
                            timestamp
                    );
                }

                @Override
                public void onQuoteReceived(
                        String receivedSymbol,
                        double price,
                        double dailyChangePercent,
                        long timestamp
                ) {

                    if (!quoteFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.post(() -> {

                        if (generation != scanGeneration
                                || !scanning) {
                            return;
                        }

                        updateLiveQuote(
                                symbol,
                                price,
                                dailyChangePercent,
                                timestamp
                        );

                        finishMarket.run();
                    });
                }

                @Override
                public void onQuoteError(
                        String failedSymbol,
                        String message
                ) {

                    if (!quoteFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.post(() -> {

                        if (generation != scanGeneration
                                || !scanning) {
                            return;
                        }

                        showQuoteError(symbol, message);
                        finishMarket.run();
                    });
                }
            });

        } catch (Exception error) {

            if (quoteFinished.compareAndSet(false, true)) {

                showQuoteError(
                        symbol,
                        error.getMessage()
                );
            }
        }

        // Candle analysis remains separate from the live quote.
        try {

            dataManager.requestCandles(
                    symbol,
                    selectedTimeframe,
                    new MarketDataManager.MarketDataCallback() {

                @Override
                public void onCandlesReceived(
                        List<Candle> candles
                ) {

                    if (!candlesFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.post(() -> {

                        if (generation != scanGeneration
                                || !scanning) {
                            return;
                        }

                        analyzeMarket(symbol, candles);
                        finishMarket.run();
                    });
                }

                @Override
                public void onPriceReceived(double price) {
                    // The candle close is not displayed as a live quote.
                }

                @Override
                public void onError(String message) {

                    if (!candlesFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.post(() -> {

                        if (generation != scanGeneration
                                || !scanning) {
                            return;
                        }

                        showAnalysisUnavailable(
                                symbol,
                                message
                        );

                        finishMarket.run();
                    });
                }
            });

        } catch (Exception error) {

            if (candlesFinished.compareAndSet(false, true)) {

                showAnalysisUnavailable(
                        symbol,
                        error.getMessage()
                );
            }
        }

        // Handle synchronous errors as well as asynchronous callbacks.
        finishMarket.run();
    }

    private void updateLiveQuote(
            String symbol,
            double price,
            double dailyChangePercent,
            long timestamp
    ) {

        MarketRow row = rows.get(symbol);

        if (row == null) return;

        if (!MarketPriceFormatter.isValid(price)) {
            showQuoteError(symbol, "Invalid live price");
            return;
        }

        row.price.setText(
                MarketPriceFormatter.format(symbol, price)
        );

        row.price.setTextColor(white);

        if (MarketPriceFormatter.isValidChange(
                dailyChangePercent)) {

            row.change.setText(
                    "DAILY: "
                            + MarketPriceFormatter.formatChange(
                                    dailyChangePercent
                            )
            );

            row.change.setTextColor(
                    dailyChangePercent > 0
                            ? green
                            : dailyChangePercent < 0
                            ? red
                            : muted
            );

        } else {

            row.change.setText("DAILY: --");
            row.change.setTextColor(muted);
        }

        row.quoteTime.setText(
                "QUOTE: " + formatQuoteTime(timestamp)
        );
    }

    private void showQuoteError(
            String symbol,
            String message
    ) {

        MarketRow row = rows.get(symbol);

        if (row == null) return;

        String reason = message == null
                ? "QUOTE UNAVAILABLE"
                : message.trim();

        if (reason.isEmpty()) {
            reason = "QUOTE UNAVAILABLE";
        }

        if (reason.length() > 48) {
            reason = reason.substring(0, 45) + "...";
        }

        row.price.setText("--");
        row.price.setTextColor(red);

        row.change.setText("DAILY: UNAVAILABLE");
        row.change.setTextColor(muted);

        row.quoteTime.setText(
                "QUOTE ERROR: " + reason
        );
    }

    private String formatQuoteTime(long timestamp) {

        if (timestamp <= 0) {
            return "TIME UNAVAILABLE";
        }

        long now = System.currentTimeMillis();

        if (timestamp > now + 60_000L) {
            return "TIME UNVERIFIED";
        }

        SimpleDateFormat format =
                new SimpleDateFormat(
                        "HH:mm:ss",
                        Locale.getDefault()
                );

        return format.format(new Date(timestamp));
    }

    private void showAnalysisUnavailable(
            String symbol,
            String message
    ) {

        MarketRow row = rows.get(symbol);

        if (row == null) return;

        String reason = message == null
                ? "ANALYSIS UNAVAILABLE"
                : message.trim();

        if (reason.isEmpty()) {
            reason = "ANALYSIS UNAVAILABLE";
        }

        if (reason.length() > 55) {
            reason = reason.substring(0, 52) + "...";
        }

        row.structure.setText(
                "STRUCTURE: UNAVAILABLE"
        );

        row.event.setText(
                "DATA ERROR: " + reason
        );

        row.pattern.setText(
                "PATTERN: NOT ANALYZED"
        );

        row.patternStatus.setText(
                "STATUS: WAITING FOR CANDLES"
        );
    }

    private void analyzeMarket(
            String symbol,
            List<Candle> candles
    ) {

        MarketRow row = rows.get(symbol);

        if (row == null) return;

        if (candles == null || candles.size() < 10) {

            showAnalysisUnavailable(
                    symbol,
                    "Insufficient candle data"
            );

            return;
        }

        try {

            MarketWatchEngine.Result result =
                    MarketWatchEngine.analyze(
                            symbol,
                            candles
                    );

            if (result == null) {

                showAnalysisUnavailable(
                        symbol,
                        "Market structure unavailable"
                );

                return;
            }

            row.direction.setText(
                    safeText(result.direction, "WAIT")
            );

            row.direction.setTextColor(
                    directionColor(result.direction)
            );

            row.structure.setText(
                    "STRUCTURE: "
                            + safeText(
                                    result.structure,
                                    "UNKNOWN"
                            )
            );

            row.event.setText(
                    "EVENT: "
                            + safeText(
                                    result.event,
                                    "NONE"
                            )
            );

            if (!"15M".equals(selectedTimeframe)
                    && !"1H".equals(selectedTimeframe)) {

                row.pattern.setText(
                        "PATTERN: AVAILABLE ON 15M AND 1H ONLY"
                );

                row.pattern.setTextColor(muted);

                row.patternStatus.setText(
                        "STATUS: SELECT 15M OR 1H"
                );

                return;
            }

            if (candles.size() < 40) {

                row.pattern.setText(
                        "PATTERN: NOT ENOUGH CANDLES"
                );

                row.pattern.setTextColor(gold);

                row.patternStatus.setText(
                        "STATUS: NEEDS 40 CANDLES"
                );

                return;
            }

            PriceActionPatternEngine.Result patternResult =
                    PriceActionPatternEngine.analyze(
                            symbol,
                            selectedTimeframe,
                            candles
                    );

            showPattern(row, patternResult);

        } catch (Exception error) {

            showAnalysisUnavailable(
                    symbol,
                    error.getMessage()
            );
        }
    }

    private void showPattern(
            MarketRow row,
            PriceActionPatternEngine.Result result
    ) {

        if (result == null) {

            row.pattern.setText(
                    "PATTERN: NOT AVAILABLE"
            );

            row.patternStatus.setText(
                    "STATUS: WAITING"
            );

            return;
        }

        row.pattern.setText(
                "PATTERN: "
                        + safeText(
                                result.pattern,
                                "NO CLEAR PATTERN"
                        )
        );

        row.pattern.setTextColor(
                directionColor(result.direction)
        );

        row.patternStatus.setText(
                "STATUS: "
                        + safeText(
                                result.getStatusLabel(),
                                "NOT DETECTED"
                        )
                        + "  •  SETUP SCORE: "
                        + result.getConfidenceLabel()
        );
    }

    private void showAllErrors(String message) {

        for (String symbol : MARKETS) {
            showAnalysisUnavailable(symbol, message);
            showQuoteError(symbol, message);
        }
    }

    private void setScanStatus(
            String message,
            int color
    ) {

        if (scanStatus != null) {
            scanStatus.setText(message);
            scanStatus.setTextColor(color);
        }
    }

    private TextView text(
            String value,
            int size,
            int color,
            boolean bold
    ) {

        TextView view = new TextView(activity);

        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);

        if (bold) {
            view.setTypeface(
                    Typeface.DEFAULT,
                    Typeface.BOLD
            );
        }

        view.setGravity(Gravity.CENTER_VERTICAL);

        return view;
    }

    private void addViewWithTopMargin(
            LinearLayout parent,
            View child,
            int topMargin
    ) {

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        params.topMargin = dp(topMargin);

        parent.addView(child, params);
    }

    private GradientDrawable rounded(
            int color,
            int radius
    ) {

        GradientDrawable drawable =
                new GradientDrawable();

        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));

        return drawable;
    }

    private GradientDrawable roundedCard(
            int color,
            int strokeColor,
            int radius
    ) {

        GradientDrawable drawable =
                rounded(color, radius);

        drawable.setStroke(
                dp(1),
                strokeColor
        );

        return drawable;
    }

    private int directionColor(String direction) {

        if (direction == null) {
            return gold;
        }

        String value =
                direction.toUpperCase(Locale.US);

        if (value.contains("BUY")
                || value.contains("BULL")
                || value.contains("UP")) {
            return green;
        }

        if (value.contains("SELL")
                || value.contains("BEAR")
                || value.contains("DOWN")) {
            return red;
        }

        return gold;
    }

    private String safeText(
            String value,
            String fallback
    ) {

        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }

        return value.trim().toUpperCase(Locale.US);
    }

    private int dp(float value) {

        return (int) (
                value
                        * activity.getResources()
                        .getDisplayMetrics().density
                        + 0.5f
        );
    }

    @Override
    protected void onDetachedFromWindow() {

        scanGeneration++;
        scanning = false;

   handler.removeCallbacksAndMessages(null);

        super.onDetachedFromWindow();
    }
}