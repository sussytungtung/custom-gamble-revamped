package dev.customgamble.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads payment messages from game chat. The two patterns come from the config file, so they can be changed if
 * your server words them differently. Each pattern needs two groups: the player name and the amount.
 */
public final class PayParser {
    public record Payment(boolean toYou, String player, long amount) {}

    public static final String DEFAULT_IN = "^(\\w{3,16}) paid you \\$?([\\d.,]+[kKmMbBtT]?)";
    public static final String DEFAULT_OUT = "^You paid (\\w{3,16}) \\$?([\\d.,]+[kKmMbBtT]?)";

    private final Pattern in, out;

    public PayParser(String inRegex, String outRegex) {
        this.in = compile(inRegex, DEFAULT_IN);
        this.out = compile(outRegex, DEFAULT_OUT);
    }

    private static Pattern compile(String r, String fallback) {
        try { return Pattern.compile(r, Pattern.CASE_INSENSITIVE); }
        catch (RuntimeException e) { return Pattern.compile(fallback, Pattern.CASE_INSENSITIVE); }
    }

    /** Returns null when the line is not a payment. */
    public Payment parse(String line) {
        if (line == null) return null;
        String t = line.strip();
        Matcher m = in.matcher(t);
        if (m.find() && m.groupCount() >= 2) {
            Long a = Money.parse(m.group(2));
            if (a != null) return new Payment(true, m.group(1), a);
        }
        m = out.matcher(t);
        if (m.find() && m.groupCount() >= 2) {
            Long a = Money.parse(m.group(2));
            if (a != null) return new Payment(false, m.group(1), a);
        }
        return null;
    }
}
