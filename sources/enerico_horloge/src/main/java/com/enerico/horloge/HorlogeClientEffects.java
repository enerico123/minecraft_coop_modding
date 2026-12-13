package com.enerico.horloge;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import org.joml.Vector3f;

/** Tremblement de camera doux et poussiere a chaque coup de l'horloge (client uniquement). */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeClientEffects {
    private static final double FULL_SHAKE_HORIZ_RANGE = 60.0D;
    private static final double MAX_SHAKE_HORIZ_RANGE = 160.0D;

    private static final float TAC_SHAKE_DEG = 0.55F;
    private static final float TAHHH_SHAKE_DEG = 1.25F;
    private static final int TAC_SHAKE_TICKS = 8;
    private static final int TAHHH_SHAKE_TICKS = 18;

    private static final DustParticleOptions CLOCK_DUST =
            new DustParticleOptions(new Vector3f(0.78F, 0.74F, 0.66F), 1.6F);

    private static int lastEntityId = -1;
    private static int lastBeat;
    private static int shakeTicksLeft;
    private static int prevShakeTicks;
    private static int shakeDuration = TAC_SHAKE_TICKS;
    private static float shakeStrength;
    private static float shakePhase;

    private HorlogeClientEffects() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        prevShakeTicks = shakeTicksLeft;
        if (shakeTicksLeft > 0) {
            shakeTicksLeft--;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null) {
            lastEntityId = -1;
            lastBeat = 0;
            return;
        }

        List<HorlogeEntity> clocks = level.getEntitiesOfClass(
                HorlogeEntity.class, player.getBoundingBox().inflate(256.0D));
        if (clocks.isEmpty()) return;

        HorlogeEntity clock = clocks.getFirst();
        int beat = clock.beatIndex();
        if (beat <= 0) return;

        if (clock.getId() != lastEntityId || beat != lastBeat) {
            lastEntityId = clock.getId();
            lastBeat = beat;
            boolean isFinal = (beat >= HorlogeEntity.TOTAL_BEATS);
            triggerShake(clock, player, isFinal);
            spawnDust(level, clock, player, isFinal);
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (shakeTicksLeft <= 0 && prevShakeTicks <= 0) return;

        float partialTick = (float) event.getPartialTick();
        float remaining = Mth.lerp(partialTick, (float) prevShakeTicks, (float) shakeTicksLeft);
        if (remaining <= 0.0F || shakeDuration <= 0) return;

        float norm = Mth.clamp(remaining / shakeDuration, 0.0F, 1.0F);
        float envelope = norm * norm * shakeStrength;
        float t = (shakeDuration - remaining) * 2.2F + shakePhase;

        event.setPitch(event.getPitch() + Mth.sin(t) * envelope);
        event.setYaw(event.getYaw() + Mth.cos(t * 1.3F) * envelope * 0.65F);
        event.setRoll(event.getRoll() + Mth.sin(t * 0.9F + 1.0F) * envelope * 0.85F);
    }

    private static void triggerShake(HorlogeEntity clock, Player player, boolean isFinal) {
        double horizDist = Math.hypot(player.getX() - clock.getX(), player.getZ() - clock.getZ());
        if (horizDist >= MAX_SHAKE_HORIZ_RANGE) return;

        float falloff = 1.0F;
        if (horizDist > FULL_SHAKE_HORIZ_RANGE) {
            falloff = (float) (1.0D - (horizDist - FULL_SHAKE_HORIZ_RANGE)
                    / (MAX_SHAKE_HORIZ_RANGE - FULL_SHAKE_HORIZ_RANGE));
        }

        shakeDuration = isFinal ? TAHHH_SHAKE_TICKS : TAC_SHAKE_TICKS;
        shakeTicksLeft = shakeDuration;
        prevShakeTicks = shakeDuration;
        shakeStrength = (isFinal ? TAHHH_SHAKE_DEG : TAC_SHAKE_DEG) * falloff;
        shakePhase = player.getRandom().nextFloat() * Mth.TWO_PI;
    }

    private static void spawnDust(ClientLevel level, HorlogeEntity clock, Player player, boolean isFinal) {
        RandomSource random = level.random;
        int clockCount = isFinal ? 36 : 20;
        for (int i = 0; i < clockCount; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double radius = 15.0D + random.nextDouble() * 45.0D;
            double px = clock.getX() + Math.cos(angle) * radius;
            double pz = clock.getZ() + Math.sin(angle) * radius;
            double py = clock.getY() - 5.0D - random.nextDouble() * 4.0D;
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    px, py, pz, 0.0D, -0.08D, 0.0D);
        }

        double horizDist = Math.hypot(player.getX() - clock.getX(), player.getZ() - clock.getZ());
        if (horizDist < MAX_SHAKE_HORIZ_RANGE) {
            int groundCount = isFinal ? 22 : 10;
            for (int i = 0; i < groundCount; i++) {
                double px = player.getX() + (random.nextDouble() - 0.5D) * 14.0D;
                double py = player.getY() + 0.1D + random.nextDouble() * 1.2D;
                double pz = player.getZ() + (random.nextDouble() - 0.5D) * 14.0D;
                level.addParticle(i % 2 == 0 ? CLOCK_DUST : ParticleTypes.WHITE_ASH, false,
                        px, py, pz, 0.0D, 0.02D, 0.0D);
            }
        }
    }
}
