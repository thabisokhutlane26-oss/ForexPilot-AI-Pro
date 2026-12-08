package com.forexpilot.aipro;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Locale;

public class SignalNotificationManager {

    public static final String CHANNEL_ID = "forexpilot_signals_channel";

    private static final int BASE_NOTIFICATION_ID = 5100;

    private final Context appContext;
    private final NotificationManager notificationManager;

    private String lastAlertKey = "";
    private long lastAlertTimestampMs = 0L;
    private static final long DEDUP_WINDOW_MS = 60_000L;

    public SignalNotificationManager(Context context) {
        this.appContext = context == null ? null : context.getApplicationContext();
        this.notificationManager = this.appContext == null
                ? null
                : (NotificationManager) this.appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        ensureChannel();
    }

    public void notifySignal(Signal signal) {
        if (signal == null || appContext == null || notificationManager == null) {
            return;
        }

        if (signal.getDirection() == null
                || (signal.getDirection() != Signal.Direction.BUY
                && signal.getDirection() != Signal.Direction.SELL)) {
            return;
        }

        String symbol = normalize(signal.getSymbol());
        String timeframe = normalize(signal.getTimeframe());
        if (symbol.isEmpty() || timeframe.isEmpty()) {
            return;
        }

        String directionName = signal.getDirection().name();
        String entryFormatted = formatPrice(symbol, signal.getEntry());
        String slFormatted = formatPrice(symbol, signal.getStopLoss());
        String tp1Formatted = formatPrice(symbol, signal.getTakeProfit1());

        String alertKey = symbol + "|" + timeframe + "|" + directionName + "|" + entryFormatted;
        long now = System.currentTimeMillis();

        synchronized (this) {
            if (alertKey.equals(lastAlertKey)
                    && now >= lastAlertTimestampMs
                    && now - lastAlertTimestampMs < DEDUP_WINDOW_MS) {
                return;
            }
            lastAlertKey = alertKey;
            lastAlertTimestampMs = now;
        }

        ensureChannel();

        Intent launchIntent = new Intent(appContext, MainActivity.class);
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent contentIntent = PendingIntent.getActivity(
                appContext,
                Math.abs(alertKey.hashCode()),
                launchIntent,
                pendingFlags
        );

        String title = directionName + " • " + symbol + " (" + timeframe + ")";
        String summary = "Entry " + entryFormatted
                + " • SL " + slFormatted
                + " • TP1 " + tp1Formatted;

        int smallIcon = resolveSmallIconResId();
        int notifId = BASE_NOTIFICATION_ID + (Math.abs(alertKey.hashCode()) % 900);

        try {
            android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new android.app.Notification.Builder(appContext, CHANNEL_ID)
                    : new android.app.Notification.Builder(appContext);

            builder.setSmallIcon(smallIcon)
                    .setContentTitle(title)
                    .setContentText(summary)
                    .setStyle(new android.app.Notification.BigTextStyle().bigText(summary))
                    .setContentIntent(contentIntent)
                    .setAutoCancel(true);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                builder.setShowWhen(true);
            }

            notificationManager.notify(notifId, builder.build());
        } catch (RuntimeException exception) {
            // Ignore notification dispatch failures on restricted devices/permissions.
        }
    }

    public void clearDeduplication() {
        synchronized (this) {
            lastAlertKey = "";
            lastAlertTimestampMs = 0L;
        }
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || appContext == null
                || notificationManager == null) {
            return;
        }

        try {
            String channelName = getStringSafe(R.string.signal_channel_name, "ForexPilot Signals");
            String channelDescription = getStringSafe(
                    R.string.signal_channel_description,
                    "ForexPilot AI Pro trading signal alerts"
            );

            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    channelName,
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            channel.setDescription(channelDescription);
            notificationManager.createNotificationChannel(channel);
        } catch (RuntimeException exception) {
            // Avoid crashing if channel creation is rejected.
        }
    }

    private int resolveSmallIconResId() {
        if (appContext == null) {
            return android.R.drawable.ic_dialog_info;
        }
        int resId = appContext.getResources().getIdentifier(
                "forexpilot_icon",
                "drawable",
                appContext.getPackageName()
        );
        return resId != 0 ? resId : android.R.drawable.ic_dialog_info;
    }

    private String getStringSafe(int resId, String fallback) {
        if (appContext == null) {
            return fallback;
        }
        try {
            String value = appContext.getString(resId);
            return value == null || value.trim().isEmpty() ? fallback : value;
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private String formatPrice(String symbol, double value) {
        String na = getStringSafe(R.string.price_not_available, "N/A");
        if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0) {
            return na;
        }
        if ("USD/JPY".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.3f", value);
        }
        if ("XAU/USD".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.2f", value);
        }
        return String.format(Locale.US, "%.5f", value);
    }

    private String normalize(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.US);
    }
}
