package com.enerico.horloge;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Déroulé de l'horloge côté serveur. Ce n'est pas une entité : elle avance même si personne
 * n'est à côté, et elle n'est jamais sauvegardée avec le monde.
 */
final class HorlogeEvenement {
    /** Timings (en ticks, 20 ticks = 1 s). */
    static final int TOTAL_BEATS = 6;              // 5 TAC + 1 TAHHH final
    static final int FIRST_BEAT_DELAY_TICKS = 20;
    static final int BEAT_INTERVAL_TICKS = 50;
    static final int TICKS_TO_TAHHH = FIRST_BEAT_DELAY_TICKS + (TOTAL_BEATS - 1) * BEAT_INTERVAL_TICKS;
    static final int DEPART_TICKS = 50;             // la condensation, jusqu'au « TK- »

    /** Portée sonore (en blocs). */
    static final float SOUND_RANGE = 256.0F;

    /** Rayon du cadran en blocs (environ 140 blocs de diamètre). */
    static final double RADIUS = 70.0D;
    private static final double HEIGHT_ABOVE_TOTEM = 80.0D;
    private static final double MIN_HEIGHT_ABOVE_TOTEM = 40.0D;
    private static final double MARGIN_ABOVE_TERRAIN = 20.0D;
    private static final double UNDER_CLOUDS_Y = 154.0D;
    private static final double DESCENT_HEIGHT = 60.0D;

    final ServerLevel level;
    private final double x;
    private final double z;
    private final double solY;
    private final double targetY;
    private final float yaw;

    private int age;
    private int beat;
    private int beatAge;
    private int departAge = -1;
    private int phase2Age = -1;
    /** Ceux qui vivent le rembobinage et n'ont pas passé la scène : ils rêveront. */
    private final Set<UUID> spectators = new HashSet<>();
    private final Timeline timeline = Timeline.load();

    HorlogeEvenement(ServerLevel level, BlockPos origin, float yaw) {
        this.level = level;
        this.x = origin.getX() + 0.5D;
        this.z = origin.getZ() + 0.5D;
        this.solY = origin.getY();
        this.yaw = yaw;
        this.targetY = targetHeight(level, origin);
        play(SoundEvents.LIGHTNING_BOLT_THUNDER, 10.0F, 0.6F);
        play(SoundEvents.BEACON_ACTIVATE, 8.0F, 0.5F);
    }

    /** Sous les nuages si possible, mais toujours au-dessus du relief qui se trouve sous le cadran. */
    private static double targetHeight(ServerLevel level, BlockPos origin) {
        if (level.dimensionType().hasCeiling()) return origin.getY() + 30.0D;

        double target = origin.getY() + HEIGHT_ABOVE_TOTEM;
        if (level.dimension() == Level.OVERWORLD) target = Math.min(target, UNDER_CLOUDS_Y);
        target = Math.max(target, origin.getY() + MIN_HEIGHT_ABOVE_TOTEM);

        int r = (int) RADIUS;
        for (int dx = -r; dx <= r; dx += 6) {
            for (int dz = -r; dz <= r; dz += 6) {
                if (dx * dx + dz * dz > r * r) continue;
                int bx = origin.getX() + dx;
                int bz = origin.getZ() + dz;
                if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
                target = Math.max(target, ground + MARGIN_ABOVE_TERRAIN);
            }
        }
        return target;
    }

    private double currentY() {
        double left = 1.0D - Math.min(1.0D, age / (double) TICKS_TO_TAHHH);
        return targetY + DESCENT_HEIGHT * left * left;
    }

