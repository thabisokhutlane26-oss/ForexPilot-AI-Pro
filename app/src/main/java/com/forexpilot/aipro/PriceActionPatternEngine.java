package com.forexpilot.aipro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Price-action pattern recognition using OHLC candles.
 *
 * Supported timeframes: 15M and 1H only.
 * Scores describe setup quality, not win probabilities.
 */
public final class PriceActionPatternEngine {

    private static final int MIN_CANDLES = 40;
    private static final int SWING_RADIUS = 3;

    private static final double DOUBLE_LEVEL_TOLERANCE = 0.0035;
    private static final double SHOULDER_TOLERANCE = 0.025;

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

        /**
         * Retained for compatibility with existing app code.
         * This is a heuristic setup score, not a probability.
         */
        public String getConfidenceLabel() {
            return getSetupScoreLabel();
        }

        public String getSetupScoreLabel() {
            return String.format(
                    Locale.US,
                    "%.0f/100",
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
        final double score;
        final int priority;

        Candidate(
                String pattern,
                String category,
                String direction,
                String status,
                double breakout,
                double invalidation,
                double score,
                int priority
        ) {
            this.pattern = pattern;
            this.category = category;
            this.direction = direction;
            this.status = status;
            this.breakout = breakout;
            this.invalidation = invalidation;
            this.score = score;
            this.priority = priority;
        }
    }

    public static Result analyze(
            String symbol,
            String timeframe,
            List<Candle> candles
    ) {
        if (symbol == null
                || symbol.trim().isEmpty()
                || !isSupportedTimeframe(timeframe)
                || candles == null
                || candles.size() < MIN_CANDLES) {
            return null;
        }

        List<Candle> data = normalize(candles);

        if (data == null || data.size() < MIN_CANDLES) {
            return null;
        }

        String normalizedSymbol = symbol.trim().toUpperCase(Locale.US);
        String normalizedTimeframe = timeframe.trim().toUpperCase(Locale.US);
        Candle latest = data.get(data.size() - 1);

        List<Pivot> highs = findHighs(data);
        List<Pivot> lows = findLows(data);

        if (highs.size() < 2 || lows.size() < 2) {
            return noPattern(normalizedSymbol, normalizedTimeframe, latest);
        }

        List<Candidate> candidates = new ArrayList<>();

        detectDoubleTop(data, highs, lows, candidates);
        detectDoubleBottom(data, highs, lows, candidates);
        detectHeadAndShoulders(data, highs, lows, candidates);
        detectInverseHeadAndShoulders(data, highs, lows, candidates);
        detectTriangles(data, highs, lows, candidates);
        detectFlag(data, candidates);

        if (candidates.isEmpty()) {
            return noPattern(normalizedSymbol, normalizedTimeframe, latest);
        }

        Collections.sort(
                candidates,
                new Comparator<Candidate>() {
                    @Override
                    public int compare(
                            Candidate first,
                            Candidate second
                    ) {
                        int priorityOrder = Integer.compare(
                                second.priority,
                                first.priority
                        );

                        if (priorityOrder != 0) {
                            return priorityOrder;
                        }

                        return Double.compare(
                                second.score,
                                first.score
                        );
                    }
                }
        );

        Candidate selected = candidates.get(0);

        return new Result(
                normalizedSymbol,
                normalizedTimeframe,
                selected.pattern,
                selected.category,
                selected.direction,
                selected.status,
                selected.breakout,
                selected.invalidation,
                clampScore(selected.score),
                latest.getClose(),
                latest.getTimestamp()
        );
    }

    private static boolean isSupportedTimeframe(
            String timeframe
    ) {
        if (timeframe == null) {
            return false;
        }

        String value = timeframe.trim().toUpperCase(Locale.US);

        return "15M".equals(value) || "1H".equals(value);
    }

    private static Result noPattern(
            String symbol,
            String timeframe,
            Candle latest
    ) {
        return new Result(
                symbol,
                timeframe,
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

    private static double clampScore(double score) {
        return Math.max(0.0, Math.min(100.0, score));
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

        if (!validPivotOrder(first, second)) return;

        if (relativeDifference(first.price, second.price)
                > DOUBLE_LEVEL_TOLERANCE) {
            return;
        }

        Pivot neckline = lowestLowBetween(
                lows,
                first.index,
                second.index
        );

        if (neckline == null) return;

        double average = (first.price + second.price) / 2.0;
        Candle latest = candles.get(candles.size() - 1);

        String status;

        if (latest.getClose() < neckline.price) {
            status = "CONFIRMED";
        } else if (latest.getClose() > average * 1.01) {
            status = "INVALIDATED";
        } else {
            status = "FORMING";
        }

        output.add(new Candidate(
                "DOUBLE TOP",
                "REVERSAL",
                "BEARISH",
                status,
                neckline.price,
                average * 1.01,
                "CONFIRMED".equals(status) ? 88 : 72,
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

        if (!validPivotOrder(first, second)) return;

        if (relativeDifference(first.price, second.price)
                > DOUBLE_LEVEL_TOLERANCE) {
            return;
        }

        Pivot neckline = highestHighBetween(
                highs,
                first.index,
                second.index
        );

        if (neckline == null) return;

        double average = (first.price + second.price) / 2.0;
        Candle latest = candles.get(candles.size() - 1);

        String status;

        if (latest.getClose() > neckline.price) {
            status = "CONFIRMED";
        } else if (latest.getClose() < average * 0.99) {
            status = "INVALIDATED";
        } else {
            status = "FORMING";
        }

        output.add(new Candidate(
                "DOUBLE BOTTOM",
                "REVERSAL",
                "BULLISH",
                status,
                neckline.price,
                average * 0.99,
                "CONFIRMED".equals(status) ? 88 : 72,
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

        if (!validPivotOrder(left, head) || !validPivotOrder(head, right)) {
            return;
        }

        if (!(head.price > left.price
                && head.price > right.price)) {
            return;
        }

        if (relativeDifference(left.price, right.price)
                > SHOULDER_TOLERANCE) {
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

        String status;

        if (latest.getClose() < neckline) {
            status = "CONFIRMED";
        } else if (latest.getClose() > head.price) {
            status = "INVALIDATED";
        } else {
            status = "FORMING";
        }

        output.add(new Candidate(
                "HEAD AND SHOULDERS",
                "REVERSAL",
                "BEARISH",
                status,
                neckline,
                head.price,
                "CONFIRMED".equals(status) ? 91 : 78,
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

        if (!validPivotOrder(left, head) || !validPivotOrder(head, right)) {
            return;
        }

        if (!(head.price < left.price
                && head.price < right.price)) {
            return;
        }

        if (relativeDifference(left.price, right.price)
                > SHOULDER_TOLERANCE) {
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

        String status;

        if (latest.getClose() > neckline) {
            status = "CONFIRMED";
        } else if (latest.getClose() < head.price) {
            status = "INVALIDATED";
        } else {
            status = "FORMING";
        }

        output.add(new Candidate(
                "INVERSE HEAD AND SHOULDERS",
                "REVERSAL",
                "BULLISH",
                status,
                neckline,
                head.price,
                "CONFIRMED".equals(status) ? 91 : 78,
                100
        ));
    }

    // ---------------------------------------------------------
    // TRIANGLE PATTERNS
    // ---------------------------------------------------------

    private static void detectTriangles(
            List<Candle> candles,
            List<Pivot> highs,
            List<Pivot> lows,
            List<Candidate> output
    ) {
        if (highs.size() < 3 || lows.size() < 3) return;

        Pivot h1 = highs.get(highs.size() - 3);
        Pivot h2 = highs.get(highs.size() - 2);
        Pivot h3 = highs.get(highs.size() - 1);

        Pivot l1 = lows.get(lows.size() - 3);
        Pivot l2 = lows.get(lows.size() - 2);
        Pivot l3 = lows.get(lows.size() - 1);

        if (!validPivotOrder(h1, h2)
                || !validPivotOrder(h2, h3)
                || !validPivotOrder(l1, l2)
                || !validPivotOrder(l2, l3)) {
            return;
        }

        double highSlope = h3.price - h1.price;
        double lowSlope = l3.price - l1.price;

        double averagePrice = (
                h1.price + h2.price + h3.price
                + l1.price + l2.price + l3.price
        ) / 6.0;

        if (averagePrice <= 0) return;

        double tolerance = averagePrice * 0.003;
        double resistance = (h1.price + h2.price + h3.price) / 3.0;
        double support = (l1.price + l2.price + l3.price) / 3.0;

        if (resistance <= support) return;

        Candle latest = candles.get(candles.size() - 1);
        String pattern = null;
        String direction = null;
        double score = 68;

        boolean flatHighs =
                Math.abs(highSlope) <= tolerance;

        boolean flatLows =
                Math.abs(lowSlope) <= tolerance;

        if (flatHighs && lowSlope > tolerance) {
            pattern = "ASCENDING TRIANGLE";
            direction = "BULLISH";
        } else if (flatLows && highSlope < -tolerance) {
            pattern = "DESCENDING TRIANGLE";
            direction = "BEARISH";
        } else if (highSlope < -tolerance
                && lowSlope > tolerance) {
            pattern = "SYMMETRICAL TRIANGLE";
            direction = "NEUTRAL";
            score = 62;
        }

        if (pattern == null) return;

        String status = "FORMING";
        double breakout;
        double invalidation;

        if ("BULLISH".equals(direction)) {
            breakout = resistance;
            invalidation = Math.min(support, l3.price);

            if (latest.getClose() > resistance) {
                status = "BREAKOUT";
            } else if (latest.getClose() < invalidation) {
                status = "INVALIDATED";
            }
        } else if ("BEARISH".equals(direction)) {
            breakout = support;
            invalidation = Math.max(resistance, h3.price);

            if (latest.getClose() < support) {
                status = "BREAKOUT";
            } else if (latest.getClose() > invalidation) {
                status = "INVALIDATED";
            }
        } else {
            breakout = resistance;
            invalidation = support;

            if (latest.getClose() > resistance) {
                status = "BULLISH BREAKOUT";
                direction = "BULLISH";
            } else if (latest.getClose() < support) {
                status = "BEARISH BREAKOUT";
                direction = "BEARISH";
            }
        }

        if ("BREAKOUT".equals(status)
                || "BULLISH BREAKOUT".equals(status)
                || "BEARISH BREAKOUT".equals(status)) {
            score += 12;
        }

        output.add(new Candidate(
                pattern,
                "CONTINUATION",
                direction,
                status,
                breakout,
                invalidation,
                score,
                70
        ));
    }

    // ---------------------------------------------------------
    // FLAG PATTERN
    // ---------------------------------------------------------

    private static void detectFlag(
            List<Candle> candles,
            List<Candidate> output
    ) {
        int size = candles.size();

        if (size < MIN_CANDLES) return;

        int impulseStart = size - 20;
        int impulseEnd = size - 10;

        double startClose =
                candles.get(impulseStart).getClose();

        double impulseClose =
                candles.get(impulseEnd).getClose();

        if (startClose <= 0 || impulseClose <= 0) return;

        double impulsePercent =
                ((impulseClose - startClose) / startClose) * 100.0;

        String direction;

        if (impulsePercent >= 1.0) {
            direction = "BULLISH";
        } else if (impulsePercent <= -1.0) {
            direction = "BEARISH";
        } else {
            return;
        }

        double flagHigh = Double.NEGATIVE_INFINITY;
        double flagLow = Double.POSITIVE_INFINITY;

        for (int i = size - 10; i < size; i++) {
            Candle candle = candles.get(i);

            flagHigh = Math.max(flagHigh, candle.getHigh());
            flagLow = Math.min(flagLow, candle.getLow());
        }

        if (!isFinitePositive(flagHigh)
                || !isFinitePositive(flagLow)
                || flagHigh <= flagLow) {
            return;
        }

        double flagRangePercent =
                ((flagHigh - flagLow) / impulseClose) * 100.0;

        // Reject a flag that is too wide to represent consolidation.
        if (flagRangePercent > Math.abs(impulsePercent) * 0.75) {
            return;
        }

        Candle latest = candles.get(size - 1);

        String status = "FORMING";
        double breakout;
        double invalidation;

        if ("BULLISH".equals(direction)) {
            breakout = flagHigh;
            invalidation = flagLow;

            if (latest.getClose() > flagHigh) {
                status = "BREAKOUT";
            } else if (latest.getClose() < flagLow) {
                status = "INVALIDATED";
            }
        } else {
            breakout = flagLow;
            invalidation = flagHigh;

            if (latest.getClose() < flagLow) {
                status = "BREAKOUT";
            } else if (latest.getClose() > flagHigh) {
                status = "INVALIDATED";
            }
        }

        double score = "BREAKOUT".equals(status) ? 82 : 68;

        output.add(new Candidate(
                "FLAG",
                "CONTINUATION",
                direction,
                status,
                breakout,
                invalidation,
                score,
                75
        ));
    }

    // ---------------------------------------------------------
    // CANDLE VALIDATION AND NORMALIZATION
    // ---------------------------------------------------------

    private static List<Candle> normalize(List<Candle> candles) {
        List<Candle> result = new ArrayList<>();

        for (Candle candle : candles) {
            if (candle == null) continue;

            double open = candle.getOpen();
            double high = candle.getHigh();
            double low = candle.getLow();
            double close = candle.getClose();

            if (!isFinitePositive(open)
                    || !isFinitePositive(high)
                    || !isFinitePositive(low)
                    || !isFinitePositive(close)) {
                continue;
            }

            if (high < low
                    || high < open
                    || high < close
                    || low > open
                    || low > close) {
                continue;
            }

            result.add(candle);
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
            if (unique.isEmpty()
                    || unique.get(unique.size() - 1).getTimestamp()
                    != candle.getTimestamp()) {
                unique.add(candle);
            } else {
                unique.set(unique.size() - 1, candle);
            }
        }

        return unique;
    }

    // ---------------------------------------------------------
    // SWING HIGH AND LOW DETECTION
    // ---------------------------------------------------------

    private static List<Pivot> findHighs(List<Candle> candles) {
        List<Pivot> result = new ArrayList<>();

        for (int i = SWING_RADIUS;
             i < candles.size() - SWING_RADIUS;
             i++) {

            double value = candles.get(i).getHigh();
            boolean isPivot = true;

            for (int j = i - SWING_RADIUS;
                 j <= i + SWING_RADIUS;
                 j++) {

                if (j == i) continue;

                if (candles.get(j).getHigh() >= value) {
                    isPivot = false;
                    break;
                }
            }

            if (isPivot) {
                result.add(new Pivot(i, value));
            }
        }

        return result;
    }

    private static List<Pivot> findLows(List<Candle> candles) {
        List<Pivot> result = new ArrayList<>();

        for (int i = SWING_RADIUS;
             i < candles.size() - SWING_RADIUS;
             i++) {

            double value = candles.get(i).getLow();
            boolean isPivot = true;

            for (int j = i - SWING_RADIUS;
                 j <= i + SWING_RADIUS;
                 j++) {

                if (j == i) continue;

                if (candles.get(j).getLow() <= value) {
                    isPivot = false;
                    break;
                }
            }

            if (isPivot) {
                result.add(new Pivot(i, value));
            }
        }

        return result;
    }

    // ---------------------------------------------------------
    // PIVOT HELPERS
    // ---------------------------------------------------------

    private static boolean validPivotOrder(
            Pivot first,
            Pivot second
    ) {
        return first != null
                && second != null
                && second.index > first.index;
    }

    private static Pivot lowestLowBetween(
            List<Pivot> pivots,
            int start,
            int end
    ) {
        Pivot selected = null;

        for (Pivot pivot : pivots) {
            if (pivot.index <= start || pivot.index >= end) {
                continue;
            }

            if (selected == null || pivot.price < selected.price) {
                selected = pivot;
            }
        }

        return selected;
    }

    private static Pivot highestHighBetween(
            List<Pivot> pivots,
            int start,
            int end
    ) {
        Pivot selected = null;

        for (Pivot pivot : pivots) {
            if (pivot.index <= start || pivot.index >= end) {
                continue;
            }

            if (selected == null || pivot.price > selected.price) {
                selected = pivot;
            }
        }

        return selected;
    }

    // ---------------------------------------------------------
    // NUMERIC HELPERS
    // ---------------------------------------------------------

    private static double relativeDifference(
            double first,
            double second
    ) {
        double average = (Math.abs(first) + Math.abs(second)) / 2.0;

        if (average <= 0) return Double.MAX_VALUE;

        return Math.abs(first - second) / average;
    }

    private static boolean isFinitePositive(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value)
                && value > 0;
    }
}
