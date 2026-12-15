package com.enerico.horloge;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Le mixage du rêve. La musique est au centre : le bourdonnement et les battements la précèdent,
 * puis s'effacent sous elle. Les sons de l'étoile et des tintements viennent de leur direction dans
 * le vide (on les place autour de la vraie tête du joueur, qui regarde du même côté).
 */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class ReveSons {
    private static final SoundEvent HUM = event("star_hum");
    private static final SoundEvent BEAT = event("star_beat");
    private static final SoundEvent MUSIC = event("music_dream");
    private static final SoundEvent TWINKLE = event("twinkle");
    private static final SoundEvent MUFFLED = event("music_dream_muffled");

    private static final List<SoundInstance> playing = new ArrayList<>();
    private static double last = -1.0D;
    private static int nextTwinkle;

    private ReveSons() {}

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, name));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        Timeline timeline = ReveVide.timeline();
        if (!ReveVide.isShowing() || timeline == null) {
            silence(mc);
            return;
        }
        double age = ReveClient.dreamAge() / 20.0D;
        if (last >= 0.0D && Math.abs(age - last) > 1.0D) silence(mc);       // saut (passer, seek)
        double before = last < 0.0D ? age - 0.05D : last;
        last = age;
        mc.getMusicManager().stopPlaying();

        if (playing.stream().noneMatch(s -> s instanceof Hum) && age >= timeline.revealAt()
                && age < timeline.wakeAt()) {
            play(mc, new Hum());
        }
        // Les battements de cœur, pile sur ceux de l'étoile.
        for (double at : timeline.pulses()) {
            if (before < at && age >= at) play(mc, atStar(BEAT, 0.9F, 1.0F));
        }
        if (before < timeline.bloomAt() && age >= timeline.bloomAt()) {
            play(mc, atStar(BEAT, 1.0F, 0.85F));
        }
        if (before < timeline.musicAt() && age >= timeline.musicAt()) {
            play(mc, new Music(MUSIC, false));
            play(mc, new Music(MUFFLED, true));       // la même, étouffée : elle prendra le relais au réveil
        }

        twinkle(mc, timeline, age);
    }

    /** Un tintement quand on passe près d'une étoile ; de temps en temps seulement. */
    private static void twinkle(Minecraft mc, Timeline timeline, double age) {
        if (age < timeline.bloomAt() + 7.0D || age >= timeline.wakeAt() || --nextTwinkle > 0) return;
        RandomSource random = mc.level.random;
        Vec3 star = ReveLumieres.takeNearest();
        float moving = ReveVide.moving();
        if (star == null) return;
        nextTwinkle = (int) (40 + random.nextInt(50) + 70 * (1.0F - moving));
        Vec3 at = ReveVide.toWorld(star);
        play(mc, new SimpleSoundInstance(TWINKLE, SoundSource.MASTER, 0.09F + 0.07F * moving,
                0.85F + random.nextFloat() * 0.35F, SoundInstance.createUnseededRandom(), at.x, at.y, at.z));
    }

    private static SoundInstance atStar(SoundEvent sound, float volume, float pitch) {
        Vec3 at = ReveVide.toWorld(ReveVide.starCenter());
        return new SimpleSoundInstance(sound, SoundSource.MASTER, volume, pitch,
                SoundInstance.createUnseededRandom(), at.x, at.y, at.z);
    }

    private static void play(Minecraft mc, SoundInstance sound) {
        playing.removeIf(old -> !(old instanceof Hum || old instanceof Music) && !mc.getSoundManager().isActive(old));
        playing.add(sound);
        mc.getSoundManager().play(sound);
    }

    private static void silence(Minecraft mc) {
        last = -1.0D;
        if (playing.isEmpty()) return;
        playing.forEach(mc.getSoundManager()::stop);
        playing.clear();
    }

    /** Le bourdonnement de l'étoile : il monte jusqu'à l'éclosion, puis reste loin sous la musique. */
    private static final class Hum extends AbstractTickableSoundInstance {
        Hum() {
            super(HUM, SoundSource.MASTER, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.001F;
            tick();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Timeline timeline = ReveVide.timeline();
            double age = ReveClient.dreamAge() / 20.0D;
            if (ReveClient.dreamAge() < 0 || timeline == null) {
                stop();
                return;
            }
            float rise = (float) Mth.clamp((age - timeline.revealAt()) / (timeline.bloomAt() - timeline.revealAt()), 0.0D, 1.0D);
            float after = (float) Mth.clamp((age - timeline.bloomAt()) / 5.0D, 0.0D, 1.0D);
            float out = (float) Mth.clamp((age - timeline.wakeAt()) / 4.0D, 0.0D, 1.0D);
            float wanted = (0.08F + 0.62F * rise * rise) * (1.0F - 0.78F * after) * (1.0F - out);
            this.volume = Mth.lerp(0.25F, this.volume, Math.max(0.001F, wanted));
            this.pitch = 0.9F + 0.25F * rise * (1.0F - after) + 0.08F * after;
            Vec3 at = ReveVide.toWorld(ReveVide.starCenter());
            this.x = at.x;
            this.y = at.y;
            this.z = at.z;
        }
    }

    /** La musique, et sa jumelle étouffée. Au réveil : comme une boîte à musique qui s'épuise. */
    private static final class Music extends AbstractTickableSoundInstance {
        private final boolean muffled;

        Music(SoundEvent sound, boolean muffled) {
            super(sound, SoundSource.MASTER, SoundInstance.createUnseededRandom());
            this.muffled = muffled;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = muffled ? 0.001F : 0.9F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (ReveClient.dreamAge() < 0 || ReveVide.timeline() == null) {
                stop();
                return;
            }
            double since = ReveReveil.since(ReveClient.dreamAge() / 20.0D);
            float dull = ReveReveil.ramp(since, 0.0D, 3.0D);
            float out = ReveReveil.ramp(since, 6.0D, 10.0D);
            this.volume = 0.9F * (muffled ? dull : 1.0F - dull) * (1.0F - out);
            this.volume = Math.max(0.001F, this.volume);
            this.pitch = 1.0F - 0.42F * ReveReveil.ramp(since, 0.0D, 8.0D);
        }
    }
}
