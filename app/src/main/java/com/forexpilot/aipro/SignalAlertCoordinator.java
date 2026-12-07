package com.forexpilot.aipro;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Coordinates completed multi-timeframe scans and turns a confirmed
 * confluence result into a single notification.
 *
 * A scan is evaluated only after all six timeframes have returned. This
 * prevents old candles/signals from a previous scan being mixed with new
 * results while one timeframe is still loading.
 */
public class SignalAlertCoordinator {

    private static final String[] TIMEFRAMES = {
            "5M", "15M", "30M", "1H", "4H", "1D"
    };

    private final BackgroundScanner scanner;
    private final SignalNotificationManager notificationManager;

    private final Map<String, List<Signal>> signalCache =
            new HashMap<>();

    private String currentMarket = "";
    private boolean enabled = true;
    private long scanGeneration = 0L;

    public SignalAlertCoordinator(
            BackgroundScanner scanner,
            SignalNotificationManager notificationManager) {

        this.scanner = scanner;
        this.notificationManager = notificationManager;

        if (this.scanner != null) {
            this.scanner.setCallback(new BackgroundScanner.ScanCallback() {
                @Override
                public void onScanStarted() {
                    SignalAlertCoordinator.this.onScanStarted();
                }

                @Override
                public void onTimeframeResult(
                        String market, String timeframe, Signal signal) {
                    SignalAlertCoordinator.this.onTimeframeResult(
                            market, timeframe, signal);
                }

                @Override
                public void onScanCompleted(
                        String market, List<Signal> signals) {
                    SignalAlertCoordinator.this.onScanCompleted(
                            market, signals);
                }

                @Override
                public void onScanError(
                        String market, String timeframe, String message) {
                    SignalAlertCoordinator.this.onScanError(
                            market, timeframe, message);
                }
            });
        }
    }

    public synchronized void setEnabled(boolean enabled) {
        this.enabled = enabled;

        if (!enabled) {
            signalCache.clear();
            scanGeneration++;
        }
    }

    public synchronized boolean isEnabled() {
        return enabled;
    }

    public void start() {
        if (scanner != null && isEnabled()) {
            scanner.start();
        }
    }

    public void stop() {
        if (scanner != null) {
            scanner.stop();
        }

        synchronized (this) {
            signalCache.clear();
            currentMarket = "";
            scanGeneration++;
        }
    }

    public void scanNow(String market) {
        if (scanner == null || !isEnabled()) return;

        setMarket(market);
        scanner.scanNow();
    }

    public void setMarket(String market) {
        if (market == null || market.trim().isEmpty()) return;

        String normalized = market.trim();

        synchronized (this) {
            if (!normalized.equals(currentMarket)) {
                currentMarket = normalized;
                signalCache.clear();
                scanGeneration++;
            }
        }

        if (scanner != null) {
            scanner.setMarket(normalized);
        }
    }

    public synchronized String getCurrentMarket() {
        return currentMarket;
    }

    /**
     * Called at the start of every scan. Invalidates all cached results so
     * a failed timeframe cannot silently reuse an older signal.
     */
    public synchronized void onScanStarted() {
        if (!enabled) return;

        scanGeneration++;
        signalCache.remove(currentMarket);
    }

    /**
     * Timeframe callbacks are deliberately not evaluated individually.
     * The complete batch is evaluated in onScanCompleted().
     */
    public synchronized void onTimeframeResult(
            String market, String timeframe, Signal signal) {

        if (!enabled || !isCurrentMarket(market)
                || timeframe == null || signal == null) {
            return;
        }

        // Keep a clean copy for diagnostics/state consistency only.
        List<Signal> signals = signalCache.get(market);
        if (signals == null) {
            signals = new ArrayList<>();
            signalCache.put(market, signals);
        }

        replaceTimeframeSignal(signals, timeframe, signal);
    }

    public synchronized void onScanCompleted(
            String market, List<Signal> signals) {

        if (!enabled || notificationManager == null
                || !isCurrentMarket(market) || signals == null) {
            return;
        }

        List<Signal> completeBatch = buildCompleteBatch(market, signals);

        if (completeBatch == null) {
            // Incomplete or malformed scan: do not create a confluence
            // from a mixture of current and stale timeframe results.
            signalCache.remove(market);
            return;
        }

        signalCache.put(market, new ArrayList<>(completeBatch));
        evaluateConfluence(market, completeBatch);
    }

