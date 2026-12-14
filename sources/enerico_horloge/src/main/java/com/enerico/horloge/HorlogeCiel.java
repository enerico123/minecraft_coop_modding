package com.enerico.horloge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Ciel et météo du rembobinage, uniquement à l'écran du spectateur.
 * La fausse heure est posée juste avant de dessiner l'image et retirée juste après : la vraie heure
 * envoyée par le serveur n'est jamais écrasée, et il n'y a rien à « réparer » à la fin.
 */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeCiel {
    private static final long DAY = 24000L;
    private static final long KEEP_POSITIVE = DAY * 8 * 10000;   // 8 jours = un cycle de lune

    private static ClientLevel faked;     // monde modifié pour l'image en cours, sinon null
    private static long realTime;
    private static float realRain, realOldRain, realThunder, realOldThunder;

    private HorlogeCiel() {}

    @SubscribeEvent
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        ClientLevel level = Minecraft.getInstance().level;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double t = HorlogeClient.rewindTime(partial);
        if (level == null || t < 0.0D) return;
        Timeline timeline = HorlogeClient.timeline();
        float back = HorlogeClient.returnToNormal(partial);

        faked = level;
        realTime = level.getLevelData().getDayTime();
        realRain = level.rainLevel;
        realOldRain = level.oRainLevel;
        realThunder = level.thunderLevel;
        realOldThunder = level.oThunderLevel;

        long offset = -Math.round(timeline.total("jours_par_seconde", t) * DAY);
        if (back > 0.0F) {
            // On rejoint la vraie heure par le chemin le plus court sur le cadran du jour.
            long shortest = Math.floorMod(offset + DAY / 2, DAY) - DAY / 2;
            offset = Math.round(shortest * (double) (1.0F - back));
        }
        level.getLevelData().setDayTime(realTime + offset + KEEP_POSITIVE);

        // La météo part de la vraie et y revient.
        float in = (float) Mth.clamp((t - timeline.tremble()) / 3.0D, 0.0D, 1.0D) * (1.0F - back);
        float rain = Mth.lerp(in, realRain, (float) timeline.value("pluie", t));
        float thunder = Mth.lerp(in, realThunder, (float) timeline.value("orage", t));
        level.rainLevel = level.oRainLevel = rain;
        level.thunderLevel = level.oThunderLevel = thunder;
    }

    @SubscribeEvent
    public static void afterFrame(RenderFrameEvent.Post event) {
        if (faked == null) return;
        faked.getLevelData().setDayTime(realTime);
        faked.rainLevel = realRain;
        faked.oRainLevel = realOldRain;
        faked.thunderLevel = realThunder;
        faked.oThunderLevel = realOldThunder;
        faked = null;
    }

    /** Horizon violet qui monte avec la tension. */
    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float partial = (float) event.getPartialTick();
        double t = HorlogeClient.rewindTime(partial);
        if (t < 0.0D) return;
        Timeline timeline = HorlogeClient.timeline();
        float amount = (float) timeline.value("teinte", t) * (1.0F - HorlogeClient.returnToNormal(partial));
        int color = timeline.tint();
        event.setRed(Mth.lerp(amount, event.getRed(), (color >> 16 & 255) / 255.0F));
        event.setGreen(Mth.lerp(amount, event.getGreen(), (color >> 8 & 255) / 255.0F));
        event.setBlue(Mth.lerp(amount, event.getBlue(), (color & 255) / 255.0F));
    }

    /** Neige poussée par le vent (de vrais flocons : la neige de Minecraft dépend du biome). */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        double t = HorlogeClient.rewindTime(0.0F);
        if (mc.isPaused() || player == null || mc.level == null || t < 0.0D) return;

        double strength = HorlogeClient.timeline().value("neige", t) * (1.0F - HorlogeClient.returnToNormal(0.0F));
        RandomSource random = mc.level.random;
        for (int i = 0; i < (int) (90 * strength); i++) {
            mc.level.addParticle(ParticleTypes.SNOWFLAKE,
                    player.getX() + (random.nextDouble() - 0.6D) * 30.0D,
                    player.getY() + random.nextDouble() * 12.0D,
                    player.getZ() + (random.nextDouble() - 0.55D) * 30.0D,
                    0.25D + random.nextDouble() * 0.25D, -0.08D, 0.08D);
        }
    }
}
