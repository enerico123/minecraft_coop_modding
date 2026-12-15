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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/** Mixage du rembobinage : ambiances dont le volume suit la timeline, tics qui accélèrent, effets ponctuels. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeSons {
    private static final SoundEvent REWIND = event("rewind");
    private static final SoundEvent RISER = event("riser");
    private static final SoundEvent SWELL = event("swell");      // nappe qui monte sous la montée finale
    private static final SoundEvent THUNDER = event("thunder");
    private static final double SWELL_BEFORE_RISER = 4.5D;
    private static final List<SoundInstance> effects = new ArrayList<>();   // à couper si la scène s'arrête
    private static final String[] LOOPS = {"wind", "rain", "birds", "drone"};

    private static double lastTime = -1.0D;

    private HorlogeSons() {}

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, name));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        double t = HorlogeClient.rewindTime(0.0F);
        HorlogePayload state = HorlogeClient.state();
        if (t < 0.0D || state.departAge() >= HorlogeEvenement.DEPART_TICKS) {
            effects.forEach(mc.getSoundManager()::stop);
            effects.clear();
            lastTime = -1.0D;
            return;
        }
        Timeline timeline = HorlogeClient.timeline();

        if (lastTime < 0.0D) {
            mc.getMusicManager().stopPlaying();
            for (String name : LOOPS) mc.getSoundManager().queueTickingSound(new Loop(name));
        }
        if (crossed(0.05D, t)) play(REWIND, state, 1.0F, 1.0F);
        if (crossed(timeline.riserStart() - SWELL_BEFORE_RISER, t)) {
            start(SimpleSoundInstance.forUI(SWELL, 1.0F, 0.6F));
        }
        if (crossed(timeline.riserStart(), t)) start(SimpleSoundInstance.forUI(RISER, 1.0F, 1.0F));

        // Tics à l'envers : de plus en plus rapprochés et aigus, puis ils se fondent dans le bourdonnement.
        if (lastTime >= 0.0D
                && (long) timeline.total("tics_par_seconde", t) > (long) timeline.total("tics_par_seconde", lastTime)) {
            effects.removeIf(sound -> !mc.getSoundManager().isActive(sound));
            play(ModSounds.TAC.get(), state, (float) timeline.value("volume_tics", t),
                    (float) timeline.value("hauteur_tics", t));
        }
        // Condensation : les tics deviennent une mitraillette, de plus en plus forte et aiguë.
        if (state.departAge() >= 0) {
            float c = HorlogeCiel.implosion(0.0F);
            effects.removeIf(sound -> !mc.getSoundManager().isActive(sound));
            play(ModSounds.TAC.get(), state, 0.35F + 0.6F * c, 1.5F + 0.5F * c);
        }
        lastTime = t;
    }

    /** Tonnerre à l'endroit où l'éclair tombe (les trois enregistrements au hasard). */
    static void thunder(double x, double y, double z) {
        start(new SimpleSoundInstance(THUNDER, SoundSource.MASTER, 1.0F, 1.0F,
                SoundInstance.createUnseededRandom(), x, y, z));
    }

    private static void start(SoundInstance sound) {
        effects.add(sound);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    /** Pendant le rembobinage, le tonnerre de Minecraft est remplacé par le nôtre. */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (event.getSound() == null || HorlogeClient.rewindTime(0.0F) < 0.0D) return;
        ResourceLocation id = event.getSound().getLocation();
        if (id.getPath().startsWith("entity.lightning_bolt.")) event.setSound(null);
    }

    /** Vrai si l'instant « mark » vient d'être dépassé (un saut avec /horloge seek ne rejoue pas tout). */
    private static boolean crossed(double mark, double t) {
        return t >= mark && lastTime < mark && t - mark < 0.5D;
    }

    /** Son qui vient de l'horloge. */
    private static void play(SoundEvent sound, HorlogePayload state, float volume, float pitch) {
        if (volume <= 0.0F) return;
        start(new SimpleSoundInstance(sound, SoundSource.MASTER,
                volume, pitch, SoundInstance.createUnseededRandom(), state.x(), state.y(), state.z()));
    }

    /** Ambiance en boucle, autour du joueur, pilotée par la courbe « son_<nom> ». */
    private static final class Loop extends AbstractTickableSoundInstance {
        private final String name;

        Loop(String name) {
            super(event(name), SoundSource.MASTER, SoundInstance.createUnseededRandom());
            this.name = name;
            this.looping = true;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.001F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            double t = HorlogeClient.rewindTime(0.0F);
            if (t < 0.0D || HorlogeClient.state().departAge() >= HorlogeEvenement.DEPART_TICKS) {
                stop();
                return;
            }
            Timeline timeline = HorlogeClient.timeline();
            float target = (float) timeline.value("son_" + name, t);
            if (name.equals("birds")) {
                // Les oiseaux ne chantent que pendant les passages de jour.
                long day = Math.floorMod(Minecraft.getInstance().level.getDayTime()
                        - Math.round(timeline.total("jours_par_seconde", t) * 24000.0D), 24000L);
                if (day > 12500L) target = 0.0F;
            }
            float c = HorlogeCiel.implosion(0.0F);       // pendant la condensation, tout monte dans l'aigu
            this.volume = Mth.lerp(0.2F, this.volume, Math.min(1.0F, target * (1.0F + 0.5F * c)));
            float base = name.equals("wind") ? 1.0F + 0.35F * (float) timeline.value("neige", t) : 1.0F;
            this.pitch = base * (1.0F + 0.9F * c);
        }
    }
}
