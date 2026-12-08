package com.forexpilot.aipro;

import java.util.Locale;
import java.util.Objects;

public class Signal {

    public enum Direction {
        BUY,
        SELL,
        WAIT
    }

    private final String symbol;
    private final String timeframe;
    private final Direction direction;

    private final double entry;
    private final double stopLoss;
    private final double takeProfit1;
    private final double takeProfit2;
    private final double takeProfit3;

    private final double rsi;
    private final double atr;
    private final String trend;

    private final long timestamp;

    public Signal(
            String symbol,
            String timeframe,
            Direction direction,
            double entry,
            double stopLoss,
            double takeProfit1,
            double takeProfit2,
            double takeProfit3,
            double rsi,
            double atr,
            String trend,
            long timestamp
    ) {
        this.symbol = (symbol == null || symbol.trim().isEmpty())
                ? "UNKNOWN"
                : symbol.trim().toUpperCase(Locale.US);
        this.timeframe = (timeframe == null || timeframe.trim().isEmpty())
                ? "UNKNOWN"
                : timeframe.trim().toUpperCase(Locale.US);
        this.direction = direction == null ? Direction.WAIT : direction;
        this.entry = entry;
        this.stopLoss = stopLoss;
        this.takeProfit1 = takeProfit1;
        this.takeProfit2 = takeProfit2;
        this.takeProfit3 = takeProfit3;
        this.rsi = rsi;
        this.atr = atr;
        this.trend = (trend == null || trend.trim().isEmpty())
                ? "UNKNOWN"
                : trend.trim();
        this.timestamp = timestamp > 0L ? timestamp : System.currentTimeMillis();
    }

    public String getSymbol() {
        return symbol;
    }

    public String getTimeframe() {
        return timeframe;
    }

    public Direction getDirection() {
        return direction;
    }

    public double getEntry() {
        return entry;
    }

    public double getStopLoss() {
        return stopLoss;
    }

    public double getTakeProfit1() {
        return takeProfit1;
    }

    public double getTakeProfit2() {
        return takeProfit2;
    }

    public double getTakeProfit3() {
        return takeProfit3;
    }

    public double getRsi() {
        return rsi;
    }

    public double getAtr() {
        return atr;
    }

    public String getTrend() {
        return trend;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public boolean isActionable() {
        return (direction == Direction.BUY || direction == Direction.SELL)
                && hasValidTradeLevels();
    }

    public boolean hasValidTradeLevels() {
        if (!isFinitePositive(entry)
                || !isFinitePositive(stopLoss)
                || !isFinitePositive(takeProfit1)
                || !isFinitePositive(takeProfit2)
                || !isFinitePositive(takeProfit3)) {
            return false;
        }

        if (direction == Direction.BUY) {
            return stopLoss < entry
                    && takeProfit1 > entry
                    && takeProfit2 > takeProfit1
                    && takeProfit3 > takeProfit2;
        }

        if (direction == Direction.SELL) {
            return stopLoss > entry
                    && takeProfit1 < entry
                    && takeProfit2 < takeProfit1
                    && takeProfit3 < takeProfit2;
        }

        return false;
    }

    private static boolean isFinitePositive(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value) && value > 0.0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Signal)) return false;
        Signal signal = (Signal) o;
        return timestamp == signal.timestamp
                && Double.compare(signal.entry, entry) == 0
                && Double.compare(signal.stopLoss, stopLoss) == 0
                && Double.compare(signal.takeProfit1, takeProfit1) == 0
                && Double.compare(signal.takeProfit2, takeProfit2) == 0
                && Double.compare(signal.takeProfit3, takeProfit3) == 0
                && Double.compare(signal.rsi, rsi) == 0
                && Double.compare(signal.atr, atr) == 0
                && Objects.equals(symbol, signal.symbol)
                && Objects.equals(timeframe, signal.timeframe)
                && direction == signal.direction
                && Objects.equals(trend, signal.trend);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                symbol,
                timeframe,
                direction,
                entry,
                stopLoss,
                takeProfit1,
                takeProfit2,
                takeProfit3,
                rsi,
                atr,
                trend,
                timestamp
        );
    }

    @Override
    public String toString() {
        return String.format(
                Locale.US,
                "Signal{%s %s %s entry=%.5f sl=%.5f tp1=%.5f tp2=%.5f tp3=%.5f trend=%s}",
                symbol,
                timeframe,
                direction,
                entry,
                stopLoss,
                takeProfit1,
                takeProfit2,
                takeProfit3,
                trend
        );
    }
}
