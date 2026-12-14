package com.enerico.horloge;

import java.util.Random;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Les lumières du vide : l'étoile et ses pulsations, l'éclosion en fleur, les milliers d'étoiles
 * qui se posent puis scintillent, les nébuleuses. Tout est dessiné en un seul lot.
 * Les positions sont données par rapport à l'œil de la caméra.
 */
final class ReveLumieres {
    private static final int STARS = 4200;              // à baisser si un PC peine
    private static final int DUST = 260;
    private static final int NEBULAE = 9;
    private static final double SPREAD_SECONDS = 6.0D;  // temps que met une étoile à se poser

    // Tirées une fois pour toutes (même ciel à chaque rêve).
    private static final float[] DIR = new float[STARS * 3];
    private static final float[] REACH = new float[STARS];
    private static final float[] SIZE = new float[STARS];
    private static final float[] DELAY = new float[STARS];
    private static final float[] PHASE = new float[STARS];
    private static final float[] SPEED = new float[STARS];
    private static final int[] TINT = new int[STARS];

    static {
        Random random = new Random(1207L);
        for (int i = 0; i < STARS; i++) {
            double y = random.nextDouble() * 2.0D - 1.0D;
            double around = random.nextDouble() * Math.PI * 2.0D;
            double flat = Math.sqrt(1.0D - y * y);
            DIR[i * 3] = (float) (Math.cos(around) * flat);
            DIR[i * 3 + 1] = (float) y;
            DIR[i * 3 + 2] = (float) (Math.sin(around) * flat);
            REACH[i] = 4.0F + 58.0F * (float) Math.pow(random.nextDouble(), 0.62D);
            float rare = random.nextFloat();
            SIZE[i] = rare > 0.975F ? 0.16F + random.nextFloat() * 0.08F : 0.035F + random.nextFloat() * 0.06F;
            DELAY[i] = random.nextFloat() * random.nextFloat() * 2.2F;
            PHASE[i] = random.nextFloat() * Mth.TWO_PI;
            SPEED[i] = 0.6F + random.nextFloat() * 2.6F;
            float hue = random.nextFloat();
            TINT[i] = hue < 0.55F ? 0xFFFFFF : hue < 0.83F ? 0xBFD6FF : hue < 0.93F ? 0xD2C2FF : 0xFFE2A8;
        }
    }

    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final Vec3 eye;
    private final Vector3f left, up;

    ReveLumieres(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, Camera camera) {
        this.pose = pose;
        this.out = out;
        this.eye = eye;
        this.left = camera.getLeftVector();
        this.up = camera.getUpVector();
    }

    /** Force de la pulsation en cours : monte vite, retombe doucement. */
    static float beat(Timeline timeline, double age) {
        double strength = 0.0D;
        for (double at : timeline.pulses()) strength = Math.max(strength, pulse(age - at));
        return (float) Math.max(strength, 1.3D * pulse((age - timeline.bloomAt()) * 0.45D));
    }

    private static double pulse(double since) {
        if (since < 0.0D) return 0.0D;
        return since < 0.14D ? since / 0.14D : Math.exp(-(since - 0.14D) * 3.2D);
    }

    // ------------------------------------------------------------------ l'étoile centrale

