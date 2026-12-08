package com.forexpilot.aipro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class MarketWatchEngine {

    private static final int SWING_RADIUS = 3;
    private static final int DEFAULT_LOOKBACK = 24;
    private static final int MIN_CANDLES = 10;

    private MarketWatchEngine() {
    }

    public static class Result {
        public final String symbol;
        public final double price;
        public final double changePercent;
        public final String direction;
        public final String structure;
        public final String event;
        public final double support;
        public final double resistance;
        public final long timestamp;

        Result(
                String symbol,
                double price,
                double changePercent,
                String direction,
                String structure,
                String event,
                double support,
                double resistance,
                long timestamp
        ) {
            this.symbol = symbol;
            this.price = price;
            this.changePercent = changePercent;
            this.direction = direction;
            this.structure = structure;
            this.event = event;
            this.support = support;
            this.resistance = resistance;
            this.timestamp = timestamp;
        }

        public String getChangeLabel() {
            return MarketPriceFormatter.formatChange(changePercent);
        }
    }

    private static class Pivot {
        final int index;
        final double price;

        Pivot(int index, double price) {
            this.index = index;
            this.price = price;
        }
    }

    public static Result analyze(
            String symbol,
            List<Candle> candles
    ) {
        return analyze(symbol, candles, DEFAULT_LOOKBACK);
    }

    public static Result analyze(
            String symbol,
            List<Candle> candles,
            int lookback
    ) {
        if (symbol == null
                || symbol.trim().isEmpty()
                || candles == null
                || candles.size() < MIN_CANDLES) {
            return null;
        }

        List<Candle> data = normalizeCandles(candles);

        if (data == null || data.size() < MIN_CANDLES) {
            return null;
        }

        Candle latest = data.get(data.size() - 1);

        int barsBack = Math.max(1, lookback);
        int startIndex = Math.max(
                0,
                data.size() - 1 - barsBack
        );

        Candle startingCandle = data.get(startIndex);

        double latestPrice = latest.getClose();
        double firstPrice = startingCandle.getClose();

        if (!validPrice(latestPrice)
                || !validPrice(firstPrice)) {
            return null;
        }

        double change = (
                (latestPrice - firstPrice) / firstPrice
        ) * 100.0;

        if (!validNumber(change)) {
            return null;
        }

        List<Pivot> highs = findHighs(data);
        List<Pivot> lows = findLows(data);

        String structure = determineStructure(
                highs,
                lows
        );

        String direction = determineDirection(
                change,
                structure
        );

        String event = detectBreakout(
                data,
                highs,
                lows,
                structure
        );

        double support = nearestBelow(
                lows,
                latestPrice
        );
        if (!validPrice(support)) {
            support = lowestLowInWindow(data, barsBack, latestPrice);
        }

        double resistance = nearestAbove(
                highs,
                latestPrice
        );
        if (!validPrice(resistance)) {
            resistance = highestHighInWindow(data, barsBack, latestPrice);
        }

        return new Result(
                symbol.trim().toUpperCase(Locale.US),
                latestPrice,
                change,
                direction,
                structure,
                event,
                support,
                resistance,
                latest.getTimestamp()
        );
    }

    private static List<Candle> normalizeCandles(
            List<Candle> candles
    ) {
        List<Candle> result = new ArrayList<>();

        for (Candle candle : candles) {
            if (candle == null || !validCandle(candle)) {
                continue;
            }

            result.add(candle);
        }

        if (result.size() < MIN_CANDLES) {
            return null;
        }

        Collections.sort(
                result,
                new Comparator<Candle>() {
                    @Override
                    public int compare(Candle first, Candle second) {
                        return Long.compare(
                                first.getTimestamp(),
                                second.getTimestamp()
                        );
                    }
                }
        );

        List<Candle> unique = new ArrayList<>();

        for (Candle candle : result) {
            if (unique.isEmpty()) {
                unique.add(candle);
                continue;
            }

            int lastIndex = unique.size() - 1;
            Candle previous = unique.get(lastIndex);

            if (previous.getTimestamp()
                    == candle.getTimestamp()) {
                unique.set(lastIndex, candle);
            } else {
                unique.add(candle);
            }
        }

        return unique;
    }

    private static boolean validCandle(Candle candle) {
        double open = candle.getOpen();
        double high = candle.getHigh();
        double low = candle.getLow();
        double close = candle.getClose();
        double volume = candle.getVolume();

        if (!validPrice(open)
                || !validPrice(high)
                || !validPrice(low)
                || !validPrice(close)
                || !validNumber(volume)
                || volume < 0.0) {
            return false;
        }

        double bodyHigh = Math.max(open, close);
        double bodyLow = Math.min(open, close);

        return high >= bodyHigh
                && low <= bodyLow
                && high >= low;
    }

    private static List<Pivot> findHighs(
            List<Candle> candles
    ) {
        List<Pivot> result = new ArrayList<>();

        for (int i = SWING_RADIUS;
             i < candles.size() - SWING_RADIUS;
             i++) {

            double high = candles.get(i).getHigh();
            boolean pivot = true;

            for (int j = 1; j <= SWING_RADIUS; j++) {
                if (high <= candles.get(i - j).getHigh()
                        || high <= candles.get(i + j).getHigh()) {
                    pivot = false;
                    break;
                }
            }

            if (pivot) {
                result.add(new Pivot(i, high));
            }
        }

        return result;
    }

    private static List<Pivot> findLows(
            List<Candle> candles
    ) {
        List<Pivot> result = new ArrayList<>();

        for (int i = SWING_RADIUS;
             i < candles.size() - SWING_RADIUS;
             i++) {

            double low = candles.get(i).getLow();
            boolean pivot = true;

            for (int j = 1; j <= SWING_RADIUS; j++) {
                if (low >= candles.get(i - j).getLow()
                        || low >= candles.get(i + j).getLow()) {
                    pivot = false;
                    break;
                }
            }

            if (pivot) {
                result.add(new Pivot(i, low));
            }
        }

        return result;
    }

    private static String determineStructure(
            List<Pivot> highs,
            List<Pivot> lows
    ) {
        if (highs.size() < 2 || lows.size() < 2) {
            return "RANGING";
        }

        Pivot previousHigh = highs.get(highs.size() - 2);
        Pivot latestHigh = highs.get(highs.size() - 1);

        Pivot previousLow = lows.get(lows.size() - 2);
        Pivot latestLow = lows.get(lows.size() - 1);

        boolean higherHigh =
                latestHigh.price > previousHigh.price;

        boolean higherLow =
                latestLow.price > previousLow.price;

        boolean lowerHigh =
                latestHigh.price < previousHigh.price;

        boolean lowerLow =
                latestLow.price < previousLow.price;

        if (higherHigh && higherLow) {
            return "HH • HL";
        }

        if (lowerHigh && lowerLow) {
            return "LH • LL";
        }

        if (higherHigh && lowerLow) {
            return "HH • LL";
        }

        if (lowerHigh && higherLow) {
            return "LH • HL";
        }

        if (higherHigh) {
            return "HH";
        }

        if (higherLow) {
            return "HL";
        }

        if (lowerHigh) {
            return "LH";
        }

        if (lowerLow) {
            return "LL";
        }

        return "RANGING";
    }

    private static String determineDirection(
            double change,
            String structure
    ) {
        if ("HH • HL".equals(structure)) {
            return "BULLISH";
        }

        if ("LH • LL".equals(structure)) {
            return "BEARISH";
        }

        if (structure.contains("HH")
                && !structure.contains("LH")) {
            return "BULLISH";
        }

        if (structure.contains("LL")
                && !structure.contains("HL")) {
            return "BEARISH";
        }

        if (change > 0.05) {
            return "BULLISH";
        }

        if (change < -0.05) {
            return "BEARISH";
        }

        return "RANGING";
    }

    private static String detectBreakout(
            List<Candle> candles,
            List<Pivot> highs,
            List<Pivot> lows,
            String structure
    ) {
        if (highs.isEmpty() || lows.isEmpty()) {
            return "NO CONFIRMED BREAK";
        }

        Candle latest = candles.get(candles.size() - 1);

        Pivot lastHigh = highs.get(highs.size() - 1);
        Pivot lastLow = lows.get(lows.size() - 1);

        double close = latest.getClose();

        boolean bullishBreak = close > lastHigh.price;
        boolean bearishBreak = close < lastLow.price;

        if (bullishBreak) {
            if (structure.contains("LH")
                    || structure.contains("LL")) {
                return "BULLISH CHoCH";
            }

            return "BULLISH BOS";
        }

        if (bearishBreak) {
            if (structure.contains("HH")
                    || structure.contains("HL")) {
                return "BEARISH CHoCH";
            }

            return "BEARISH BOS";
        }

        return "NO CONFIRMED BREAK";
    }

    private static double nearestBelow(
            List<Pivot> pivots,
            double price
    ) {
        double result = Double.NaN;

        for (Pivot pivot : pivots) {
            if (pivot.price < price
                    && (Double.isNaN(result)
                    || pivot.price > result)) {
                result = pivot.price;
            }
        }

        return result;
    }

    private static double nearestAbove(
            List<Pivot> pivots,
            double price
    ) {
        double result = Double.NaN;

        for (Pivot pivot : pivots) {
            if (pivot.price > price
                    && (Double.isNaN(result)
                    || pivot.price < result)) {
                result = pivot.price;
            }
        }

        return result;
    }

    private static double lowestLowInWindow(
            List<Candle> candles,
            int barsBack,
            double latestPrice
    ) {
        int start = Math.max(0, candles.size() - 1 - barsBack);
        double minLow = Double.NaN;
        for (int i = start; i < candles.size(); i++) {
            double low = candles.get(i).getLow();
            if (validPrice(low) && low < latestPrice
                    && (Double.isNaN(minLow) || low < minLow)) {
                minLow = low;
            }
        }
        return minLow;
    }

    private static double highestHighInWindow(
            List<Candle> candles,
            int barsBack,
            double latestPrice
    ) {
        int start = Math.max(0, candles.size() - 1 - barsBack);
        double maxHigh = Double.NaN;
        for (int i = start; i < candles.size(); i++) {
            double high = candles.get(i).getHigh();
            if (validPrice(high) && high > latestPrice
                    && (Double.isNaN(maxHigh) || high > maxHigh)) {
                maxHigh = high;
            }
        }
        return maxHigh;
    }

    private static boolean validPrice(double value) {
        return validNumber(value) && value > 0.0;
    }

    private static boolean validNumber(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value);
    }
}
