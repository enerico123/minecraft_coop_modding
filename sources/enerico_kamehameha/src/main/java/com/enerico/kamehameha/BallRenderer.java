package com.enerico.kamehameha;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** La boule d'énergie : halos, coeur blanc, rayons tournants, énergie aspirée et éclairs. */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID, value = Dist.CLIENT)
public class BallRenderer {
    private static final float MAX_RADIUS = 0.22F;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera camera = event.getCamera();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();

        for (AbstractClientPlayer player : level.players()) {
            int ticks = ClientCasts.ticks(player.getUUID());
            if (ticks < Timeline.BALL_START) continue;
            float time = ticks + partialTick;
            drawBall(event.getPoseStack(), buffers, camera, Hands.position(player, partialTick, time),
                    time, player.getId());
            if (ticks >= Timeline.FIRE) {
                BeamRenderer.draw(event.getPoseStack(), buffers, camera, player, partialTick, time);
            }
        }
        buffers.endBatch(KameRenderTypes.ENERGY);
        buffers.endBatch(KameRenderTypes.GLOW);
        buffers.endBatch(KameRenderTypes.RAYS);
    }

    private static void drawBall(PoseStack pose, MultiBufferSource buffers, Camera camera,
                                 Vec3 center, float time, int seed) {
        float growth = Mth.clamp((time - Timeline.BALL_START) / (Timeline.FIRE - Timeline.BALL_START), 0, 1);
        // Pulsation de plus en plus rapide et forte.
        float pulse = 1.0F + (0.05F + 0.10F * growth) * Mth.sin(time * (0.5F + growth));
        float burst = time > Timeline.FIRE ? 1.5F : 1.0F;                      // plus grosse au tir
        float fade = Mth.clamp((Timeline.END - time) / Timeline.BEAM_FADE, 0, 1);           // s'éteint à la fin
        float r = (0.05F + (MAX_RADIUS - 0.05F) * growth) * pulse * burst * fade;
        if (r <= 0.001F) return;

        Vec3 cam = camera.getPosition();
        pose.pushPose();
        pose.translate(center.x - cam.x, center.y - cam.y, center.z - cam.z);

        VertexConsumer glow = buffers.getBuffer(KameRenderTypes.GLOW);
        billboard(pose, glow, camera, r * 7.0F, 0, 0x2050FF, 0.55F);   // contour bleu
        billboard(pose, glow, camera, r * 4.0F, 0, 0x30D0FF, 0.85F);   // halo cyan
        billboard(pose, glow, camera, r * 2.3F, 0, 0xC0F8FF, 1.0F);
        billboard(pose, glow, camera, r * 1.4F, 0, 0xFFFFFF, 1.0F);    // coeur blanc
        billboard(pose, glow, camera, r * 1.0F, 0, 0xFFFFFF, 1.0F);

        Vec3 toCamera = cam.subtract(center).normalize();
        Matrix4f matrix = pose.last().pose();
        RandomSource random = RandomSource.create();

        // Énergie aspirée vers la boule.
        for (int i = 0; i < 14; i++) {
            random.setSeed(seed * 31L + i);
            Vec3 direction = randomDirection(random);
            float phase = (time * (0.05F + random.nextFloat() * 0.05F) + random.nextFloat()) % 1.0F;
            double far = r + (1.0F - phase) * (0.5F + growth * 0.9F);
            ribbon(matrix, glow, toCamera, direction.scale(far), direction.scale(far + 0.22 * phase),
                    0.012F + 0.02F * growth, 0x50C8FF, phase * fade);
        }

        // Petits éclairs : ils changent de forme tous les 2 ticks.
        int arcs = 3 + (int) (growth * 6);
        for (int i = 0; i < arcs; i++) {
            random.setSeed(seed * 977L + i * 13L + (long) (time / 2));
            Vec3 direction = randomDirection(random);
            Vec3 previous = direction.scale(r * 0.8);
            int segments = 4;
            for (int s = 1; s <= segments; s++) {
                Vec3 next = direction.scale(r * 0.8 + r * 2.6 * s / segments)
                        .add(randomDirection(random).scale(r * 0.55));
                ribbon(matrix, glow, toCamera, previous, next, r * 0.20F, 0x40A0FF, 0.7F * fade);
                ribbon(matrix, glow, toCamera, previous, next, r * 0.07F, 0xFFFFFF, fade);
                previous = next;
            }
        }

        VertexConsumer rays = buffers.getBuffer(KameRenderTypes.RAYS);
        billboard(pose, rays, camera, r * 8.0F * pulse, time * 4.0F, 0x60D8FF, 0.8F);
        billboard(pose, rays, camera, r * 5.5F, -time * 7.0F, 0xFFFFFF, 0.6F);
        pose.popPose();
    }

    private static Vec3 randomDirection(RandomSource random) {
        return new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
    }

    /** Un carré toujours face à la caméra, de côté « size », tourné de « roll » degrés. */
    static void billboard(PoseStack pose, VertexConsumer buffer, Camera camera,
                                  float size, float roll, int rgb, float alpha) {
        pose.pushPose();
        pose.mulPose(camera.rotation());
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        Matrix4f m = pose.last().pose();
        float h = size / 2.0F;
        vertex(buffer, m, -h, -h, 0, 0, 1, rgb, alpha);
        vertex(buffer, m, h, -h, 0, 1, 1, rgb, alpha);
        vertex(buffer, m, h, h, 0, 1, 0, rgb, alpha);
        vertex(buffer, m, -h, h, 0, 0, 0, rgb, alpha);
        pose.popPose();
    }

    /** Un trait lumineux entre deux points, élargi face à la caméra (u fixe = bords doux). */
    private static void ribbon(Matrix4f m, VertexConsumer buffer, Vec3 toCamera, Vec3 from, Vec3 to,
                               float width, int rgb, float alpha) {
        Vec3 side = to.subtract(from).cross(toCamera).normalize().scale(width);
        Vec3 a = from.add(side), b = from.subtract(side), c = to.subtract(side), d = to.add(side);
        vertex(buffer, m, (float) a.x, (float) a.y, (float) a.z, 0.5F, 0, rgb, alpha);
        vertex(buffer, m, (float) b.x, (float) b.y, (float) b.z, 0.5F, 1, rgb, alpha);
        vertex(buffer, m, (float) c.x, (float) c.y, (float) c.z, 0.5F, 1, rgb, alpha);
        vertex(buffer, m, (float) d.x, (float) d.y, (float) d.z, 0.5F, 0, rgb, alpha);
    }

    static void vertex(VertexConsumer buffer, Matrix4f m, float x, float y, float z,
                               float u, float v, int rgb, float alpha) {
        buffer.addVertex(m, x, y, z).setUv(u, v)
                .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) (alpha * 255));
    }

    /** En vue à la première personne, on masque la main et l'orbe pendant la séquence. */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && Casting.isCasting(player)) event.setCanceled(true);
    }
}