    void star(Vec3 center, Timeline timeline, double age, float arrive, float time) {
        Vec3 at = center.subtract(eye);
        double bloom = age - timeline.bloomAt();
        float appear = Mth.clamp((float) (age - timeline.revealAt()) / 1.5F, 0.0F, 1.0F);
        float beat = beat(timeline, age);
        float breath = 1.0F + 0.08F * Mth.sin(time * 0.09F);
        // Juste avant d'éclore, elle se ramasse sur elle-même.
        float hold = bloom > -0.9D && bloom < 0.0D ? 1.0F - 0.45F * (float) Math.sin((bloom + 0.9D) / 0.9D * Math.PI / 2) : 1.0F;
        float after = bloom > 0.0D ? 1.0F - 0.35F * Mth.clamp((float) bloom / 6.0F, 0.0F, 1.0F) : 1.0F;
        float size = (0.45F + 0.55F * arrive) * breath * appear * hold * after * (1.0F + 0.75F * beat);

        disc(at, 0.35F * size, 0xFFFFFFFF, 24);
        disc(at, 0.9F * size, 0xD0FFFFFF, 24);
        disc(at, 2.6F * size, argb(96 + 90 * beat, 0xBFD8FF), 32);
        disc(at, 7.0F * size, argb(28 + 30 * beat, 0x8FA8FF), 40);
        for (int i = 0; i < 4; i++) {
            float length = (i % 2 == 0 ? 6.0F : 4.0F) * size * (1.0F + beat);
            ray(at, i * Mth.HALF_PI + time * 0.004F, 0.0F, length, 0.09F * size, 0xC0FFFFFF, 0x00CFE4FF);
        }

        // À chaque battement, un halo qui s'étend puis se rétracte.
        for (double start : timeline.pulses()) {
            double since = age - start;
            if (since < 0.0D || since > 1.35D) continue;
            float wave = Mth.sin((float) (since / 1.35D) * Mth.PI);
            ring(at, 1.5F + 9.0F * wave, 1.4F, argb(150 * wave, 0xCFE4FF), 56);
        }

        if (bloom > 0.0D) flower(at, (float) bloom, time);
    }

    /** L'éclosion : des pétales de lumière qui s'ouvrent au ralenti, puis se dissolvent. */
    private void flower(Vec3 at, float since, float time) {
        float fade = Mth.clamp(1.0F - (since - 2.5F) / 5.0F, 0.0F, 1.0F) * Mth.clamp(since / 0.4F, 0.0F, 1.0F);
        if (fade > 0.0F) {
            int[] colors = {0xFFF4FF, 0xC7A8FF, 0x8FC4FF};
            float[] lengths = {6.0F, 11.0F, 16.5F};
            int[] petals = {6, 8, 12};
            for (int layer = 0; layer < 3; layer++) {
                float open = 1.0F - cube(1.0F - Mth.clamp((since - layer * 0.35F) / 4.0F, 0.0F, 1.0F));
                if (open <= 0.0F) continue;
                float turn = (layer % 2 == 0 ? 1.0F : -1.0F) * (time * 0.003F + open * 0.7F) + layer * 0.4F;
                for (int i = 0; i < petals[layer]; i++) {
                    petal(at, turn + i * Mth.TWO_PI / petals[layer], lengths[layer] * open,
                            Mth.PI / petals[layer] * (0.45F + 0.55F * open), argb((150 - layer * 30) * fade, colors[layer]));
                }
            }
        }
        // Deux grandes ondes de lumière, très lentes.
        for (int i = 0; i < 2; i++) {
            float p = (since - i * 0.8F) / 5.0F;
            if (p <= 0.0F || p >= 1.0F) continue;
            float eased = 1.0F - cube(1.0F - p);
            ring(at, 3.0F + 38.0F * eased, 1.5F + 4.0F * eased, argb(120 * (1.0F - p), 0xD6E6FF), 72);
        }
        // La lueur de l'ouverture.
        float glow = since < 0.6F ? since / 0.6F : Mth.clamp(1.0F - (since - 0.6F) / 3.0F, 0.0F, 1.0F);
        if (glow > 0.0F) disc(at, 14.0F, argb(110 * glow, 0xE4DCFF), 48);
    }

    // ------------------------------------------------------------------ le champ d'étoiles

