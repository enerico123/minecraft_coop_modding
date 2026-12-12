package com.enerico.kamehameha;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Le faisceau : trois gaines lumineuses à texture défilante, spirales, éclairs, flash et impact. */
final class BeamRenderer {
    private static final int SIDES = 14;

    static void draw(PoseStack pose, MultiBufferSource buffers, Camera camera, AbstractClientPlayer player,
                     float partialTick, float time) {
        Vec3 origin = Beam.origin(player, partialTick);
        HitResult hit = Beam.trace(player, partialTick, time);
        Vec3 direction = player.getViewVector(partialTick);
        double length = Math.max(0, hit.getLocation().subtract(origin).dot(direction));

        float fade = Mth.clamp((Timeline.END - time) / Timeline.BEAM_FADE, 0, 1);
        float age = time - Timeline.FIRE;

        // Deux axes perpendiculaires au faisceau.
        Vec3 side = direction.cross(Math.abs(direction.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(direction).normalize();

        Vec3 cam = camera.getPosition();
        Vec3 toCamera = cam.subtract(origin).normalize();
        pose.pushPose();
        pose.translate(origin.x - cam.x, origin.y - cam.y, origin.z - cam.z);
        Matrix4f m = pose.last().pose();

        VertexConsumer energy = buffers.getBuffer(KameRenderTypes.ENERGY);
        float kick = 1.0F + Math.max(0, 1.0F - age / 8.0F) * 0.6F;            // plus large au départ
        float width = fade * kick;
        tube(m, energy, direction, side, up, length, 0.17F * width, time, 0.10F, 0xFFFFFF, 1.0F);  // coeur blanc
        tube(m, energy, direction, side, up, length, 0.23F * width, time, 0.16F, 0xFFFFFF, 0.9F);
        tube(m, energy, direction, side, up, length, 0.38F * width, time, 0.07F, 0x35D8FF, 0.75F); // halo cyan
        tube(m, energy, direction, side, up, length, 0.55F * width, time, 0.04F, 0x1848FF, 0.6F);  // contour bleu

        VertexConsumer glow = buffers.getBuffer(KameRenderTypes.GLOW);
        // Deux spirales qui s'enroulent autour du faisceau.
        for (int strand = 0; strand < 2; strand++) {
            Vec3 previous = null;
            for (double d = 0; d <= length; d += 0.35) {
                double angle = d * 1.7 - time * 0.9 + strand * Math.PI;
                Vec3 point = direction.scale(d)
                        .add(side.scale(Math.cos(angle) * 0.55 * width))
                        .add(up.scale(Math.sin(angle) * 0.55 * width));
                if (previous != null) ribbon(m, glow, toCamera, previous, point, 0.05F * width, 0x90E8FF, fade);
                previous = point;
            }
        }
        // Éclairs qui courent le long du faisceau.
        RandomSource random = RandomSource.create(player.getId() * 131L + (long) (time / 2));
        for (int arc = 0; arc < 7; arc++) {
            double d = random.nextDouble() * length;
            Vec3 previous = direction.scale(d);
            for (int s = 0; s < 4; s++) {
                d += 0.5;
                Vec3 next = direction.scale(Math.min(d, length))
                        .add(side.scale(random.nextGaussian() * 0.45 * width))
                        .add(up.scale(random.nextGaussian() * 0.45 * width));
                ribbon(m, glow, toCamera, previous, next, 0.09F * width, 0x3090FF, 0.8F * fade);
                ribbon(m, glow, toCamera, previous, next, 0.03F * width, 0xFFFFFF, fade);
                previous = next;
            }
        }
        // Dissipation : des traînées lumineuses se détachent du faisceau.
        if (fade < 1.0F) {
            RandomSource streaks = RandomSource.create(player.getId());
            for (int i = 0; i < 60; i++) {
                double d = streaks.nextDouble() * length;
                Vec3 out = side.scale(streaks.nextGaussian()).add(up.scale(streaks.nextGaussian())).normalize();
                Vec3 from = direction.scale(d).add(out.scale(0.2 + (1 - fade) * 1.4));
                ribbon(m, glow, toCamera, from, from.add(direction.scale(0.9 * fade)).add(out.scale(0.2)),
                        0.05F, 0x80E0FF, fade);
            }
        }

        // Flash du tir.
        if (age < 7.0F) {
            float flash = 1.0F - age / 7.0F;
            BallRenderer.billboard(pose, glow, camera, 2.0F + age * 0.9F, 0, 0xD0F4FF, flash);
        }
        // Onde de choc au départ du tir : au sol autour du lanceur, et autour des mains.
        if (age < 16.0F) {
            float t = age / 16.0F;
            Vec3 ground = player.getPosition(partialTick).add(0, 0.08, 0).subtract(origin);
            ring(m, glow, toCamera, ground, new Vec3(1, 0, 0), new Vec3(0, 0, 1), 0.5F + t * 7.0F,
                    0.35F * (1 - t), 0x80E0FF, 1 - t);
            ring(m, glow, toCamera, direction.scale(0.3), side, up, 0.3F + t * 2.8F, 0.2F * (1 - t), 0xFFFFFF, 1 - t);
        }
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            impact(m, glow, toCamera, direction.scale(length), block.getDirection(), time, fade, player.getId());
        }

        // Boule lumineuse au bout.
        Vec3 tip = direction.scale(length);
        pose.pushPose();
        pose.translate(tip.x, tip.y, tip.z);
        boolean impact = hit.getType() == HitResult.Type.BLOCK;
        float size = (impact ? 3.2F : 1.8F) * fade * (1.0F + 0.12F * Mth.sin(time * 1.9F));
        BallRenderer.billboard(pose, glow, camera, size * 1.6F, 0, 0x2060FF, 0.7F);
        BallRenderer.billboard(pose, glow, camera, size, 0, 0x60E0FF, 1.0F);
        BallRenderer.billboard(pose, glow, camera, size * 0.5F, 0, 0xFFFFFF, 1.0F);
        BallRenderer.billboard(pose, buffers.getBuffer(KameRenderTypes.RAYS), camera,
                size * 1.8F, time * 11.0F, 0x90E8FF, 0.9F);
        pose.popPose();
        pose.popPose();
    }

    /** Impact sur un bloc : ondes de choc à plat sur la surface et éclats de lumière projetés. */
    private static void impact(Matrix4f m, VertexConsumer glow, Vec3 toCamera, Vec3 tip, Direction face,
                               float time, float fade, int seed) {
        Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 a = normal.cross(Math.abs(normal.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 b = normal.cross(a).normalize();
        Vec3 surface = tip.add(normal.scale(0.08));

        for (int i = 0; i < 3; i++) {
            float t = (time * 0.07F + i / 3.0F) % 1.0F;
            ring(m, glow, toCamera, surface, a, b, 0.4F + t * 3.6F, 0.28F * (1 - t), 0x60D0FF, (1 - t) * fade);
        }
        RandomSource random = RandomSource.create();
        for (int i = 0; i < 36; i++) {
            random.setSeed(seed * 57L + i);
            Vec3 out = normal.scale(0.3 + random.nextDouble())
                    .add(a.scale(random.nextGaussian() * 0.8))
                    .add(b.scale(random.nextGaussian() * 0.8)).normalize();
            float t = (time * (0.08F + random.nextFloat() * 0.08F) + random.nextFloat()) % 1.0F;
            Vec3 from = surface.add(out.scale(t * 3.5)).add(0, -t * t * 1.2, 0); // retombent
            ribbon(m, glow, toCamera, from, from.add(out.scale(0.5 * (1 - t))), 0.08F * (1 - t),
                    i % 3 == 0 ? 0xFFFFFF : 0x70D8FF, fade);
        }
    }

    /** Un anneau lumineux dans le plan défini par les axes a et b. */
    private static void ring(Matrix4f m, VertexConsumer buffer, Vec3 toCamera, Vec3 center, Vec3 a, Vec3 b,
                             float radius, float width, int rgb, float alpha) {
        int parts = 40;
        Vec3 previous = center.add(a.scale(radius));
        for (int i = 1; i <= parts; i++) {
            double angle = Math.PI * 2 * i / parts;
            Vec3 next = center.add(a.scale(Math.cos(angle) * radius)).add(b.scale(Math.sin(angle) * radius));
            ribbon(m, buffer, toCamera, previous, next, width, rgb, alpha);
            previous = next;
        }
    }

    /** Un cylindre ondulant le long du faisceau, dont la texture défile vers l'avant. */
    private static void tube(Matrix4f m, VertexConsumer buffer, Vec3 direction, Vec3 side, Vec3 up,
                             double length, float radius, float time, float wobble, int rgb, float alpha) {
        if (radius <= 0.001F || length <= 0.01) return;
        int segments = Math.max(1, (int) Math.ceil(length / 0.75));
        double step = length / segments;
        for (int s = 0; s < segments; s++) {
            double d0 = s * step, d1 = d0 + step;
            float r0 = radius(radius, d0, time, wobble), r1 = radius(radius, d1, time, wobble);
            float u0 = (float) d0 * 0.35F - time * 0.11F, u1 = (float) d1 * 0.35F - time * 0.11F;
            for (int i = 0; i < SIDES; i++) {
                double a0 = Math.PI * 2 * i / SIDES, a1 = Math.PI * 2 * (i + 1) / SIDES;
                Vec3 n0 = side.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
                Vec3 n1 = side.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
                float v0 = (float) i / SIDES, v1 = (float) (i + 1) / SIDES;
                point(m, buffer, direction.scale(d0).add(n0.scale(r0)), u0, v0, rgb, alpha);
                point(m, buffer, direction.scale(d1).add(n0.scale(r1)), u1, v0, rgb, alpha);
                point(m, buffer, direction.scale(d1).add(n1.scale(r1)), u1, v1, rgb, alpha);
                point(m, buffer, direction.scale(d0).add(n1.scale(r0)), u0, v1, rgb, alpha);
            }
        }
    }

    private static float radius(float base, double d, float time, float wobble) {
        float taper = (float) Math.min(1.0, 0.35 + d * 0.6);       // fin au départ, près des mains
        return base * taper + wobble * base * 2.0F * Mth.sin((float) d * 2.3F - time * 1.4F);
    }

    private static void ribbon(Matrix4f m, VertexConsumer buffer, Vec3 toCamera, Vec3 from, Vec3 to,
                               float width, int rgb, float alpha) {
        Vec3 side = to.subtract(from).cross(toCamera).normalize().scale(width);
        point(m, buffer, from.add(side), 0.5F, 0, rgb, alpha);
        point(m, buffer, from.subtract(side), 0.5F, 1, rgb, alpha);
        point(m, buffer, to.subtract(side), 0.5F, 1, rgb, alpha);
        point(m, buffer, to.add(side), 0.5F, 0, rgb, alpha);
    }

    private static void point(Matrix4f m, VertexConsumer buffer, Vec3 p, float u, float v, int rgb, float alpha) {
        BallRenderer.vertex(buffer, m, (float) p.x, (float) p.y, (float) p.z, u, v, rgb, alpha);
    }
}
