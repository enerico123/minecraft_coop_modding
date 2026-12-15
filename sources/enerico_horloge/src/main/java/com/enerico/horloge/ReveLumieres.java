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

    private static Vec3 nearest;                        // étoile proche du nageur, pour le tintement
    private static int nearestIndex = -1;
    private static int flashIndex = -1;
    private static long flashStart;

    private float level, accent;                        // ce que joue la musique en ce moment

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

    private double waking = -1.0D;                      // secondes depuis le début du réveil

    void wake(double since) {
        waking = since;
    }

    void listen(double musicSeconds) {
        level = ReveMusique.level(musicSeconds);
        accent = ReveMusique.accent(musicSeconds);
    }

    /** Donne l'étoile qui va tinter, et la fait briller en même temps. */
    static Vec3 takeNearest() {
        Vec3 found = nearest;
        if (found != null) {
            flashIndex = nearestIndex;
            flashStart = System.currentTimeMillis();
        }
        nearest = null;
        return found;
    }

    /** Force de la pulsation en cours : monte vite, retombe doucement. */
    static float beat(Timeline timeline, double age) {
        double strength = 0.0D;
        // « Boum-boum » : un second sursaut suit le premier, comme dans le son.
        for (double at : timeline.pulses()) {
            strength = Math.max(strength, Math.max(pulse(age - at), 0.6D * pulse(age - at - 0.34D)));
        }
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
        float size = (0.45F + 0.55F * arrive) * breath * appear * hold * after * (1.0F + 0.75F * beat)
                * (1.0F + 0.35F * level + 0.45F * accent)
                * (1.0F - ReveReveil.ramp(waking, 4.0D, 8.0D));       // elle s'éteint avec le réveil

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
        Vec3 found = null;
        double best = 60.0D;
        float flash = Mth.clamp(1.0F - (System.currentTimeMillis() - flashStart) / 1400.0F, 0.0F, 1.0F);
        float seconds = time / 20.0F;

        // Au réveil on tombe : le ciel file vers le haut de plus en plus vite.
        double falling = Math.max(0.0D, waking - 2.0D);
        double rise = 5.0D * falling * falling;
        float trail = (float) Math.min(8.0D, falling * 1.1D);
        float out = ReveReveil.ramp(waking, 5.5D, 9.5D);
        var world = net.minecraft.client.Minecraft.getInstance().level;
        boolean night = world != null && world.isNight();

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
            if (rise > 0.0D) y = ((y + rise + 45.0D) % 90.0D + 90.0D) % 90.0D - 45.0D;
            // Elles s'éteignent une à une ; s'il fait nuit en vrai, quelques-unes restent.
            if (out > 0.0F && noise(i, 21) < out && !(night && i % 9 == 0)) continue;

            double distance = Math.sqrt(x * x + y * y + z * z);
            if (distance < 0.7D) continue;                              // pas de tache sur l'objectif
            float wave = Mth.sin(seconds * SPEED[i] + PHASE[i]);
            float twinkle = 0.62F + 0.28F * wave + (wave > 0.96F ? 0.55F : 0.0F);
            double nx = x - near.x, ny = y - near.y, nz = z - near.z;
            double toBody = nx * nx + ny * ny + nz * nz;
            float close = toBody < 30.0D ? (float) (1.0D - toBody / 30.0D) : 0.0F;   // brillent sur son passage

            // Candidate au tintement : proche, au hasard parmi les voisines.
            double pick = toBody * (0.3D + noise(i, (int) (seconds / 2.0F)));
            if (pick < best && p >= 1.0F) {
                best = pick;
                found = new Vec3(x, y, z).add(eye);
                nearestIndex = i;
            }
            float rung = i == flashIndex ? flash : 0.0F;
            // Un tiers des étoiles répond aux notes, les autres au volume : le ciel ondule sans clignoter.
            float music = 1.0F + 0.25F * level + (i % 3 == 0 ? 0.6F * accent : 0.0F);

            float alpha = Math.min(255.0F,
                    205.0F * twinkle * music * (1.0F + 0.7F * close + 2.0F * rung) * Math.min(1.0F, p * 8.0F));
            float size = SIZE[i] * (0.85F + 0.25F * wave) * (1.0F + 1.1F * close + 2.5F * rung) * (0.9F + 0.1F * music);
            point((float) x, (float) y, (float) z, size, argb(alpha, TINT[i]));
            if (trail > 0.05F) streakUp((float) x, (float) y, (float) z, size, trail, argb(alpha * 0.75F, TINT[i]));
            if (SIZE[i] > 0.15F || close > 0.45F || rung > 0.0F) {
                disc(new Vec3(x, y, z), size * 4.0F, argb(alpha * 0.28F, TINT[i]), 10);
            }
        }
        if (found != null) nearest = found;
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
                disc(at, 11.0F + noise(k, 12) * 15.0F, argb((17 + noise(k, 13) * 12) * fade * (0.7F + 0.8F * level)
                        * (1.0F - ReveReveil.ramp(waking, 3.0D, 7.0D)), colors[i % 4]), 20);
            }
        }
    }

    /** Le monde revient par le bas : une ligne de lumière monte, et le vrai ciel la suit. */
    void dawn() {
        float rise = ReveReveil.ramp(waking, 5.0D, 10.0D);
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (waking < 4.5D || minecraft.level == null) return;
        Vec3 sky = minecraft.level.getSkyColor(minecraft.gameRenderer.getMainCamera().getPosition(), 1.0F);
        int rgb = Mth.clamp((int) (Math.max(0.03D, sky.x) * 255), 0, 255) << 16
                | Mth.clamp((int) (Math.max(0.04D, sky.y) * 255), 0, 255) << 8
                | Mth.clamp((int) (Math.max(0.09D, sky.z) * 255), 0, 255);
        float appear = ReveReveil.ramp(waking, 4.5D, 6.0D);
        float horizon = -1.35F + 3.0F * rise;          // angle de la ligne, de sous les pieds au zénith

        int bands = 36, around = 48;
        for (int band = 0; band < bands; band++) {
            float low = -Mth.HALF_PI + Mth.PI * band / bands, high = -Mth.HALF_PI + Mth.PI * (band + 1) / bands;
            float a = Mth.clamp((horizon - low) / 0.45F, 0.0F, 1.0F);
            float b = Mth.clamp((horizon - high) / 0.45F, 0.0F, 1.0F);
            if (a <= 0.0F && b <= 0.0F) continue;
            dome(low, high, argb(255 * a * appear, rgb), argb(255 * b * appear, rgb), around);
        }
        // La ligne elle-même, chaude, comme un lever de soleil.
        float glow = appear * (1.0F - ReveReveil.ramp(waking, 8.0D, 10.0D));
        float line = Mth.clamp(horizon, -1.5F, 1.45F);
        dome(line - 0.10F, line, argb(0, 0xFFD9A0), argb(220 * glow, 0xFFE9C0), around);
        dome(line, line + 0.16F, argb(220 * glow, 0xFFE9C0), argb(0, 0xFFB070), around);
    }

    /** Bande d'une grande sphère autour de la caméra, entre deux angles au-dessus de l'horizon. */
    private void dome(float low, float high, int lowColor, int highColor, int around) {
        float radius = 40.0F;
        for (int i = 0; i < around; i++) {
            float a = i * Mth.TWO_PI / around, b = (i + 1) * Mth.TWO_PI / around;
            quad(sphere(a, low, radius), sphere(b, low, radius), sphere(b, high, radius), sphere(a, high, radius),
                    lowColor, lowColor, highColor, highColor);
        }
    }

    private static Vec3 sphere(float around, float elevation, float radius) {
        return new Vec3(Mth.cos(around) * Mth.cos(elevation) * radius, Mth.sin(elevation) * radius,
                Mth.sin(around) * Mth.cos(elevation) * radius);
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

    /** Traînée verticale au-dessus d'une étoile. */
    private void streakUp(float x, float y, float z, float half, float length, int color) {
        float ax = left.x * half * 0.6F, ay = left.y * half * 0.6F, az = left.z * half * 0.6F;
        int faded = color & 0x00FFFFFF;
        vertex(x - ax, y - ay, z - az, color);
        vertex(x + ax, y + ay, z + az, color);
        vertex(x, y + length, z, faded);
        vertex(x, y + length, z, faded);
        vertex(x, y + length, z, faded);
        vertex(x, y + length, z, faded);
        vertex(x + ax, y + ay, z + az, color);
        vertex(x - ax, y - ay, z - az, color);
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