    void field(Vec3 center, Vec3 body, Timeline timeline, double age, float time) {
        double bloom = age - timeline.bloomAt();
        if (bloom <= 0.0D) return;
        Vec3 c = center.subtract(eye);
        Vec3 near = body.add(0.0D, 1.0D, 0.0D).subtract(eye);
        float seconds = time / 20.0F;

        for (int i = 0; i < STARS; i++) {
            float p = (float) ((bloom - DELAY[i]) / SPREAD_SECONDS);
            if (p <= 0.0F) continue;
            float eased = 1.0F - cube(1.0F - Math.min(1.0F, p));       // elle ralentit et se pose
            float reach = REACH[i] * eased;
            float swirl = (1.0F - eased) * 1.6F;                        // elles partent en tournoyant
            float sin = Mth.sin(swirl), cos = Mth.cos(swirl);
            float dx = DIR[i * 3], dy = DIR[i * 3 + 1], dz = DIR[i * 3 + 2];
            float drift = Mth.sin(seconds * 0.25F + PHASE[i]) * 0.18F;  // jamais tout à fait immobile
            double x = c.x + (dx * cos - dz * sin) * reach;
            double y = c.y + dy * reach + drift;
            double z = c.z + (dx * sin + dz * cos) * reach;

            double distance = Math.sqrt(x * x + y * y + z * z);
            if (distance < 0.7D) continue;                              // pas de tache sur l'objectif
            float wave = Mth.sin(seconds * SPEED[i] + PHASE[i]);
            float twinkle = 0.62F + 0.28F * wave + (wave > 0.96F ? 0.55F : 0.0F);
            double nx = x - near.x, ny = y - near.y, nz = z - near.z;
            double toBody = nx * nx + ny * ny + nz * nz;
            float close = toBody < 30.0D ? (float) (1.0D - toBody / 30.0D) : 0.0F;   // brillent sur son passage

            float alpha = Math.min(255.0F, 205.0F * twinkle * (1.0F + 0.7F * close) * Math.min(1.0F, p * 8.0F));
            float size = SIZE[i] * (0.85F + 0.25F * wave) * (1.0F + 1.1F * close);
            point((float) x, (float) y, (float) z, size, argb(alpha, TINT[i]));
            if (SIZE[i] > 0.15F || close > 0.45F) {
                disc(new Vec3(x, y, z), size * 4.0F, argb(alpha * 0.28F, TINT[i]), 10);
            }
        }
    }

    /** Une poussière très discrète avant l'éclosion : sans repères, on ne sentirait pas qu'on avance. */
    void dust(Timeline timeline, double age, float arrive, float time) {
        float fade = arrive * Mth.clamp(1.0F - (float) (age - timeline.bloomAt()) / 3.0F, 0.0F, 1.0F);
        if (fade <= 0.0F) return;
        for (int i = 0; i < DUST; i++) {
            float twinkle = 0.6F + 0.4F * Mth.sin(time * 0.05F + i);
            point((float) ((noise(i, 1) - 0.5F) * 70.0F - eye.x), (float) ((noise(i, 2) - 0.5F) * 45.0F - eye.y),
                    (float) ((noise(i, 3) - 0.5F) * 70.0F - eye.z), 0.035F + 0.04F * noise(i, 4),
                    argb(110 * fade * twinkle, 0xBFD4FF));
        }
    }

    /** Quelques nappes de couleur très transparentes, au loin, pour la profondeur. */
    void nebulae(Vec3 center, Timeline timeline, double age, float time) {
        float fade = Mth.clamp((float) (age - timeline.bloomAt() - 1.0D) / 6.0F, 0.0F, 1.0F);
        if (fade <= 0.0F) return;
        int[] colors = {0x2A3CA8, 0x5A2C9C, 0x1F5C8C, 0x7A3A8C};
        for (int i = 0; i < NEBULAE; i++) {
            float around = i * Mth.TWO_PI / NEBULAE + noise(i, 7) * 0.5F;
            float height = (noise(i, 8) - 0.5F) * 80.0F;
            Vec3 heart = center.add(Mth.cos(around) * 75.0D, height, Mth.sin(around) * 75.0D).subtract(eye);
            for (int blob = 0; blob < 6; blob++) {
                int k = i * 6 + blob;
                Vec3 at = heart.add((noise(k, 9) - 0.5D) * 36.0D,
                        (noise(k, 10) - 0.5D) * 20.0D + Math.sin(time * 0.004D + k) * 1.5D,
                        (noise(k, 11) - 0.5D) * 36.0D);
                disc(at, 11.0F + noise(k, 12) * 15.0F, argb((17 + noise(k, 13) * 12) * fade, colors[i % 4]), 20);
            }
        }
    }

