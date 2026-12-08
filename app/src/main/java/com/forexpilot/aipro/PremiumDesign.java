
package com.forexpilot.aipro;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

public final class PremiumDesign {

    private PremiumDesign() {}

    // Main background
    public static final int BACKGROUND = Color.rgb(3, 10, 23);
    public static final int SURFACE = Color.rgb(7, 17, 35);
    public static final int CARD = Color.rgb(12, 27, 49);
    public static final int CARD_BORDER = Color.rgb(39, 67, 108);

    // Gold brand colours
    public static final int GOLD = Color.rgb(244, 183, 48);
    public static final int GOLD_LIGHT = Color.rgb(255, 220, 91);
    public static final int GOLD_DARK = Color.rgb(155, 101, 17);

    // Blue highlights
    public static final int BLUE = Color.rgb(0, 153, 255);
    public static final int BLUE_LIGHT = Color.rgb(39, 190, 255);
    public static final int BLUE_DARK = Color.rgb(8, 49, 112);

    // Trading colours
    public static final int BUY = Color.rgb(0, 224, 145);
    public static final int SELL = Color.rgb(255, 65, 91);
    public static final int WAIT = GOLD;

    // Text
    public static final int TEXT_PRIMARY = Color.rgb(244, 248, 255);
    public static final int TEXT_SECONDARY = Color.rgb(174, 192, 218);
    public static final int TEXT_MUTED = Color.rgb(116, 139, 171);

    // Inputs and dividers
    public static final int INPUT = Color.rgb(6, 17, 34);
    public static final int DIVIDER = Color.rgb(31, 54, 86);

    public static GradientDrawable cardBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(CARD);
        drawable.setCornerRadius(18f);
        drawable.setStroke(1, CARD_BORDER);
        return drawable;
    }

    public static GradientDrawable highlightedCardBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(13, 35, 66),
                        Color.rgb(7, 19, 39)
                }
        );
        drawable.setCornerRadius(18f);
        drawable.setStroke(1, BLUE_DARK);
        return drawable;
    }

    public static GradientDrawable goldCardBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(48, 37, 19),
                        Color.rgb(12, 25, 44)
                }
        );
        drawable.setCornerRadius(17f);
        drawable.setStroke(1, GOLD_DARK);
        return drawable;
    }

    public static GradientDrawable primaryButtonBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{BLUE_DARK, BLUE}
        );
        drawable.setCornerRadius(14f);
        return drawable;
    }

    public static GradientDrawable goldButtonBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                        GOLD_LIGHT,
                        GOLD,
                        GOLD_DARK
                }
        );
        drawable.setCornerRadius(14f);
        drawable.setStroke(1, GOLD_LIGHT);
        return drawable;
    }

    public static GradientDrawable buyBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                        Color.rgb(0, 190, 120),
                        BUY
                }
        );
        drawable.setCornerRadius(22f);
        return drawable;
    }

    public static GradientDrawable sellBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                        Color.rgb(190, 35, 64),
                        SELL
                }
        );
        drawable.setCornerRadius(22f);
        return drawable;
    }

    public static GradientDrawable inputBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(INPUT);
        drawable.setCornerRadius(12f);
        drawable.setStroke(1, CARD_BORDER);
        return drawable;
    }

    public static GradientDrawable activeNavigationBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(8, 63, 130),
                        Color.rgb(5, 31, 73)
                }
        );
        drawable.setCornerRadius(13f);
        drawable.setStroke(1, BLUE);
        return drawable;
    }

    public static GradientDrawable inactiveNavigationBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(Color.TRANSPARENT);
        drawable.setCornerRadius(13f);
        return drawable;
    }
}
