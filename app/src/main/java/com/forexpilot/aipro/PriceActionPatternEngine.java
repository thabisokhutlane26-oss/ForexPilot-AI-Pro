package com.forexpilot.aipro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Price-action pattern recognition using OHLC candle data only.
 *
 * No indicators are drawn or displayed.
 * This class performs internal market-pattern analysis.
 */
public final class PriceActionPatternEngine {

    private static final int MIN_CANDLES = 40;
    private static final int SWING_RADIUS = 3;
    private static final double LEVEL_TOLERANCE = 0.0035;

    private PriceActionPatternEngine() {
    }

    public static final class Result {
        public final String symbol;
        public final String timeframe;
        public final String pattern;
        public final String category;
        public final String direction;
        public final String status;
        public final double breakoutLevel;
        public final double invalidationLevel;
        public final double confidence;
        public final double currentPrice;
        public final long timestamp;

        Result(
                String symbol,
                String timeframe,
                String pattern,
                String category,
                String direction,
                String status,
                double breakoutLevel,
                double invalidationLevel,
                double confidence,
                double currentPrice,
                long timestamp
        ) {
            this.symbol = symbol;
            this.timeframe = timeframe;
            this.pattern = pattern;
            this.category = category;
            this.direction = direction;
            this.status = status;
            this.breakoutLevel = breakoutLevel;
            this.invalidationLevel = invalidationLevel;
            this.confidence = confidence;
            this.currentPrice = currentPrice;
            this.timestamp = timestamp;
        }

        public String getStatusLabel() {
            return status;
        }

        public String getConfidenceLabel() {
            return String.format(
                    Locale.US,
                    "%.0f%%",
                    confidence
            );
        }
    }

    private static final class Pivot {
        final int index;
        final double price;

        Pivot(int index, double price) {
            this.index = index;
            this.price = price;
        }
    }

    private static final class Candidate {
        final String pattern;
        final String category;
        final String direction;
        final String status;
        final double breakout;
        final double invalidation;
        final double confidence;
        final int priority;

        Candidate(
                String pattern,
                String category,
                String direction,
                String status,
                double breakout,
                double invalidation,
                double confidence,
                int priority
        ) {
            this.pattern = pattern;
            this.category = category;
            this.direction = direction;
            this.status = status;
            this.breakout = breakout;
            this.invalidation = invalidation;
            this.confidence = confidence;
            this.priority = priority;
        }
    }

    public static Result analyze(
            String symbol,
            String timeframe,
            List<Candle> candles
    ) {
        if (symbol == null
                || timeframe == null
                || candles == null
                || candles.size() < MIN_CANDLES) {
            return null;
        }

        List<Candle> data = normalize(candles);

        if (data == null || data.size() < MIN_CANDLES) {
            return null;
        }

        Candle latest = data.get(data.size() - 1);

        List<Pivot> highs = findHighs(data);
        List<Pivot> lows = findLows(data);

        if (highs.size() < 2 || lows.size() < 2) {
            return noPattern(
                    symbol,
                    timeframe,
                    latest
            );
        }

        List<Candidate> candidates = new ArrayList<>();

        detectDoubleTop(
                data, highs, lows, candidates
        );

        detectDoubleBottom(
                data, highs, lows, candidates
        );

        detectHeadAndShoulders(
                data, highs, lows, candidates
        );

        detectInverseHeadAndShoulders(
                data, highs, lows, candidates
        );

        detectTriangles(
                data, highs, lows, candidates
        );

        detectFlag(
                data, candidates
        );

        if (candidates.isEmpty()) {
            return noPattern(
                    symbol,
                    timeframe,
                    latest
            );
        }

        Collections.sort(
                candidates,
                new Comparator<Candidate>() {
                    @Override
                    public int compare(
                            Candidate first,
                            Candidate second
                    ) {
                        int priorityOrder =
                                Integer.compare(
                                        second.priority,
                                        first.priority
                                );

                        if (priorityOrder != 0) {
                            return priorityOrder;
                        }

                        return Double.compare(
                                second.confidence,
                                first.confidence
                        );
                    }
                }
        );

        Candidate selected = candidates.get(0);

        return new Result(
                symbol.trim(),
                timeframe.trim(),
                selected.pattern,
                selected.category,
                selected.direction,
                selected.status,
                selected.breakout,
                selected.invalidation,
                selected.confidence,
                latest.getClose(),
                latest.getTimestamp()
        );
    }

    private static Result noPattern(
            String symbol,
            String timeframe,
            Candle latest
    ) {
        return new Result(
                symbol.trim(),
                timeframe.trim(),
                "NO CLEAR PATTERN",
                "NONE",
                "NEUTRAL",
                "NOT DETECTED",
                Double.NaN,
                Double.NaN,
                0,
                latest.getClose(),
                latest.getTimestamp()
        );
    }

