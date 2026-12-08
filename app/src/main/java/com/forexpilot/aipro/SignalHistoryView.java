package com.forexpilot.aipro;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

public class SignalHistoryView extends ScrollView {

    private final Activity activity;
    private final SignalHistoryStore store;
    private final LinearLayout content;

    private final int background = Color.rgb(7, 11, 18);
    private final int cardColor = Color.rgb(15, 22, 33);
    private final int borderColor = Color.rgb(35, 47, 64);
    private final int white = Color.rgb(245, 248, 252);
    private final int muted = Color.rgb(145, 158, 175);
    private final int green = Color.rgb(20, 190, 100);
    private final int red = Color.rgb(230, 65, 75);
    private final int yellow = Color.rgb(225, 175, 45);
    private final int blue = Color.rgb(45, 120, 230);

    public SignalHistoryView(Activity activity, SignalHistoryStore store) {
        super(activity);

        if (activity == null) {
            throw new IllegalArgumentException("Activity cannot be null");
        }

        this.activity = activity;
        this.store = store;

        setFillViewport(true);
        setBackgroundColor(background);

        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(12), dp(12), dp(18));

        addView(content, new LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
        ));

        refresh();
    }

    public void refresh() {
        content.removeAllViews();

        addTitle();

        if (store == null) {
            showEmpty("HISTORY STORAGE NOT AVAILABLE");
            return;
        }

        List<JSONObject> records = store.getAll();

        if (records == null || records.isEmpty()) {
            showEmpty("NO SAVED SIGNALS YET");
            return;
        }

        int validCount = 0;
        for (JSONObject record : records) {
            if (record != null) {
                validCount++;
            }
        }

        if (validCount == 0) {
            showEmpty("NO SAVED SIGNALS YET");
            return;
        }

        addText(
                validCount + " SAVED SIGNAL"
                        + (validCount == 1 ? "" : "S"),
                muted,
                11,
                true
        );

        addSpace(10);

        for (JSONObject record : records) {
            if (record != null) {
                addRecord(record);
            }
        }
    }

    private void addTitle() {
        TextView title = new TextView(activity);
        title.setText("SIGNAL HISTORY");
        title.setTextColor(white);
        title.setTextSize(21);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);

        content.addView(title);

        TextView subtitle = new TextView(activity);
        subtitle.setText("Your previously generated trading signals");
        subtitle.setTextColor(muted);
        subtitle.setTextSize(12);

        LinearLayout.LayoutParams subtitleParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        subtitleParams.topMargin = dp(4);
        content.addView(subtitle, subtitleParams);

        addSpace(14);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);

        Button refreshButton = createButton("REFRESH", blue);
        refreshButton.setOnClickListener(v -> refresh());

        actions.addView(refreshButton, new LinearLayout.LayoutParams(
                0, dp(42), 1
        ));

        LinearLayout.LayoutParams clearParams =
                new LinearLayout.LayoutParams(0, dp(42), 1);

        clearParams.leftMargin = dp(8);

        Button clearButton = createButton("CLEAR HISTORY", red);
        clearButton.setEnabled(store != null);
        clearButton.setAlpha(store == null ? 0.45f : 1f);
        clearButton.setOnClickListener(v -> confirmClear());

        actions.addView(clearButton, clearParams);
        content.addView(actions);

        addSpace(14);
    }

    private void addRecord(JSONObject record) {
        String rawSymbol = record.optString("symbol", "");
        String rawTimeframe = record.optString("timeframe", "");
        String rawDirection = record.optString("direction", "WAIT");
        String rawTrend = record.optString("trend", "");

        long timestamp = record.optLong("timestamp", 0L);

        double entry = parseJsonDouble(record, "entry");
        double stopLoss = parseJsonDouble(record, "stopLoss");
        double takeProfit1 = parseJsonDouble(record, "takeProfit1");
        double takeProfit2 = parseJsonDouble(record, "takeProfit2");
        double takeProfit3 = parseJsonDouble(record, "takeProfit3");

        String symbol = rawSymbol.trim().isEmpty()
                ? "UNKNOWN MARKET"
                : rawSymbol.trim().toUpperCase(Locale.US);

        String timeframe = rawTimeframe.trim().isEmpty()
                ? "UNKNOWN TF"
                : rawTimeframe.trim().toUpperCase(Locale.US);

        String trend = rawTrend.trim().isEmpty()
                ? "--"
                : rawTrend.trim();

        String direction = rawDirection.trim().isEmpty()
                ? "WAIT"
                : rawDirection.trim().toUpperCase(Locale.US);

        int directionColor = "BUY".equals(direction)
                ? green
                : ("SELL".equals(direction) ? red : yellow);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(13), dp(13), dp(13));
        card.setBackground(createBackground(cardColor, borderColor, 12));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(11);
        content.addView(card, cardParams);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView market = new TextView(activity);
        market.setText(symbol.replace("/", ""));
        market.setTextColor(white);
        market.setTextSize(16);
        market.setTypeface(Typeface.DEFAULT, Typeface.BOLD);

        header.addView(market, new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1
        ));

        TextView badge = new TextView(activity);
        badge.setText(direction);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(11);
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setPadding(dp(9), dp(5), dp(9), dp(5));
        badge.setBackground(createBackground(directionColor, directionColor, 7));

        header.addView(badge);

        card.addView(header);

        addCardText(card, timeframe + "  •  " + trend, muted, 11, false);

        String date = timestamp > 0L
                ? SignalHistoryStore.formatTimestamp(timestamp)
                : "Date unavailable";

        addCardText(card, date, muted, 11, false);

        addCardDivider(card);

        addPriceRow(card, "ENTRY", symbol, entry);
        addPriceRow(card, "STOP LOSS", symbol, stopLoss);
        addPriceRow(card, "TAKE PROFIT 1", symbol, takeProfit1);
        addPriceRow(card, "TAKE PROFIT 2", symbol, takeProfit2);
        addPriceRow(card, "TAKE PROFIT 3", symbol, takeProfit3);
    }

    private double parseJsonDouble(JSONObject record, String key) {
        if (record == null || key == null || record.isNull(key)) {
            return Double.NaN;
        }

        double value = record.optDouble(key, Double.NaN);
        if (!Double.isNaN(value) && !Double.isInfinite(value)) {
            return value;
        }

        String raw = record.optString(key, "").trim();
        if (raw.isEmpty() || "NaN".equalsIgnoreCase(raw)) {
            return Double.NaN;
        }

        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException ignored) {
            return Double.NaN;
        }
    }

    private void addPriceRow(
            LinearLayout parent,
            String label,
            String symbol,
            double value
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));

        TextView left = new TextView(activity);
        left.setText(label);
        left.setTextColor(muted);
        left.setTextSize(11);

        row.addView(left, new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1
        ));

        TextView right = new TextView(activity);
        right.setText(formatPrice(symbol, value));
        right.setTextColor(white);
        right.setTextSize(12);
        right.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);

        row.addView(right);

        parent.addView(row);
    }

    private String formatPrice(String symbol, double value) {
        if (!MarketPriceFormatter.isValid(value)) {
            return "--";
        }
        return MarketPriceFormatter.format(symbol, value);
    }

    private void addCardDivider(LinearLayout parent) {
        View divider = new View(activity);
        divider.setBackgroundColor(borderColor);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        dp(1)
                );

        params.topMargin = dp(9);
        params.bottomMargin = dp(7);

        parent.addView(divider, params);
    }

    private void addCardText(
            LinearLayout parent,
            String value,
            int color,
            int size,
            boolean bold
    ) {
        TextView text = new TextView(activity);
        text.setText(value);
        text.setTextColor(color);
        text.setTextSize(size);

        if (bold) {
            text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        params.topMargin = dp(5);
        parent.addView(text, params);
    }

    private void showEmpty(String message) {
        LinearLayout emptyCard = new LinearLayout(activity);
        emptyCard.setOrientation(LinearLayout.VERTICAL);
        emptyCard.setGravity(Gravity.CENTER);
        emptyCard.setPadding(dp(18), dp(28), dp(18), dp(28));
        emptyCard.setBackground(createBackground(cardColor, borderColor, 12));

        TextView messageView = new TextView(activity);
        messageView.setText(message);
        messageView.setTextColor(muted);
        messageView.setTextSize(13);
        messageView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        messageView.setGravity(Gravity.CENTER);

        emptyCard.addView(messageView);

        TextView hint = new TextView(activity);
        hint.setText("New generated signals will appear here.");
        hint.setTextColor(muted);
        hint.setTextSize(11);
        hint.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams hintParams =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        hintParams.topMargin = dp(8);
        emptyCard.addView(hint, hintParams);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                );

        params.topMargin = dp(8);
        content.addView(emptyCard, params);
    }

    private void confirmClear() {
        if (store == null || !isActivitySafe()) {
            return;
        }

        new AlertDialog.Builder(activity)
                .setTitle("CLEAR SIGNAL HISTORY?")
                .setMessage("This permanently clears all saved signal records.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("CLEAR", (dialog, which) -> {
                    if (store != null) {
                        store.clear();
                        refresh();
                    }
                })
                .show();
    }

    private boolean isActivitySafe() {
        if (activity.isFinishing()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            return !activity.isDestroyed();
        }
        return true;
    }

    private Button createButton(String label, int color) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(10);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setPadding(dp(5), 0, dp(5), 0);
        button.setBackground(createBackground(color, color, 8));
        return button;
    }

    private TextView addText(
            String value,
            int color,
            int size,
            boolean bold
    ) {
        TextView text = new TextView(activity);
        text.setText(value);
        text.setTextColor(color);
        text.setTextSize(size);

        if (bold) {
            text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }

        content.addView(text);
        return text;
    }

    private void addSpace(int height) {
        View space = new View(activity);
        content.addView(space, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(height)
        ));
    }

    private GradientDrawable createBackground(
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
        return (int) (value * getResources()
                .getDisplayMetrics().density + 0.5f);
    }
}
