package com.forexpilot.aipro;

import java.util.Locale;
import java.util.Objects;

public class Candle {

    private final long timestamp;
    private final double open;
    private final double high;
    private final double low;
    private final double close;
    private final double volume;

    public Candle(
            long timestamp,
            double open,
            double high,
            double low,
            double close,
            double volume
    ) {
        this.timestamp = Math.max(0L, timestamp);
        this.open = open;
        this.high = high;
        this.low = low;
        this.close = close;
        this.volume = (!Double.isNaN(volume) && !Double.isInfinite(volume) && volume >= 0.0)
                ? volume
                : 0.0;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public double getOpen() {
        return open;
    }

    public double getHigh() {
        return high;
    }

    public double getLow() {
        return low;
    }

    public double getClose() {
        return close;
    }

    public double getVolume() {
        return volume;
    }

    public boolean isBullish() {
        return Double.isFinite(close) && Double.isFinite(open) && close >= open;
    }

    public boolean isBearish() {
        return Double.isFinite(close) && Double.isFinite(open) && close < open;
    }

    public boolean isValid() {
        return Double.isFinite(open)
                && Double.isFinite(high)
                && Double.isFinite(low)
                && Double.isFinite(close)
                && Double.isFinite(volume)
                && open > 0.0
                && high > 0.0
                && low > 0.0
                && close > 0.0
                && volume >= 0.0
                && high >= low
                && high >= open
                && high >= close
                && low <= open
                && low <= close;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Candle)) return false;
        Candle candle = (Candle) o;
        return timestamp == candle.timestamp
                && Double.compare(candle.open, open) == 0
                && Double.compare(candle.high, high) == 0
                && Double.compare(candle.low, low) == 0
                && Double.compare(candle.close, close) == 0
                && Double.compare(candle.volume, volume) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(timestamp, open, high, low, close, volume);
    }

    @Override
    public String toString() {
        return String.format(
                Locale.US,
                "Candle{ts=%d, O=%.5f, H=%.5f, L=%.5f, C=%.5f, V=%.2f}",
                timestamp, open, high, low, close, volume
        );
    }
}
