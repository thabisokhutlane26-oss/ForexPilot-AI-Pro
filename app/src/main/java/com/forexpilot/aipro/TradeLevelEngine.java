package com.forexpilot.aipro;

public final class TradeLevelEngine {

    private static final double ATR_STOP_MULTIPLIER = 1.5;

    private TradeLevelEngine() {
    }

    public static double calculateStopLoss(
            Signal.Direction direction,
            double entry,
            double atr
    ) {
        if (!isFinitePositive(entry)
                || !isFinitePositive(atr)
                || direction == null) {
            return Double.NaN;
        }

        double stopDistance = atr * ATR_STOP_MULTIPLIER;

        if (!isFinitePositive(stopDistance)) {
            return Double.NaN;
        }

        if (direction == Signal.Direction.BUY) {
            // Require meaningful distance so stopLoss stays strictly below entry in IEEE-754 float/double.
            if (stopDistance >= entry) {
                return Double.NaN;
            }
            double stopLoss = entry - stopDistance;
            return isFinitePositive(stopLoss) && stopLoss < entry
                    ? stopLoss : Double.NaN;
        }

        if (direction == Signal.Direction.SELL) {
            double stopLoss = entry + stopDistance;
            return isFinitePositive(stopLoss) && stopLoss > entry
                    ? stopLoss : Double.NaN;
        }

        return Double.NaN;
    }

    public static double calculateTakeProfit1(
            Signal.Direction direction,
            double entry,
            double stopLoss
    ) {
        return calculateTakeProfit(direction, entry, stopLoss, 1.0);
    }

    public static double calculateTakeProfit2(
            Signal.Direction direction,
            double entry,
            double stopLoss
    ) {
        return calculateTakeProfit(direction, entry, stopLoss, 2.0);
    }

    public static double calculateTakeProfit3(
            Signal.Direction direction,
            double entry,
            double stopLoss
    ) {
        return calculateTakeProfit(direction, entry, stopLoss, 3.0);
    }

    private static double calculateTakeProfit(
            Signal.Direction direction,
            double entry,
            double stopLoss,
            double riskMultiple
    ) {
        if (direction == null
                || !isFinitePositive(entry)
                || !isFinitePositive(stopLoss)
                || !isFinitePositive(riskMultiple)) {
            return Double.NaN;
        }

        double risk;

        if (direction == Signal.Direction.BUY) {
            if (stopLoss >= entry) {
                return Double.NaN;
            }
            risk = entry - stopLoss;
        } else if (direction == Signal.Direction.SELL) {
            if (stopLoss <= entry) {
                return Double.NaN;
            }
            risk = stopLoss - entry;
        } else {
            return Double.NaN;
        }

        if (!isFinitePositive(risk)) {
            return Double.NaN;
        }

        double reward = risk * riskMultiple;

        if (!isFinitePositive(reward)) {
            return Double.NaN;
        }

        double target = direction == Signal.Direction.BUY
                ? entry + reward
                : entry - reward;

        if (!isFinitePositive(target)) {
            return Double.NaN;
        }

        if (direction == Signal.Direction.BUY && target <= entry) {
            return Double.NaN;
        }

        if (direction == Signal.Direction.SELL && target >= entry) {
            return Double.NaN;
        }

        return target;
    }

    private static boolean isFinitePositive(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value)
                && value > 0.0;
    }
}
