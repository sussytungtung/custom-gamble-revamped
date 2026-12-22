package dev.customgamble.core;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** Deck and hand maths. No Minecraft code in here. */
public final class Hands {
    public record Value(int total, boolean soft) {}

    private Hands() {}

    public static List<Card> freshDeck(RandomGenerator rng) {
        List<Card> d = new ArrayList<>(52);
        for (Card.Suit s : Card.Suit.values()) for (Card.Rank r : Card.Rank.values()) d.add(new Card(r, s));
        for (int i = d.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            Card t = d.get(i); d.set(i, d.get(j)); d.set(j, t);
        }
        return d;
    }

    public static Value value(List<Card> cards) {
        int t = 0, aces = 0;
        for (Card c : cards) {
            t += c.rank().value;
            if (c.rank() == Card.Rank.ACE) aces++;
        }
        while (t > 21 && aces > 0) { t -= 10; aces--; }
        return new Value(t, aces > 0);
    }

    public static boolean isBlackjack(List<Card> cards) {
        return cards.size() == 2 && value(cards).total() == 21;
    }

    public static boolean dealerShouldHit(List<Card> cards, boolean hitSoft17) {
        Value v = value(cards);
        if (v.total() < 17) return true;
        return v.total() == 17 && v.soft() && hitSoft17;
    }
}
