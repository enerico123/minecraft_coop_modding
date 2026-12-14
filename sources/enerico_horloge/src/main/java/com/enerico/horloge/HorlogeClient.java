package com.enerico.horloge;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import org.joml.Vector3f;

/** Côté joueur : garde l'état reçu, dessine l'horloge, secoue la caméra, fait la poussière. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeClient {
    private static final double FULL_SHAKE_RANGE = 60.0D;
    private static final double MAX_SHAKE_RANGE = 160.0D;
    private static final int TAC_SHAKE_TICKS = 9;
    private static final int TAHHH_SHAKE_TICKS = 24;
    private static final int FLASH_TICKS = 14;
    private static final DustParticleOptions CLOCK_DUST =
            new DustParticleOptions(new Vector3f(0.78F, 0.74F, 0.66F), 1.8F);

    private static ClientLevel level;          // monde dans lequel l'état a été reçu
    private static HorlogePayload state;
    private static HorlogePayload previous;
    private static int silentTicks;

    private static int shakeLeft;
    private static int shakeDuration = TAC_SHAKE_TICKS;
    private static float shakeStrength;
    private static int flashLeft;

    private HorlogeClient() {}

    static void recevoir(HorlogePayload payload) {
        ClientLevel current = Minecraft.getInstance().level;
        boolean sameWorld = state != null && level == current;
        level = current;
        previous = sameWorld ? state : payload;
        state = payload;
        silentTicks = 0;
        if (sameWorld && payload.beat() > previous.beat()) coup(payload);
    }

    private static void coup(HorlogePayload p) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        double distance = Math.hypot(player.getX() - p.x(), player.getZ() - p.z());
        if (distance >= MAX_SHAKE_RANGE) return;

        boolean isFinal = p.beat() >= HorlogeEvenement.TOTAL_BEATS;
        float falloff = (float) Mth.clamp((MAX_SHAKE_RANGE - distance)
                / (MAX_SHAKE_RANGE - FULL_SHAKE_RANGE), 0.0D, 1.0D);
        shakeDuration = isFinal ? TAHHH_SHAKE_TICKS : TAC_SHAKE_TICKS;
        shakeLeft = shakeDuration;
        shakeStrength = (isFinal ? 2.2F : 0.7F) * falloff;
        if (isFinal) flashLeft = FLASH_TICKS;
        poussiere(player, p, isFinal);
    }

    private static void poussiere(Player player, HorlogePayload p, boolean isFinal) {
        RandomSource random = level.random;
        for (int i = 0; i < (isFinal ? 90 : 36); i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double radius = 15.0D + random.nextDouble() * 55.0D;
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    p.x() + Math.cos(angle) * radius, p.y() - 5.0D - random.nextDouble() * 4.0D,
                    p.z() + Math.sin(angle) * radius, 0.0D, -0.08D, 0.0D);
        }
        for (int i = 0; i < (isFinal ? 40 : 12); i++) {
            level.addParticle(i % 2 == 0 ? CLOCK_DUST : ParticleTypes.WHITE_ASH,
                    player.getX() + (random.nextDouble() - 0.5D) * 14.0D,
                    player.getY() + 0.1D + random.nextDouble() * 1.2D,
                    player.getZ() + (random.nextDouble() - 0.5D) * 14.0D, 0.0D, 0.02D, 0.0D);
        }
    }

    private static void oublier() {
        state = null;
        previous = null;
        level = null;
        shakeLeft = 0;
        flashLeft = 0;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (shakeLeft > 0) shakeLeft--;
        if (flashLeft > 0) flashLeft--;
        // Plus de nouvelles (horloge partie, ou changement de dimension) : on l'efface.
        if (state != null && (mc.level != level || ++silentTicks > 10)) oublier();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        oublier();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (state == null || mc.level != level) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();

        double x = state.x() - camera.x;
        double y = Mth.lerp(partial, previous.y(), state.y()) - camera.y;
        double z = state.z() - camera.z;
        // Trop loin pour être dessinée ? On la rapproche de la caméra en la réduisant d'autant :
        // à l'écran c'est identique, et elle échappe au brouillard.
        double reach = mc.options.getEffectiveRenderDistance() * 16.0D * 0.9D;
        float k = (float) Math.min(1.0D, reach / (Math.sqrt(x * x + y * y + z * z) + HorlogeEvenement.RADIUS));

        pose.pushPose();
        pose.scale(k, k, k);
        HorlogeDessin dessin = new HorlogeDessin(state, partial, x, y, z, state.solY() - camera.y);
        dessin.solide(pose.last(), buffers.getBuffer(HorlogeDessin.SOLID));
        buffers.endBatch(HorlogeDessin.SOLID);
        dessin.lumiere(pose.last(), buffers.getBuffer(RenderType.lightning()));
        buffers.endBatch(RenderType.lightning());
        pose.popPose();
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (shakeLeft <= 0) return;
        float remaining = Math.max(0.0F, shakeLeft - (float) event.getPartialTick());
        float norm = remaining / shakeDuration;
        float envelope = norm * norm * shakeStrength;
        float t = (shakeDuration - remaining) * 2.2F;
        event.setPitch(event.getPitch() + Mth.sin(t) * envelope);
        event.setYaw(event.getYaw() + Mth.cos(t * 1.3F) * envelope * 0.65F);
        event.setRoll(event.getRoll() + Mth.sin(t * 0.9F + 1.0F) * envelope * 0.85F);
    }

    /** Eclair blanc doux au TAHHH. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        if (flashLeft <= 0) return;
        int alpha = 110 * flashLeft / FLASH_TICKS;
        event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(),
                alpha << 24 | 0xFFF2D0);
    }
}
