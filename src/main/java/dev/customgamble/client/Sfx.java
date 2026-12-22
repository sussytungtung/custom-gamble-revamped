
package dev.customgamble.client;
 
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
 
/**
 * Plays the mod's sound effects with Minecraft's own sounds, so nothing is bundled. This is the only file that
 * touches the sound API. A cue can be several sounds spread over a few ticks (20 ticks = 1 second).
 * Sounds play as UI sounds, so you hear them wherever you are, even in a menu.
 */
public final class Sfx {
    private record Shot(int at, Holder<SoundEvent> sound, float pitch, float volume) {}
 
    private final Settings settings;
    private final List<Shot> queue = new ArrayList<>();
    private int now;
 
    public Sfx(Settings settings) { this.settings = settings; }
 
    // Some sound constants are plain SoundEvents and some are Holders. SimpleSoundInstance.forUI wants a Holder,
    // so these two overloads turn either kind into one.
    private static Holder<SoundEvent> ev(SoundEvent e) { return Holder.direct(e); }
    private static Holder<SoundEvent> ev(Holder<SoundEvent> h) { return h; }
 
    private void add(int delay, Holder<SoundEvent> s, float pitch, float volume) { queue.add(new Shot(now + delay, s, pitch, volume)); }
 
    public void play(Hub.Cue cue) {
        switch (cue) {
            case RAFFLE_WIN -> {
                // A small fireworks show: launch, boom, sparkle, repeated a few times.
                add(0, ev(SoundEvents.FIREWORK_ROCKET_LAUNCH), 1.0f, 1.0f);
                add(8, ev(SoundEvents.FIREWORK_ROCKET_BLAST), 1.0f, 1.0f);
                add(10, ev(SoundEvents.FIREWORK_ROCKET_TWINKLE), 1.0f, 1.0f);
                add(15, ev(SoundEvents.FIREWORK_ROCKET_LAUNCH), 1.1f, 0.9f);
                add(23, ev(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST), 1.0f, 1.0f);
                add(26, ev(SoundEvents.FIREWORK_ROCKET_TWINKLE), 1.1f, 1.0f);
                add(32, ev(SoundEvents.FIREWORK_ROCKET_LAUNCH), 0.9f, 0.9f);
                add(40, ev(SoundEvents.FIREWORK_ROCKET_BLAST), 0.9f, 1.0f);
                add(43, ev(SoundEvents.FIREWORK_ROCKET_TWINKLE), 1.0f, 1.0f);
                add(48, ev(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST), 1.1f, 1.0f);
                add(51, ev(SoundEvents.FIREWORK_ROCKET_TWINKLE), 1.2f, 1.0f);
            }
            case AUCTION_SOLD -> add(0, ev(SoundEvents.ENDER_DRAGON_DEATH), 1.0f, 1.0f);
        }
        drain(); // anything due right now plays immediately
    }
 
    /** Call once per client tick. */
    public void tick() {
        now++;
        drain();
    }
 
    private void drain() {
        if (queue.isEmpty()) return;
        float master = settings.soundVolume / 100f;
        var it = queue.iterator();
        while (it.hasNext()) {
            Shot s = it.next();
            if (s.at() > now) continue;
            it.remove();
            if (master > 0f) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s.sound(), s.pitch(), s.volume() * master));
            }
        }
    }
}