    // ------------------------------------------------------------------ formes

    /** Une petite étoile : un losange face à la caméra. */
    private void point(float x, float y, float z, float size, int color) {
        float tall = size * 1.35F;
        float ax = left.x * size, ay = left.y * size, az = left.z * size;
        float bx = up.x * tall, by = up.y * tall, bz = up.z * tall;
        vertex(x + ax, y + ay, z + az, color);
        vertex(x - bx, y - by, z - bz, color);
        vertex(x - ax, y - ay, z - az, color);
        vertex(x + bx, y + by, z + bz, color);
        vertex(x + bx, y + by, z + bz, color);
        vertex(x - ax, y - ay, z - az, color);
        vertex(x - bx, y - by, z - bz, color);
        vertex(x + ax, y + ay, z + az, color);
    }

    /** Point dans le plan de l'écran, autour de « at » ; « depth » l'éloigne un peu. */
    private Vec3 plane(Vec3 at, float angle, float radius) {
        float c = Mth.cos(angle) * radius, s = Mth.sin(angle) * radius;
        return at.add(left.x * c + up.x * s, left.y * c + up.y * s, left.z * c + up.z * s);
    }

    /** Disque de lumière face à la caméra, qui s'efface vers le bord. */
    private void disc(Vec3 at, float radius, int color, int steps) {
        int edge = color & 0x00FFFFFF;
        float step = Mth.TWO_PI / steps;
        for (int i = 0; i < steps; i++) {
            quad(at, plane(at, i * step, radius), plane(at, (i + 1) * step, radius), at, color, edge, edge, color);
        }
    }

    private void ring(Vec3 at, float radius, float width, int color, int steps) {
        int edge = color & 0x00FFFFFF;
        float step = Mth.TWO_PI / steps;
        for (int i = 0; i < steps; i++) {
            float a = i * step, b = a + step;
            quad(plane(at, a, radius - width), plane(at, b, radius - width), plane(at, b, radius),
                    plane(at, a, radius), edge, edge, color, color);
            quad(plane(at, a, radius), plane(at, b, radius), plane(at, b, radius + width),
                    plane(at, a, radius + width), color, color, edge, edge);
        }
    }

    private void ray(Vec3 at, float angle, float from, float to, float half, int color, int end) {
        Vec3 start = plane(at, angle, from), tip = plane(at, angle, to);
        Vec3 side = plane(Vec3.ZERO, angle + Mth.HALF_PI, half);
        quad(start.subtract(side), start.add(side), tip, tip, color, color, end, end);
    }

    /** Pétale : étroit au cœur, large au milieu, pointu au bout. */
    private void petal(Vec3 at, float angle, float length, float spread, int color) {
        Vec3 a = plane(at, angle - spread, length * 0.55F), b = plane(at, angle + spread, length * 0.55F);
        Vec3 tip = plane(at, angle + spread * 0.6F, length);
        int edge = color & 0x00FFFFFF;
        quad(at, a, tip, b, color, edge, color, edge);
    }

    /** Les deux faces, pour ne pas dépendre du sens de dessin. */
    private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
        vertex(a, ca);
        vertex(b, cb);
        vertex(c, cc);
        vertex(d, cd);
        vertex(d, cd);
        vertex(c, cc);
        vertex(b, cb);
        vertex(a, ca);
    }

    private void vertex(Vec3 p, int color) {
        vertex((float) p.x, (float) p.y, (float) p.z, color);
    }

    private void vertex(float x, float y, float z, int color) {
        out.addVertex(pose, x, y, z).setColor(color);
    }

    private static int argb(float alpha, int rgb) {
        return Mth.clamp((int) alpha, 0, 255) << 24 | rgb;
    }

    private static float cube(float v) {
        return v * v * v;
    }

    private static float noise(int i, int salt) {
        float v = Mth.sin(i * 12.9898F + salt * 78.233F) * 43758.547F;
        return v - Mth.floor(v);
    }
}