    /** Avance d'un tick. Renvoie false quand l'horloge a disparu et que tout le monde est réveillé. */
    boolean tick() {
        age++;
        beatAge++;
        if (departAge >= 0) {
            departAge++;
        } else if (phase2Age >= 0) {
            if (++phase2Age >= ticks(timeline.duration())) finPhase2();
        } else if (beat < TOTAL_BEATS) {
            if (age >= FIRST_BEAT_DELAY_TICKS + beat * BEAT_INTERVAL_TICKS) frapper();
        } else if (beatAge >= ticks(timeline.delayAfterTahhh())) {
            allerA(0.0D);
        }

        if (phase2Age >= 0 && departAge < 0 && phase2Age % 20 == 0) envoyerTimeline();

        boolean clockVisible = departAge <= DEPART_TICKS;
        // Au dernier tick on n'envoie plus rien : le client efface l'horloge tout seul.
        if (clockVisible) {
            PacketDistributor.sendToPlayersInDimension(level,
                    new HorlogePayload(x, currentY(), z, solY, yaw, age, beat, beatAge, departAge, phase2Age));
        }
        Reve.tick(level.getServer(), ticks(timeline.dreamDuration()));
        return clockVisible || !Reve.isEmpty();
    }

    /** Saute au prochain coup (/horloge skip). */
    void skipToNext() {
        if (Reve.hasSleepers()) Reve.avancerTous(ticks(timeline.wakeAt()));
        if (departAge >= 0) return;
        if (phase2Age >= 0) {
            finPhase2();
        } else if (beat >= TOTAL_BEATS) {
            allerA(0.0D);
        } else {
            age = FIRST_BEAT_DELAY_TICKS + beat * BEAT_INTERVAL_TICKS;
            frapper();
        }
    }

    /** Commandes de test : se place directement à l'instant voulu du rembobinage. */
    void allerA(double seconds) {
        Reve.annuler(level.getServer());
        if (phase2Age < 0 || departAge >= 0) {
            spectators.clear();
            nearbyPlayers().forEach(player -> spectators.add(player.getUUID()));
        }
        if (beat < TOTAL_BEATS) {
            beat = TOTAL_BEATS;
            beatAge = 100;          // le TAHHH est déjà passé
            age = TICKS_TO_TAHHH;
        }
        departAge = -1;
        phase2Age = Math.min(ticks(seconds), ticks(timeline.duration()) - 1);
        envoyerTimeline();
    }

    /** Fin du rembobinage : les spectateurs s'endorment. */
    private void finPhase2() {
        departAge = 0;
        level.players().stream().filter(player -> spectators.contains(player.getUUID())).forEach(Reve::commencer);
    }

    /** Commandes de test : phase 3 directement, à l'instant voulu. */
    void rever(double seconds) {
        if (seconds <= 0.0D || !Reve.hasSleepers()) {
            // On (re)part de l'implosion : l'horloge revient à midi, au sommet du rembobinage.
            Reve.annuler(level.getServer());
            beat = TOTAL_BEATS;
            beatAge = 100;
            age = TICKS_TO_TAHHH;
            phase2Age = ticks(timeline.duration()) - 1;
            departAge = Math.min(ticks(seconds), DEPART_TICKS + 1);
            envoyerTimeline();
            nearbyPlayers().forEach(Reve::commencer);
        }
        Reve.placer(Math.min(ticks(seconds), ticks(timeline.dreamDuration()) - 1));
    }

    void passer(ServerPlayer player) {
        spectators.remove(player.getUUID());
        Reve.avancer(player.getUUID(), ticks(timeline.wakeAt()));
    }

    double wakeAt() {
        return timeline.wakeAt();
    }

    private java.util.List<ServerPlayer> nearbyPlayers() {
        return level.players().stream()
                .filter(player -> Math.hypot(player.getX() - x, player.getZ() - z) <= timeline.radius())
                .toList();
    }

    private void envoyerTimeline() {
        PacketDistributor.sendToPlayersInDimension(level, new TimelinePayload(timeline.json()));
    }

    private static int ticks(double seconds) {
        return (int) Math.round(seconds * 20.0D);
    }

    private void frapper() {
        beat++;
        beatAge = 0;
        if (beat >= TOTAL_BEATS) {
            play(ModSounds.TAHHH.get(), 1.0F, 1.0F);
            play(SoundEvents.LIGHTNING_BOLT_THUNDER, 12.0F, 0.5F);
        } else {
            play(ModSounds.TAC.get(), 1.0F, 1.0F);
        }
    }

    private void play(SoundEvent sound, float volume, float pitch) {
        level.playSound(null, x, currentY(), z, sound, SoundSource.MASTER, volume, pitch);
    }
}
