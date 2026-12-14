package com.enerico.horloge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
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
    private static double lastTime = -1.0D;
    private static int boltId = -1000;
    private static final BlockParticleOption LEAVES =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState());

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
        float sucked = implosion(partial);
        offset -= Math.round(6.25D * sucked * DAY);      // les jours continuent de défiler (2,5 par seconde)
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
        if (sucked > 0.0F) {                     // l'orage redouble, et la pluie part avec le reste à la fin
            rain = Mth.lerp(sucked, rain, 1.0F) * (1.0F - sucked * sucked * sucked * sucked);
            thunder = Math.min(1.0F, thunder + sucked);
        }
        level.rainLevel = level.oRainLevel = rain;
        level.thunderLevel = level.oThunderLevel = thunder;
    }

    /** Avancement de la condensation : 0 à la fin du rembobinage, 1 au « TK- ». */
    static float implosion(float partial) {
        HorlogePayload state = HorlogeClient.state();
        if (state == null || state.departAge() < 0) return 0.0F;
        return Mth.clamp((state.departAge() + partial) / HorlogeEvenement.DEPART_TICKS, 0.0F, 1.0F);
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

    /**
     * Eclair visible seulement par ce joueur, sans feu ni dégâts. Son identifiant négatif évite
     * de remplacer une vraie entité envoyée par le serveur.
     */
    private static void strike(ClientLevel level, Player player) {
        RandomSource random = level.random;
        // Plutôt devant le joueur, pour qu'il le voie.
        double angle = (Minecraft.getInstance().gameRenderer.getMainCamera().getYRot()
                + (random.nextDouble() - 0.5D) * 100.0D) * Mth.DEG_TO_RAD;
        double distance = 20.0D + random.nextDouble() * 35.0D;
        int x = Mth.floor(player.getX() - Math.sin(angle) * distance);
        int z = Mth.floor(player.getZ() + Math.cos(angle) * distance);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.setId(boltId--);
        bolt.moveTo(x + 0.5D, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5D);
        bolt.setVisualOnly(true);
        level.addEntity(bolt);
        HorlogeSons.thunder(bolt.getX(), bolt.getY(), bolt.getZ());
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
        if (mc.isPaused()) return;
        if (player == null || mc.level == null || t < 0.0D) {
            lastTime = -1.0D;
            return;
        }
        for (double strike : HorlogeClient.timeline().lightning()) {
            if (lastTime >= 0.0D && lastTime < strike && t >= strike && t - strike < 0.5D) strike(mc.level, player);
        }
        lastTime = t;
        int end = HorlogeClient.state().departAge();
        if (end >= HorlogeEvenement.DEPART_TICKS) return;
        if (end >= 0 && end % 7 == 0) strike(mc.level, player);      // les éclairs s'accélèrent

        double strength = HorlogeClient.timeline().value("neige", t) * (1.0F - HorlogeClient.returnToNormal(0.0F));
        RandomSource random = mc.level.random;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < (int) (90 * strength); i++) {
            mc.level.addParticle(ParticleTypes.SNOWFLAKE,
                    eye.x + (random.nextDouble() - 0.6D) * 30.0D,
                    eye.y + (random.nextDouble() - 0.3D) * 12.0D,
                    eye.z + (random.nextDouble() - 0.55D) * 30.0D,
                    0.25D + random.nextDouble() * 0.25D, -0.08D, 0.08D);
        }

        // Feuilles et poussière emportées par le vent.
        double wind = HorlogeClient.timeline().value("son_wind", t) * (1.0F - HorlogeClient.returnToNormal(0.0F));
        for (int i = 0; i < (int) (14 * wind); i++) {
            mc.level.addParticle(i % 2 == 0 ? LEAVES : ParticleTypes.WHITE_ASH,
                    player.getX() - 8.0D + (random.nextDouble() - 0.5D) * 20.0D,
                    player.getY() + random.nextDouble() * 5.0D,
                    player.getZ() + (random.nextDouble() - 0.5D) * 24.0D,
                    6.0D * wind, 1.0D, 1.5D * wind);
        }
    }
}
