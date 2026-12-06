package utils;

/**
 * Shared currency, discount rates, rounding, and money formatting used across
 * all kiosk and admin screens.
 */
public final class Pricing {

    public static final String PESO = "\u20B1";
    public static final double STUDENT_DISCOUNT = 0.10;
    public static final double SENIOR_DISCOUNT = 0.20;

    private Pricing() {}

    public static double roundCents(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public static String money(double amount) {
        double rounded = roundCents(amount);
        if (rounded < 0) {
            return String.format("-%s%.2f", PESO, -rounded);
        }
        return String.format("%s%.2f", PESO, rounded == 0 ? 0.0 : rounded);
    }
}
