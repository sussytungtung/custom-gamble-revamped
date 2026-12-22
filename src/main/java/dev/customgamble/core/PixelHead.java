package dev.customgamble.core;

import java.util.Locale;

/**
 * An 8x8 face drawn from a name. The same name always gives the same face. This is a stand-in for the real skin
 * face and needs no network or Minecraft classes.
 */
public final class PixelHead {
    private static final int[] SKIN = {0xF1C9A5, 0xE0AC82, 0xC68863, 0xA1664A, 0x7A4A34};
    private static final int[] HAIR = {0x2B1B10, 0x4A3020, 0x7A5230, 0xC9A24A, 0xD8D8D8, 0xB5482C, 0x1D1D27, 0x6B3FA0};
    private static final int[] PUPIL = {0x3B5BDB, 0x2F9E44, 0x5C3B1E, 0x3A3A4A};

    private PixelHead() {}

    public static int hash(String s) {
        int h = (int) 2166136261L;
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) { h ^= c; h *= 16777619; }
        return h;
    }

    private static int darken(int rgb, double f) {
        int r = (int) Math.round(((rgb >> 16) & 255) * f), g = (int) Math.round(((rgb >> 8) & 255) * f), b = (int) Math.round((rgb & 255) * f);
        return (r << 16) | (g << 8) | b;
    }

    /** 64 opaque ARGB pixels, row by row. */
    public static int[] pixels(String name) {
        long h = hash(name) & 0xFFFFFFFFL;
        int skin = SKIN[(int) (h % 5)], hair = HAIR[(int) ((h >>> 3) % 8)], pup = PUPIL[(int) ((h >>> 6) % 4)];
        boolean part = ((h >>> 9) & 3) == 0, sides = ((h >>> 11) & 1) == 1;
        int nose = darken(skin, .86);
        int[] g = new int[64];
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int col = skin;
                if (r == 0) col = hair;
                else if (r == 1) col = (part && (c == 3 || c == 4)) ? skin : hair;
                else if (r == 2) col = (sides && (c == 0 || c == 7)) ? hair : skin;
                else if (r == 3) { if (c == 1 || c == 6) col = 0xFFFFFF; else if (c == 2 || c == 5) col = pup; }
                else if (r == 4) { if (c == 3 || c == 4) col = nose; }
                else if (r == 6) { if (c >= 2 && c <= 5) col = 0x8A4B3A; }
                g[r * 8 + c] = 0xFF000000 | col;
            }
        }
        return g;
    }
}
