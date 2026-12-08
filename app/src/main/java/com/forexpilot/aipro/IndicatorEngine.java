package com.forexpilot.aipro;

import java.util.List;

public final class IndicatorEngine {

    private IndicatorEngine() {
        // Utility class.
    }

    public static double ema(
            List<Candle> candles,
            int period
    ) {
        if (candles == null
                || period <= 0
                || candles.size() < period) {
            return Double.NaN;
        }

        double total = 0.0;

        for (int i = 0; i < period; i++) {
            Candle candle = candles.get(i);

            if (candle == null
                    || !validPrice(candle.getClose())) {
                return Double.NaN;
            }

            total += candle.getClose();
            if (!isFinite(total)) {
                return Double.NaN;
            }
        }

        double value = total / period;
        if (!isFinite(value)) {
            return Double.NaN;
        }

        double multiplier = 2.0 / (period + 1.0);

        for (int i = period; i < candles.size(); i++) {
            Candle candle = candles.get(i);

            if (candle == null
                    || !validPrice(candle.getClose())) {
                return Double.NaN;
            }

            double delta = candle.getClose() - value;
            if (!isFinite(delta)) {
                return Double.NaN;
            }

            value += delta * multiplier;
            if (!isFinite(value)) {
                return Double.NaN;
            }
        }

        return validResult(value);
    }

    public static double rsi(
            List<Candle> candles,
            int period
    ) {
        if (candles == null
                || period <= 0
                || candles.size() <= period) {
            return Double.NaN;
        }

        double gains = 0.0;
        double losses = 0.0;

        for (int i = 1; i <= period; i++) {
            Candle previous = candles.get(i - 1);
            Candle current = candles.get(i);

            if (!validClose(previous)
                    || !validClose(current)) {
                return Double.NaN;
            }

            double change = current.getClose() - previous.getClose();
            if (!isFinite(change)) {
                return Double.NaN;
            }

            if (change > 0.0) {
                gains += change;
            } else if (change < 0.0) {
                losses -= change;
            }
        }

        double averageGain = gains / period;
        double averageLoss = losses / period;

        if (!isFinite(averageGain)
                || !isFinite(averageLoss)
                || averageGain < 0.0
                || averageLoss < 0.0) {
            return Double.NaN;
        }

        long weight = period - 1L;

        for (int i = period + 1;
             i < candles.size();
             i++) {

            Candle previous = candles.get(i - 1);
            Candle current = candles.get(i);

            if (!validClose(previous)
                    || !validClose(current)) {
                return Double.NaN;
            }

            double change = current.getClose() - previous.getClose();
            if (!isFinite(change)) {
                return Double.NaN;
            }

            double gain = Math.max(change, 0.0);
            double loss = Math.max(-change, 0.0);

            averageGain = ((averageGain * weight) + gain) / period;
            averageLoss = ((averageLoss * weight) + loss) / period;

            if (!isFinite(averageGain)
                    || !isFinite(averageLoss)
                    || averageGain < 0.0
                    || averageLoss < 0.0) {
                return Double.NaN;
            }
        }

        // A completely flat market has neutral RSI.
        if (averageGain == 0.0 && averageLoss == 0.0) {
            return 50.0;
        }

        if (averageLoss == 0.0) {
            return 100.0;
        }

        if (averageGain == 0.0) {
            return 0.0;
        }

        double relativeStrength = averageGain / averageLoss;
        if (!isFinite(relativeStrength)) {
            return Double.NaN;
        }

        double result = 100.0 - (100.0 / (1.0 + relativeStrength));

        if (!isFinite(result)) {
            return Double.NaN;
        }

        return Math.max(0.0, Math.min(100.0, result));
    }

    public static double atr(
            List<Candle> candles,
            int period
    ) {
        if (candles == null
                || period <= 0
                || candles.size() <= period) {
            return Double.NaN;
        }

        double totalTrueRange = 0.0;

        for (int i = 1; i <= period; i++) {
            double trueRange = trueRange(
                    candles.get(i - 1),
                    candles.get(i)
            );

            if (!isFinite(trueRange) || trueRange < 0.0) {
                return Double.NaN;
            }

            totalTrueRange += trueRange;
            if (!isFinite(totalTrueRange)) {
                return Double.NaN;
            }
        }

        double averageTrueRange = totalTrueRange / period;
        if (!isFinite(averageTrueRange) || averageTrueRange < 0.0) {
            return Double.NaN;
        }

        long weight = period - 1L;

        for (int i = period + 1;
             i < candles.size();
             i++) {

            double range = trueRange(
                    candles.get(i - 1),
                    candles.get(i)
            );

            if (!isFinite(range) || range < 0.0) {
                return Double.NaN;
            }

            // Wilder's smoothing method.
            averageTrueRange = ((averageTrueRange * weight) + range) / period;

            if (!isFinite(averageTrueRange) || averageTrueRange < 0.0) {
                return Double.NaN;
            }
        }

        return validResult(averageTrueRange);
    }

    private static double trueRange(
            Candle previous,
            Candle current
    ) {
        if (!validCandle(previous)
                || !validCandle(current)) {
            return Double.NaN;
        }

        double highLow = current.getHigh() - current.getLow();
        double highPreviousClose = Math.abs(
                current.getHigh() - previous.getClose()
        );
        double lowPreviousClose = Math.abs(
                current.getLow() - previous.getClose()
        );

        return Math.max(
                highLow,
                Math.max(highPreviousClose, lowPreviousClose)
        );
    }

    public static double momentum(
            List<Candle> candles,
            int period
    ) {
        if (candles == null
                || period <= 0
                || candles.size() <= period) {
            return Double.NaN;
        }

        int lastIndex = candles.size() - 1;
        int previousIndex = lastIndex - period;

        Candle latest = candles.get(lastIndex);
        Candle previous = candles.get(previousIndex);

        if (!validClose(latest)
                || !validClose(previous)) {
            return Double.NaN;
        }

        return validResult(
                latest.getClose() - previous.getClose()
        );
    }

    public static String trend(
            List<Candle> candles,
            int fastPeriod,
            int slowPeriod
    ) {
        if (fastPeriod <= 0
                || slowPeriod <= 0
                || fastPeriod >= slowPeriod) {
            return "UNKNOWN";
        }

        double fastEma = ema(candles, fastPeriod);
        double slowEma = ema(candles, slowPeriod);

        if (!isFinite(fastEma)
                || !isFinite(slowEma)) {
            return "UNKNOWN";
        }

        if (fastEma > slowEma) {
            return "BULLISH";
        }

        if (fastEma < slowEma) {
            return "BEARISH";
        }

        return "NEUTRAL";
    }

    private static boolean validCandle(Candle candle) {
        if (candle == null) {
            return false;
        }

        double open = candle.getOpen();
        double high = candle.getHigh();
        double low = candle.getLow();
        double close = candle.getClose();

        if (!validPrice(open)
                || !validPrice(high)
                || !validPrice(low)
                || !validPrice(close)) {
            return false;
        }

        return high >= low
                && high >= open
                && high >= close
                && low <= open
                && low <= close;
    }

    private static boolean validClose(Candle candle) {
        return candle != null
                && validPrice(candle.getClose());
    }

    private static boolean validPrice(double value) {
        return isFinite(value) && value > 0.0;
    }

    private static boolean isFinite(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value);
    }

    private static double validResult(double value) {
        return isFinite(value)
                ? value
                : Double.NaN;
    }
}