    public synchronized void onScanError(
            String market, String timeframe, String message) {
        // The scan will not notify unless its completed batch contains
        // one valid result for every required timeframe.
    }

    private boolean isCurrentMarket(String market) {
        return market != null
                && !market.trim().isEmpty()
                && market.trim().equals(currentMarket);
    }

    private List<Signal> buildCompleteBatch(
            String market, List<Signal> signals) {

        Map<String, Signal> byTimeframe = new HashMap<>();

        for (Signal signal : signals) {
            if (signal == null) continue;

            String symbol = signal.getSymbol();
            String timeframe = signal.getTimeframe();

            if (symbol == null || !market.equalsIgnoreCase(symbol.trim())
                    || timeframe == null) {
                continue;
            }

            String normalizedTimeframe = normalizeTimeframe(timeframe);
            if (!isRequiredTimeframe(normalizedTimeframe)) continue;

            byTimeframe.put(normalizedTimeframe, signal);
        }

        if (byTimeframe.size() != TIMEFRAMES.length) {
            return null;
        }

        List<Signal> complete = new ArrayList<>();
        Set<String> added = new HashSet<>();

        for (String timeframe : TIMEFRAMES) {
            Signal signal = byTimeframe.get(timeframe);
            if (signal == null || !added.add(timeframe)) {
                return null;
            }
            complete.add(signal);
        }

        return complete;
    }

    private String normalizeTimeframe(String timeframe) {
        return timeframe == null
                ? ""
                : timeframe.trim().toUpperCase(java.util.Locale.US);
    }

    private boolean isRequiredTimeframe(String timeframe) {
        for (String required : TIMEFRAMES) {
            if (required.equals(timeframe)) return true;
        }
        return false;
    }

    private void replaceTimeframeSignal(
            List<Signal> signals,
            String timeframe,
            Signal newSignal) {

        String normalized = normalizeTimeframe(timeframe);

        for (int i = 0; i < signals.size(); i++) {
            Signal existing = signals.get(i);

            if (existing != null
                    && normalized.equals(
                    normalizeTimeframe(existing.getTimeframe()))) {
                signals.set(i, newSignal);
                return;
            }
        }

        signals.add(newSignal);
    }

    private void evaluateConfluence(
            String market, List<Signal> signals) {

        if (!enabled || notificationManager == null
                || signals == null
                || signals.size() != TIMEFRAMES.length) {
            return;
        }

        List<MultiTimeframeEngine.TimeframeResult> results =
                new ArrayList<>();

        for (String timeframe : TIMEFRAMES) {
            Signal signal = findSignal(signals, timeframe);

            if (signal == null) return;

            results.add(new MultiTimeframeEngine.TimeframeResult(
                    timeframe,
                    signal.getDirection(),
                    signal.getTrend(),
                    signal.getRsi(),
                    signal.getAtr()
            ));
        }

        MultiTimeframeEngine.ConfluenceResult confluence =
                MultiTimeframeEngine.calculateConfluence(results);

        if (confluence == null) return;

        Signal.Direction direction = confluence.getDirection();

        if (direction == null
                || direction == Signal.Direction.WAIT
                || confluence.getStrength() < 4) {
            return;
        }

        Signal notificationSignal =
                selectNotificationSignal(signals, direction);

        if (notificationSignal != null) {
            notificationManager.notifySignal(notificationSignal);
        }
    }

    private Signal findSignal(
            List<Signal> signals, String timeframe) {

        for (Signal signal : signals) {
            if (signal != null
                    && timeframe.equalsIgnoreCase(
                    signal.getTimeframe())) {
                return signal;
            }
        }

        return null;
    }

    private Signal selectNotificationSignal(
            List<Signal> signals,
            Signal.Direction direction) {

        String[] priority = {
                "15M", "30M", "5M", "1H", "4H", "1D"
        };

        for (String timeframe : priority) {
            Signal signal = findSignal(signals, timeframe);

            if (signal != null
                    && signal.getDirection() == direction) {
                return signal;
            }
        }

        return null;
    }

    public synchronized void clearMarket(String market) {
        if (market != null) {
            signalCache.remove(market.trim());
        }
    }

    public synchronized void clearAll() {
        signalCache.clear();
        scanGeneration++;
    }
}
