package ru.javaroot.smpshop.plat;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class NumFmt {
    private static final DecimalFormat FULL = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
    private static final DecimalFormat COMPACT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private NumFmt() {
    }

    public static String full(double value) {
        if (!Double.isFinite(value)) {
            return "0";
        }
        double clean = Math.abs(value) < 0.005 ? 0.0 : value;
        synchronized (FULL) {
            return FULL.format(clean);
        }
    }

    public static String compact(double value) {
        if (!Double.isFinite(value)) {
            return "0";
        }
        double abs = Math.abs(value);
        if (abs < 1000.0) {
            return full(value);
        }
        String suffix;
        double scaled;
        if (abs >= 1_000_000_000.0) {
            scaled = value / 1_000_000_000.0;
            suffix = "B";
        } else if (abs >= 1_000_000.0) {
            scaled = value / 1_000_000.0;
            suffix = "M";
        } else {
            scaled = value / 1_000.0;
            suffix = "k";
        }
        synchronized (COMPACT) {
            return COMPACT.format(scaled) + suffix;
        }
    }
}