    // ---------------------------------------------------------
    // DOUBLE TOP
    // ---------------------------------------------------------

    private static void detectDoubleTop(
            List<Candle> candles,
            List<Pivot> highs,
            List<Pivot> lows,
            List<Candidate> output
    ) {
        Pivot first = highs.get(highs.size() - 2);
        Pivot second = highs.get(highs.size() - 1);

        if (second.index <= first.index) return;

        double average =
                (first.price + second.price) / 2.0;

        if (relativeDifference(
                first.price,
                second.price
        ) > LEVEL_TOLERANCE) {
            return;
        }

        Pivot neckline = lowestLowBetween(
                lows,
                first.index,
                second.index
        );

        if (neckline == null) return;

        Candle latest = candles.get(candles.size() - 1);

        String status = latest.getClose() < neckline.price
                ? "CONFIRMED"
                : latest.getClose() > average * 1.01
                ? "INVALIDATED"
                : "FORMING";

        double confidence = 72;

        if (status.equals("CONFIRMED")) {
            confidence = 88;
        }

        output.add(new Candidate(
                "DOUBLE TOP",
                "REVERSAL",
                "BEARISH",
                status,
                neckline.price,
                average * 1.01,
                confidence,
                90
        ));
    }

    // ---------------------------------------------------------
    // DOUBLE BOTTOM
    // ---------------------------------------------------------

    private static void detectDoubleBottom(
            List<Candle> candles,
            List<Pivot> highs,
            List<Pivot> lows,
            List<Candidate> output
    ) {
        Pivot first = lows.get(lows.size() - 2);
        Pivot second = lows.get(lows.size() - 1);

        if (second.index <= first.index) return;

        double average =
                (first.price + second.price) / 2.0;

        if (relativeDifference(
                first.price,
                second.price
        ) > LEVEL_TOLERANCE) {
            return;
        }

        Pivot neckline = highestHighBetween(
                highs,
                first.index,
                second.index
        );

        if (neckline == null) return;

        Candle latest = candles.get(candles.size() - 1);

        String status = latest.getClose() > neckline.price
                ? "CONFIRMED"
                : latest.getClose() < average * 0.99
                ? "INVALIDATED"
                : "FORMING";

        output.add(new Candidate(
                "DOUBLE BOTTOM",
                "REVERSAL",
                "BULLISH",
                status,
                neckline.price,
                average * 0.99,
                status.equals("CONFIRMED") ? 88 : 72,
                90
        ));
    }

    // ---------------------------------------------------------
    // HEAD AND SHOULDERS
    // ---------------------------------------------------------

    private static void detectHeadAndShoulders(
            List<Candle> candles,
            List<Pivot> highs,
            List<Pivot> lows,
            List<Candidate> output
    ) {
        if (highs.size() < 3) return;

        int size = highs.size();

        Pivot left = highs.get(size - 3);
        Pivot head = highs.get(size - 2);
        Pivot right = highs.get(size - 1);

        if (!(head.price > left.price
                && head.price > right.price)) {
            return;
        }

        if (relativeDifference(
                left.price,
                right.price
        ) > 0.025) {
            return;
        }

        Pivot firstNeck = lowestLowBetween(
                lows,
                left.index,
                head.index
        );

        Pivot secondNeck = lowestLowBetween(
                lows,
                head.index,
                right.index
        );

        if (firstNeck == null || secondNeck == null) {
            return;
        }

        double neckline =
                (firstNeck.price + secondNeck.price) / 2.0;

        Candle latest = candles.get(candles.size() - 1);

        String status = latest.getClose() < neckline
                ? "CONFIRMED"
                : latest.getClose() > head.price
                ? "INVALIDATED"
                : "FORMING";

        output.add(new Candidate(
                "HEAD AND SHOULDERS",
                "REVERSAL",
                "BEARISH",
                status,
                neckline,
                head.price,
                status.equals("CONFIRMED") ? 91 : 78,
                100
        ));
    }

    // ---------------------------------------------------------
    // INVERSE HEAD AND SHOULDERS
    // ---------------------------------------------------------

