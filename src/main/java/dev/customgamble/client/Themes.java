package dev.customgamble.client;

/** Accent colours (ARGB). Index 0 to 5 are the colour themes, 6 to 9 are the seasons. */
public final class Themes {
    public record Theme(String name, int accent, int edge, int dim) {}

    public static final Theme[] ALL = {
        new Theme("Midnight", 0xFFF0B429, 0xFF505765, 0xFFA0A6B2),
        new Theme("Emerald", 0xFF3ECF8E, 0xFF476B5B, 0xFF9BB8AA),
        new Theme("Ruby", 0xFFFF6B6B, 0xFF6B4650, 0xFFC4A0A6),
        new Theme("Amethyst", 0xFFC58BFF, 0xFF5A4E80, 0xFFB3A6CC),
        new Theme("Ocean", 0xFF4CC9F0, 0xFF3D6882, 0xFF9CC3D6),
        new Theme("Paper", 0xFFD98A2B, 0xFF8F866F, 0xFFC9C2AE),
        new Theme("Spring", 0xFFFF8FB8, 0xFF5A8062, 0xFFB5CDB9),
        new Theme("Summer", 0xFFFFD84A, 0xFF418893, 0xFFA5CBD1),
        new Theme("Autumn", 0xFFFF8C2B, 0xFF84583A, 0xFFD2B49E),
        new Theme("Winter", 0xFF8FD3FF, 0xFF4F7A9E, 0xFFB5CDE0)
    };

    private Themes() {}

    public static int seasonIndexForMonth(int month) {
        if (month == 12 || month <= 2) return 9;
        if (month <= 5) return 6;
        if (month <= 8) return 7;
        return 8;
    }
}
