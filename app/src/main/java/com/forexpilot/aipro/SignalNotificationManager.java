package com.forexpilot.aipro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public class SignalNotificationManager {

    public static final String EXTRA_SYMBOL = "com.forexpilot.aipro.EXTRA_SYMBOL";
    public static final String EXTRA_TIMEFRAME = "com.forexpilot.aipro.EXTRA_TIMEFRAME";

    private static final String CHANNEL_ID = "forexpilot_signals";
    private static final String CHANNEL_NAME = "ForexPilot Signals";
    private static final int BASE_NOTIFICATION_ID = 7000;
    private static final int MAX_REMEMBERED_SIGNALS = 64;

    private final Context context;
    private final NotificationManager notificationManager;

    /*
     * Remember a bounded set rather than only the most recent signal.
     * This prevents A -> B -> A from producing the same A alert twice.
     */
    private final Set<String> notifiedSignalKeys =
            new LinkedHashSet<>();

    private String lastSignalKey = "";

    public SignalNotificationManager(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context cannot be null");
        }

        this.context = context.getApplicationContext();

        notificationManager = (NotificationManager)
                this.context.getSystemService(Context.NOTIFICATION_SERVICE);

        createNotificationChannel();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || notificationManager == null) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
        );

        channel.setDescription(
                "ForexPilot AI Pro trading signal alerts"
        );
        channel.enableVibration(true);

        notificationManager.createNotificationChannel(channel);
    }

    public synchronized boolean notifySignal(Signal signal) {
        if (signal == null || notificationManager == null) {
            return false;
        }

        Signal.Direction direction = signal.getDirection();

        if ((direction != Signal.Direction.BUY
                && direction != Signal.Direction.SELL)
                || !signal.isActionable()) {
            return false;
        }

        if (!hasNotificationPermission()) {
            return false;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                && !notificationManager.areNotificationsEnabled()) {
            return false;
        }

        String symbol = normalizeOrFallback(signal.getSymbol(), "UNKNOWN");
        String timeframe = normalizeOrFallback(signal.getTimeframe(), "UNKNOWN");

        String signalKey = createSignalKey(
                signal, symbol, timeframe
        );

        if (notifiedSignalKeys.contains(signalKey)) {
            return false;
        }

        boolean isBuy = direction == Signal.Direction.BUY;
        String directionText = isBuy ? "BUY" : "SELL";

        int accentColor = isBuy
                ? Color.rgb(40, 220, 125)
                : Color.rgb(255, 70, 80);

        String title = directionText + " • " + symbol;

        String content = timeframe
                + "\nEntry: " + formatPrice(symbol, signal.getEntry())
                + "\nSL: " + formatPrice(symbol, signal.getStopLoss())
                + "\nTP1: " + formatPrice(symbol, signal.getTakeProfit1())
                + "\nTP2: " + formatPrice(symbol, signal.getTakeProfit2())
                + "\nTP3: " + formatPrice(symbol, signal.getTakeProfit3());

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
        );
        intent.putExtra(EXTRA_SYMBOL, symbol);
        intent.putExtra(EXTRA_TIMEFRAME, timeframe);

        int notificationId = createNotificationId(symbol, timeframe, direction);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                getPendingIntentFlags()
        );

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle("ForexPilot AI Pro")
                        .setContentText(title + " • " + timeframe)
                        .setStyle(
                                new NotificationCompat.BigTextStyle()
                                        .bigText(content)
                        )
                        .setColor(accentColor)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(pendingIntent)
                        .setCategory(NotificationCompat.CATEGORY_ALARM);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setDefaults(Notification.DEFAULT_ALL);
        }

        try {
            notificationManager.notify(
                    notificationId,
                    builder.build()
            );

            rememberSignal(signalKey);
            lastSignalKey = signalKey;
            return true;

        } catch (SecurityException | RuntimeException exception) {
            return false;
        }
    }

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return context.checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }

        return true;
    }

    private void rememberSignal(String signalKey) {
        if (notifiedSignalKeys.remove(signalKey)) {
            notifiedSignalKeys.add(signalKey);
            return;
        }

        notifiedSignalKeys.add(signalKey);

        while (notifiedSignalKeys.size() > MAX_REMEMBERED_SIGNALS) {
            String oldest = notifiedSignalKeys.iterator().next();
            notifiedSignalKeys.remove(oldest);
        }
    }

    public synchronized void resetDuplicateProtection() {
        notifiedSignalKeys.clear();
        lastSignalKey = "";
    }

    public synchronized String getLastSignalKey() {
        return lastSignalKey;
    }

    private String createSignalKey(
            Signal signal,
            String symbol,
            String timeframe
    ) {
        String direction = signal.getDirection() == Signal.Direction.BUY
                ? "BUY" : "SELL";

        return symbol
                + "|" + timeframe
                + "|" + direction
                + "|" + formatPrice(symbol, signal.getEntry())
                + "|" + formatPrice(symbol, signal.getStopLoss())
                + "|" + formatPrice(symbol, signal.getTakeProfit1());
    }

    private int createNotificationId(
            String symbol,
            String timeframe,
            Signal.Direction direction
    ) {
        String key = symbol
                + "|" + timeframe
                + "|" + direction;

        return BASE_NOTIFICATION_ID
                + Math.abs(key.hashCode() % 1000);
    }

    private String formatPrice(String symbol, double price) {
        if (!MarketPriceFormatter.isValid(price)) {
            return "N/A";
        }

        return MarketPriceFormatter.format(symbol, price);
    }

    private String normalizeOrFallback(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim().toUpperCase(Locale.US);
    }

    private int getPendingIntentFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return PendingIntent.FLAG_UPDATE_CURRENT
                    | PendingIntent.FLAG_IMMUTABLE;
        }

        return PendingIntent.FLAG_UPDATE_CURRENT;
    }
}