    private static void detectInverseHeadAndShoulders(
            List<Candle> candles,
            List<Pivot> highs,
            List<Pivot> lows,
            List<Candidate> output
    ) {
        if (lows.size() < 3) return;

        int size = lows.size();

        Pivot left = lows.get(size - 3);
        Pivot head = lows.get(size - 2);
        Pivot right = lows.get(size - 1);

        if (!(head.price < left.price
                && head.price < right.price)) {
            return;
        }

        if (relativeDifference(
                left.price,
                right.price
        ) > 0.025) {
            return;
        }

        Pivot firstNeck = highestHighBetween(
                highs,
                left.index,
                head.index
        );

        Pivot secondNeck = highestHighBetween(
                highs,
                head.index,
                right.index
        );

        if (firstNeck == null || secondNeck == null) {
            return;
        }

        double neckline =
                (firstNeck.price + secondNeck.price) / 2.0;

        Candle latest = candles.get(candles.size() - 1);

        String status = latest.getClose() > neckline
                ? "CONFIRMED"
                : latest.getClose() < head.price
                ? "INVALIDATED"
                : "FORMING";

        output.add(new Candidate(
                "INVERSE HEAD AND SHOULDERS",
                "REVERSAL",
                "BULLISH",
                status,
                neckline,
                head.price,
                status.equals("CONFIRMED") ? 91 : 78,
                100
        ));
    }

    // ---------------------------------------------------------
    // TRIANGLES
    // ---------------------------------------------------------

    private static void detectTriangles(
            List<Candle> candles,
            List<Pivot> highs,
            List<Pivot> lows,
            List<Candidate> output
    ) {
        if (highs.size() < 2 || lows.size() < 2) {
            return;
        }

        Pivot h1 = highs.get(highs.size() - 2);
        Pivot h2 = highs.get(highs.size() - 1);

        Pivot l1 = lows.get(lows.size() - 2);
        Pivot l2 = lows.get(lows.size() - 1);

        double highSlope =
                normalizedSlope(h1, h2);

        double lowSlope =
                normalizedSlope(l1, l2);

        double price = candles.get(
                candles.size() - 1
        ).getClose();

        double upper = h2.price;
        double lower = l2.price;

        if (upper <= lower) return;

        if (highSlope < -0.0001
                && Math.abs(lowSlope) < 0.00015) {

            addTriangle(
                    candles,
                    output,
                    "DESCENDING TRIANGLE",
                    "BEARISH",
                    lower,
                    upper,
                    price,
                    75
            );

        } else if (Math.abs(highSlope) < 0.00015
                && lowSlope > 0.0001) {

            addTriangle(
                    candles,
                    output,
                    "ASCENDING TRIANGLE",
                    "BULLISH",
                    upper,
                    lower,
                    price,
                    75
            );

        } else if (highSlope < -0.0001
                && lowSlope > 0.0001) {

            addTriangle(
                    candles,
                    output,
                    "SYMMETRICAL TRIANGLE",
                    "NEUTRAL",
                    upper,
                    lower,
                    price,
                    68
            );
        }
    }

    private static void addTriangle(
            List<Candle> candles,
            List<Candidate> output,
            String name,
            String direction,
            double breakout,
            double invalidation,
            double price,
            double confidence
    ) {
        String status = "FORMING";
        String finalDirection = direction;

        if ("BULLISH".equals(direction)
                && price > breakout) {
            status = "CONFIRMED";
        } else if ("BEARISH".equals(direction)
                && price < breakout) {
            status = "CONFIRMED";
        } else if ("NEUTRAL".equals(direction)) {
            if (price > breakout) {
                status = "CONFIRMED";
                finalDirection = "BULLISH";
            } else if (price < invalidation) {
                status = "CONFIRMED";
                finalDirection = "BEARISH";
            }
        }

        output.add(new Candidate(
                name,
                "CONTINUATION",
                finalDirection,
                status,
                breakout,
                invalidation,
                status.equals("CONFIRMED")
                        ? confidence + 10
                        : confidence,
                65
        ));
    }

    // ---------------------------------------------------------
    // FLAG / PENNANT
    // ---------------------------------------------------------

    private static void detectFlag(
            List<Candle> candles,
            List<Candidate> output
    ) {
        int size = candles.size();

        if (size < 30) return;

        int impulseStart = size - 20;
        int impulseEnd = size - 8;

        double oldPrice =
                candles.get(impulseStart).getClose();

        double impulsePrice =
                candles.get(impulseEnd).getClose();

        if (oldPrice <= 0) return;

        double impulsePercent =
                ((impulsePrice - oldPrice) / oldPrice) * 100.0;

        if (Math.abs(impulsePercent) < 0.8) {
            return;
        }

        double rangeHigh = Double.NEGATIVE_INFINITY;
        double rangeLow = Double.POSITIVE_INFINITY;

        for (int i = size - 7; i < size; i++) {
            Candle candle = candles.get(i);

            rangeHigh = Math.max(
                    rangeHigh,
                    candle.getHigh()
            );

            rangeLow = Math.min(
                    rangeLow,
                    candle.getLow()
            );
        }

        double rangePercent =
                ((rangeHigh - rangeLow) / impulsePrice) * 100.0;

        if (rangePercent > Math.abs(impulsePercent) * 0.65) {
            return;
        }

        Candle latest = candles.get(size - 1);

        boolean bullish = impulsePercent > 0;

        String status;

        if (bullish && latest.getClose() > rangeHigh) {
            status = "CONFIRMED";
        } else if (!bullish && latest.getClose() < rangeLow) {
            status = "CONFIRMED";
        } else if (bullish && latest.getClose() < rangeLow) {
            status = "INVALIDATED";
        } else if (!bullish && latest.getClose() > rangeHigh) {
            status = "INVALIDATED";
        } else {
            status = "FORMING";
        }

        output.add(new Candidate(
                "BULLISH FLAG / PENNANT".replace(
                        "BULLISH",
                        bullish ? "BULLISH" : "BEARISH"
                ),
                "CONTINUATION",
                bullish ? "BULLISH" : "BEARISH",
                status,
                bullish ? rangeHigh : rangeLow,
                bullish ? rangeLow : rangeHigh,
                status.equals("CONFIRMED") ? 82 : 68,
                60
        ));
    }

