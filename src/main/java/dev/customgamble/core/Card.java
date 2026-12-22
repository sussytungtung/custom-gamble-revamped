package dev.customgamble.core;

public record Card(Rank rank, Suit suit) {
    public enum Suit {
        SPADES(false), HEARTS(true), DIAMONDS(true), CLUBS(false);
        public final boolean red;
        Suit(boolean red) { this.red = red; }
    }

    public enum Rank {
        ACE("A", 11), TWO("2", 2), THREE("3", 3), FOUR("4", 4), FIVE("5", 5), SIX("6", 6), SEVEN("7", 7),
        EIGHT("8", 8), NINE("9", 9), TEN("10", 10), JACK("J", 10), QUEEN("Q", 10), KING("K", 10);
        public final String label;
        public final int value;
        Rank(String label, int value) { this.label = label; this.value = value; }
    }

    public String label() { return rank.label; }

    @Override public String toString() { return rank.label + suit.name().charAt(0); }
}
