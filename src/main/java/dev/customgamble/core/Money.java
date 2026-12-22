package dev.customgamble.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Amounts like 500K, 1.5M, $2B. */
public final class Money {
    private static final Pattern P = Pattern.compile("^\\s*\\$?\\s*([\\d,]*\\.?\\d+)\\s*([kmbtKMBT]?)\\s*$");

    private Money() {}

    /** Returns the amount, or null when the text is not an amount. */
    public static Long parse(String s) {
        if (s == null) return null;
        Matcher m = P.matcher(s);
        if (!m.matches()) return null;
        double mult = switch (m.group(2).toLowerCase(Locale.ROOT)) {
            case "k" -> 1e3;
            case "m" -> 1e6;
            case "b" -> 1e9;
            case "t" -> 1e12;
            default -> 1;
        };
        double v = Double.parseDouble(m.group(1).replace(",", "")) * mult;
        return Math.round(v);
    }

    public static String format(long n) {
        long a = Math.abs(n);
        String s;
        if (a >= 1_000_000_000L) s = trim(a / 1e9) + "B";
        else if (a >= 1_000_000L) s = trim(a / 1e6) + "M";
        else if (a >= 1_000L) s = trim(a / 1e3) + "K";
        else s = Long.toString(a);
        return (n < 0 ? "-" : "") + "$" + s;
    }

    /** Same as format without the dollar sign, for /pay commands. */
    public static String command(long n) {
        return format(n).replace("$", "");
    }

    private static String trim(double x) {
        double r = Math.round(x * 100) / 100.0;
        if (r == Math.floor(r)) return Long.toString((long) r);
        return Double.toString(r);
    }

    public static String clock(int sec) {
        sec = Math.max(0, sec);
        int h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }
}