    // ---------------------------------------------------------
    // SWING POINTS
    // ---------------------------------------------------------

    private static List<Pivot> findHighs(
            List<Candle> candles
    ) {
        List<Pivot> result = new ArrayList<>();

        for (int i = SWING_RADIUS;
             i < candles.size() - SWING_RADIUS;
             i++) {

            double value = candles.get(i).getHigh();
            boolean valid = true;

            for (int j = 1; j <= SWING_RADIUS; j++) {
                if (value <= candles.get(i - j).getHigh()
                        || value <= candles.get(i + j).getHigh()) {
                    valid = false;
                    break;
                }
            }

            if (valid) {
                result.add(new Pivot(i, value));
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

            double value = candles.get(i).getLow();
            boolean valid = true;

            for (int j = 1; j <= SWING_RADIUS; j++) {
                if (value >= candles.get(i - j).getLow()
                        || value >= candles.get(i + j).getLow()) {
                    valid = false;
                    break;
                }
            }

            if (valid) {
                result.add(new Pivot(i, value));
            }
        }

        return result;
    }

    private static Pivot lowestLowBetween(
            List<Pivot> pivots,
            int start,
            int end
    ) {
        Pivot result = null;

        for (Pivot pivot : pivots) {
            if (pivot.index > start
                    && pivot.index < end
                    && (result == null
                    || pivot.price < result.price)) {
                result = pivot;
            }
        }

        return result;
    }

    private static Pivot highestHighBetween(
            List<Pivot> pivots,
            int start,
            int end
    ) {
        Pivot result = null;

        for (Pivot pivot : pivots) {
            if (pivot.index > start
                    && pivot.index < end
                    && (result == null
                    || pivot.price > result.price)) {
                result = pivot;
            }
        }

        return result;
    }

    private static double normalizedSlope(
            Pivot first,
            Pivot second
    ) {
        int distance = second.index - first.index;

        if (distance <= 0 || first.price <= 0) {
            return 0;
        }

        return ((second.price - first.price) / first.price)
                / distance;
    }

    private static double relativeDifference(
            double first,
            double second
    ) {
        double average = (Math.abs(first) + Math.abs(second)) / 2.0;

        if (average <= 0) return Double.MAX_VALUE;

        return Math.abs(first - second) / average;
    }

    // ---------------------------------------------------------
    // CANDLE VALIDATION AND NORMALIZATION
    // ---------------------------------------------------------

    private static List<Candle> normalize(
            List<Candle> candles
    ) {
        List<Candle> sorted = new ArrayList<>();

        for (Candle candle : candles) {
            if (candle == null || !validCandle(candle)) {
                return null;
            }

            sorted.add(candle);
        }

        Collections.sort(
                sorted,
                new Comparator<Candle>() {
                    @Override
                    public int compare(
                            Candle first,
                            Candle second
                    ) {
                        return Long.compare(
                                first.getTimestamp(),
                                second.getTimestamp()
                        );
                    }
                }
        );

        List<Candle> unique = new ArrayList<>();

        for (Candle candle : sorted) {
            if (unique.isEmpty()) {
                unique.add(candle);
                continue;
            }

            int last = unique.size() - 1;

            if (unique.get(last).getTimestamp()
                    == candle.getTimestamp()) {
                unique.set(last, candle);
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

        if (!validNumber(open)
                || !validNumber(high)
                || !validNumber(low)
                || !validNumber(close)
                || !validNumber(volume)
                || open <= 0
                || high <= 0
                || low <= 0
                || close <= 0
                || volume < 0) {
            return false;
        }

        return high >= Math.max(open, close)
                && low <= Math.min(open, close)
                && high >= low;
    }

    private static boolean validNumber(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value);
    }
}
