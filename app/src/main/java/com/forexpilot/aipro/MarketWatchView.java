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

    private final Activity activity;
    private final MarketDataProvider provider;
    private final OnMarketSelectedListener listener;

    private final String[] symbols = {
            "XAU/USD",
            "EUR/USD",
            "GBP/USD",
            "USD/JPY",
            "NZD/USD"
    };

    private final TextView[] priceViews = new TextView[5];
    private final TextView[] changeViews = new TextView[5];
    private final TextView[] directionViews = new TextView[5];
    private final TextView[] structureViews = new TextView[5];
    private final TextView[] eventViews = new TextView[5];
    private final TextView[] levelsViews = new TextView[5];

    private final int background = Color.rgb(7, 11, 18);
    private final int cardColor = Color.rgb(15, 22, 33);
    private final int borderColor = Color.rgb(35, 47, 64);
    private final int white = Color.rgb(245, 248, 252);
    private final int muted = Color.rgb(145, 158, 175);
    private final int green = Color.rgb(20, 190, 100);
    private final int red = Color.rgb(230, 65, 75);
    private final int yellow = Color.rgb(225, 175, 45);
    private final int blue = Color.rgb(45, 120, 230);

    private final LinearLayout content;
    private Button refreshButton;
    private TextView refreshStatus;
    private int pendingRequests = 0;
    private boolean refreshing = false;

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
        setBackgroundColor(background);

        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(12), dp(12), dp(18));

        addView(content, new LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
        ));

        buildScreen();
        refreshMarkets();
    }

    private void buildScreen() {
        TextView title = text(
                "MARKET WATCH",
                22,
                white,
                true
        );
        content.addView(title);

        TextView subtitle = text(
                "LIVE MARKET STRUCTURE • TWELVE DATA",
                11,
                blue,
                true
        );
        addTop(subtitle, 4);

        TextView explanation = text(
                "Live 15-minute candle analysis across all five markets. "
                        + "Tap a pair to open its chart.",
                12,
                muted,
                false
        );
        addTop(explanation, 8);

        TextView period = text(
                "CHANGE PERIOD  •  LAST 24 × 15-MINUTE CANDLES "
                        + "(ABOUT 6 HOURS)",
                11,
                yellow,
                true
        );
        period.setPadding(dp(11), dp(10), dp(11), dp(10));
        period.setBackground(round(cardColor, borderColor, 10));
        addTop(period, 10);

        refreshButton = new Button(activity);
        refreshButton.setText("REFRESH ALL MARKETS");
        refreshButton.setAllCaps(false);
        refreshButton.setTextColor(Color.WHITE);
        refreshButton.setTextSize(12);
        refreshButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        refreshButton.setBackground(round(blue, blue, 10));
        refreshButton.setOnClickListener(v -> refreshMarkets());

        LinearLayout.LayoutParams refreshParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        dp(46)
                );
        refreshParams.topMargin = dp(12);
        content.addView(refreshButton, refreshParams);

        refreshStatus = text(
                "Preparing market data...",
                11,
                muted,
                false
        );
        addTop(refreshStatus, 7);

        for (int i = 0; i < symbols.length; i++) {
            buildMarketCard(i);
        }

        TextView note = text(
                "STRUCTURE GUIDE\n"
                        + "HH = Higher High  •  HL = Higher Low\n"
                        + "LH = Lower High  •  LL = Lower Low\n"
                        + "BOS = Break of Structure\n"
                        + "CHoCH = Change of Character\n\n"
                        + "Support and resistance are estimated "
                        + "from confirmed candle swing points. "
                        + "Values are technical estimates, not guarantees.",
                11,
                muted,
                false
        );
        note.setPadding(dp(12), dp(12), dp(12), dp(12));
        note.setBackground(round(cardColor, borderColor, 12));
        addTop(note, 12);
    }

    private void buildMarketCard(int index) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        card.setBackground(round(cardColor, borderColor, 14));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );
        cardParams.topMargin = dp(10);
        content.addView(card, cardParams);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView symbol = text(
                symbols[index],
                18,
                white,
                true
        );

        header.addView(symbol, new LinearLayout.LayoutParams(
                0,
                LayoutParams.WRAP_CONTENT,
                1
        ));

        changeViews[index] = text(
                "--",
                15,
                muted,
                true
        );
        header.addView(changeViews[index]);

        card.addView(header);

        priceViews[index] = text(
                "PRICE  •  WAITING FOR LIVE DATA",
                13,
                blue,
                true
        );
        addToCard(card, priceViews[index], 8);

        directionViews[index] = text(
                "DIRECTION  •  LOADING",
                12,
                yellow,
                true
        );
        addToCard(card, directionViews[index], 7);

        structureViews[index] = text(
                "STRUCTURE  •  --",
                12,
                white,
                true
        );
        addToCard(card, structureViews[index], 5);

        eventViews[index] = text(
                "MARKET EVENT  •  --",
                11,
                muted,
                true
        );
        addToCard(card, eventViews[index], 5);

        levelsViews[index] = text(
                "SUPPORT  •  --\nRESISTANCE  •  --",
                11,
                muted,
                false
        );
        addToCard(card, levelsViews[index], 7);

        card.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMarketSelected(symbols[index]);
            }
        });
    }

    public void refreshMarkets() {
        if (refreshing) {
            return;
        }

        if (provider == null) {
            showAllUnavailable("DATA PROVIDER NOT CONNECTED");
            if (refreshStatus != null) {
                refreshStatus.setText("Market data provider is unavailable.");
            }
            return;
        }

        refreshing = true;
        pendingRequests = symbols.length;

        if (refreshButton != null) {
            refreshButton.setEnabled(false);
            refreshButton.setAlpha(0.55f);
            refreshButton.setText("LOADING MARKETS...");
        }

        if (refreshStatus != null) {
            refreshStatus.setText("Requesting five markets • 15M candles...");
            refreshStatus.setTextColor(yellow);
        }

        for (int i = 0; i < symbols.length; i++) {
            final int index = i;
            final String symbol = symbols[i];

            setLoading(index);

            try {
                provider.requestCandles(
                        symbol,
                        "15M",
                        new MarketDataManager.MarketDataCallback() {

                    @Override
                    public void onCandlesReceived(List<Candle> candles) {
                        activity.runOnUiThread(() -> {
                            if (!isAttachedToWindow()) return;

                            MarketWatchEngine.Result result =
                                    MarketWatchEngine.analyze(
                                            symbol,
                                            candles,
                                            24
                                    );

                            if (result == null) {
                                showUnavailable(
                                        index,
                                        "NOT ENOUGH VALID CANDLES"
                                );
                            } else {
                                showResult(index, result);
                            }

                            finishOneRequest();
                        });
                    }

                    @Override
                    public void onPriceReceived(double price) {
                        // The percentage and structure use candle data.
                    }

                    @Override
                    public void onError(String message) {
                        activity.runOnUiThread(() -> {
                            if (!isAttachedToWindow()) return;

                            showUnavailable(
                                    index,
                                    "LIVE DATA UNAVAILABLE"
                            );
                            finishOneRequest();
                        });
                    }
                });
            } catch (Exception exception) {
                showUnavailable(index, "REQUEST FAILED");
                finishOneRequest();
            }
        }
    }

    private void finishOneRequest() {
        if (!refreshing) return;

        pendingRequests = Math.max(0, pendingRequests - 1);

        if (pendingRequests == 0) {
            refreshing = false;

            if (refreshButton != null) {
                refreshButton.setEnabled(true);
                refreshButton.setAlpha(1f);
                refreshButton.setText("REFRESH ALL MARKETS");
            }

            if (refreshStatus != null) {
                SimpleDateFormat format =
                        new SimpleDateFormat(
                                "HH:mm:ss",
                                Locale.ENGLISH
                        );
                format.setTimeZone(
                        TimeZone.getTimeZone("Africa/Johannesburg")
                );

                refreshStatus.setText(
                        "Last refresh • " + format.format(new Date())
                                + " SAST • Refresh manually when needed."
                );
                refreshStatus.setTextColor(muted);
            }
        }
    }

    private void showResult(
            int index,
            MarketWatchEngine.Result result
    ) {
        int directionColor =
                "BULLISH".equals(result.direction) ? green
                : "BEARISH".equals(result.direction) ? red
                : yellow;

        priceViews[index].setText(
                "PRICE  •  " + formatPrice(
                        result.symbol,
                        result.price
                )
        );
        priceViews[index].setTextColor(blue);

        changeViews[index].setText(result.getChangeLabel());
        changeViews[index].setTextColor(
                result.changePercent > 0 ? green
                        : result.changePercent < 0 ? red : muted
        );

        directionViews[index].setText(
                "DIRECTION  •  " + result.direction
        );
        directionViews[index].setTextColor(directionColor);

        structureViews[index].setText(
                "STRUCTURE  •  " + result.structure
        );

        eventViews[index].setText(
                "MARKET EVENT  •  " + result.event
        );
        eventViews[index].setTextColor(
                result.event.contains("BULLISH") ? green
                        : result.event.contains("BEARISH") ? red
                        : muted
        );

        levelsViews[index].setText(
                "SUPPORT  •  " + formatPrice(
                        result.symbol, result.support
                )
                + "\nRESISTANCE  •  " + formatPrice(
                        result.symbol, result.resistance
                )
        );
    }

    private void setLoading(int index) {
        priceViews[index].setText(
                "PRICE  •  REQUESTING LIVE CANDLES..."
        );
        priceViews[index].setTextColor(blue);
        changeViews[index].setText("--");
        changeViews[index].setTextColor(muted);
        directionViews[index].setText("DIRECTION  •  LOADING");
        directionViews[index].setTextColor(yellow);
        structureViews[index].setText("STRUCTURE  •  --");
        eventViews[index].setText("MARKET EVENT  •  --");
        levelsViews[index].setText(
                "SUPPORT  •  --\nRESISTANCE  •  --"
        );
    }

    private void showUnavailable(int index, String message) {
        priceViews[index].setText("PRICE  •  " + message);
        priceViews[index].setTextColor(red);

        changeViews[index].setText("--");
        changeViews[index].setTextColor(muted);

        directionViews[index].setText("DIRECTION  •  UNAVAILABLE");
        directionViews[index].setTextColor(muted);

        structureViews[index].setText("STRUCTURE  •  UNAVAILABLE");
        eventViews[index].setText("MARKET EVENT  •  UNAVAILABLE");

        levelsViews[index].setText(
                "SUPPORT  •  --\nRESISTANCE  •  --"
        );
    }

    private void showAllUnavailable(String message) {
        for (int i = 0; i < symbols.length; i++) {
            showUnavailable(i, message);
        }
    }

    private String formatPrice(String symbol, double value) {
        if (!Double.isFinite(value)) return "--";

        if ("USD/JPY".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.3f", value);
        }

        if ("XAU/USD".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.2f", value);
        }

        return String.format(Locale.US, "%.5f", value);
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
