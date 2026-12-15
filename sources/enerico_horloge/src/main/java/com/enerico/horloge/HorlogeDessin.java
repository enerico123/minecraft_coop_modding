package com.enerico.horloge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Géométrie de l'horloge. Tout est repéré en coordonnées de cadran : angle en degrés depuis 12 h
 * (sens horaire vu d'en dessous), rayon en blocs, et « relief » vers le spectateur (vers le bas).
 */
final class HorlogeDessin {
    static final RenderType SOLID = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "textures/entity/blanc.png"));

    private static final int GOLD = 0xFFD9A63A;
    private static final int GOLD_LIGHT = 0xFFFFDC7A;
    private static final int BRONZE = 0xFF7A5524;
    private static final int NIGHT = 0xFF0D0A1C;
    private static final int VIOLET = 0xFF2C1E52;
    private static final int IVORY = 0xFFF4EBD3;
    private static final int CRIMSON = 0xFFB3202E;
    private static final int LIT = 0xFF9FF4FF;
    private static final String[] ROMAN =
            {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};

    private final float time;        // âge en ticks
    private final float since;       // ticks depuis le dernier coup
    private final float depart;      // ticks depuis le départ, -1 avant
    private final int beat;
    private final boolean finalBeat;
    private final float scale;       // apparition et disparition
    private final float spin;        // tours supplémentaires des anneaux (arrivée, départ)
    private final float cx, cy, cz, groundY;
    private final float back;        // degrés parcourus à l'envers par la grande aiguille
    private final float tremble;     // hésitation des aiguilles, en degrés
    private final Rewind rewind;

    /** Ce que le rembobinage ajoute au dessin (tout à zéro, et pulse à -1, en phase 1). */
    record Rewind(float turns, float tremble, float speed, float pulse, float vibration) {}
    private final float rightX, rightZ, upX, upZ;

    private PoseStack.Pose pose;
    private VertexConsumer out;
    private boolean solid;

    HorlogeDessin(HorlogePayload s, float partial, double x, double y, double z, double groundY,
                  Rewind rewind) {
        this.rewind = rewind;
        this.back = rewind.turns() * 360.0F;
        this.tremble = rewind.tremble();
        // Pendant la fin, le temps de l'horloge est arrêté.
        this.time = s.departAge() < 0 ? s.age() + partial : s.age() - s.departAge();
        this.since = s.beatAge() + partial;
        this.depart = s.departAge() < 0 ? -1.0F : s.departAge() + partial;
        this.beat = s.beat();
        this.finalBeat = beat >= HorlogeEvenement.TOTAL_BEATS;

        float arrive = Mth.clamp(time / 24.0F, 0.0F, 1.0F);
        float grow = 1.0F + 2.7F * cube(arrive - 1.0F) + 1.7F * square(arrive - 1.0F);   // dépasse un peu
        float spinning = 260.0F * cube(1.0F - arrive);
        // Implosion : un léger sursaut, puis une contraction de plus en plus rapide jusqu'au point.
        float u = implosion();
        if (u > 0.0F) {
            spinning += 1080.0F * u * u * u;     // trois tours entiers : midi reste midi
            grow *= (1.0F + 0.09F * Mth.sin(Math.min(1.0F, u / 0.2F) * Mth.PI)) * (1.0F - u * u * u);
        }
        this.scale = Math.max(0.001F, grow);
        this.spin = spinning;

        // Recul du cadran à chaque coup.
        float thud = beat > 0 ? Mth.sin(since * 0.7F) * (float) Math.exp(-since * 0.18F) : 0.0F;
        float shiver = rewind.vibration();
        this.cx = (float) x + Mth.sin(time * 4.1F) * shiver;
        this.cy = (float) y - thud * (finalBeat ? 3.5F : 1.6F) + Mth.sin(time * 5.3F) * shiver * 0.6F;
        this.cz = (float) z + Mth.cos(time * 3.7F) * shiver;
        this.groundY = (float) groundY;

        float yaw = s.yaw() * Mth.DEG_TO_RAD;
        this.rightX = -Mth.cos(yaw);
        this.rightZ = -Mth.sin(yaw);
        this.upX = Mth.sin(yaw);
        this.upZ = -Mth.cos(yaw);
    }

    // ------------------------------------------------------------------ parties opaques

    void solide(PoseStack.Pose pose, VertexConsumer out) {
        this.pose = pose;
        this.out = out;
        this.solid = true;

        // Fond du cadran : nuit violette.
        ring(0, 26, -1.0F, VIOLET, VIOLET, 72);
        ring(26, 62, -1.0F, VIOLET, NIGHT, 72);

        // Couronne extérieure épaisse, et ses dents qui avancent d'un cran à chaque coup.
        band(62, 70, 2.5F, GOLD, BRONZE);
        band(58.5F, 60, 0.6F, BRONZE, BRONZE);
        float notch = notches() * 7.5F + spin - back * 0.25F;
        for (int i = 0; i < 48; i++) {
            float a = i * 7.5F + notch;
            sector(70, 75.5F, a - 2.2F, a + 2.2F, 1.0F, i % 4 == 0 ? GOLD_LIGHT : GOLD);
        }
        for (int i = 0; i < 24; i++) disc(66, i * 15.0F + 7.5F, 1.3F, 3.2F, GOLD_LIGHT);

        // Minutes.
        for (int i = 0; i < 60; i++) {
            stroke(i * 6.0F, 55, 58, i % 5 == 0 ? 1.1F : 0.44F, 0.4F, IVORY);
        }

        // Anneau intérieur qui tourne à l'envers.
        band(36, 38.5F, 1.4F, GOLD, BRONZE);
        for (int i = 0; i < 12; i++) disc(37.25F, i * 30.0F - notches() * 15.0F - spin * 1.5F + back * 0.4F, 1.7F, 2.4F, IVORY);

        // Rouages apparents.
        gear(-135, 19, 11, 14, notches() * 24.0F + spin * 2 - back * 0.5F, 0.2F);
        gear(125, 21, 8, 11, -notches() * 33.0F - spin * 2 + back * 0.8F, 0.5F);
        gear(20, 17, 7, 10, notches() * 40.0F + spin * 2 - back, 0.8F);

        // Chiffres romains.
        for (int i = 0; i < 12; i++) numeral(i, isLit(i) ? LIT : GOLD_LIGHT);

        // Aiguilles : la petite rejoint la grande à minuit, au TAHHH.
        hand(-30.0F + 5.0F * notches() + spin - back / 12.0F - tremble, 30, 3.6F, 4.0F, GOLD, BRONZE);
        hand(bigHandDeg() - back + tremble, 54, 2.6F, 5.0F, IVORY, CRIMSON);

        // Moyeu.
        ring(0, 6.5F, 6.0F, GOLD_LIGHT, GOLD, 24);
        wall(6.5F, 0.0F, 6.0F, BRONZE, 24);
        ring(0, 2.6F, 6.4F, CRIMSON, CRIMSON, 16);
    }

    // ------------------------------------------------------------------ lumières (additives)

    void lumiere(PoseStack.Pose pose, VertexConsumer out) {
        this.pose = pose;
        this.out = out;
        this.solid = false;

        float pulse = beat > 0 ? (float) Math.exp(-since * 0.12F) : 0.0F;
        float power = finalBeat ? 1.0F : beat / (float) HorlogeEvenement.TOTAL_BEATS;

        // Halo tout autour.
        ring(70, 88 + 8 * pulse, 0.0F, argb(70 + 110 * pulse, 0xFFB347), 0x00FF8A2A, 72);
        ring(34, 36, 1.8F, 0x008FD8FF, argb(60 + 120 * power, 0x8FD8FF), 48);

        // Chiffres allumés.
        for (int i = 0; i < 12; i++) {
            if (isLit(i)) disc(50, i * 30.0F, 9.0F, 2.6F, argb(110, 0x5AD8FF));
        }
        disc(0, 0, 14.0F + 6 * pulse, 6.6F, argb(90 + 140 * pulse, 0xFFD98A));

        // Onde de choc sur le cadran et au sol à chaque coup.
        if (beat > 0 && since < 26.0F && depart < 0.0F) {
            float u = since / 26.0F;
            float ease = 1.0F - square(1.0F - u);
            float reach = finalBeat ? 190.0F : 115.0F;
            int rgb = finalBeat ? 0xFFF0C0 : 0x9FE8FF;
            int color = argb(210 * (1.0F - u), rgb);
            ring(ease * reach, ease * reach + (finalBeat ? 14 : 6), 3.0F, rgb, color, 72);
            groundWave(ease * (finalBeat ? 90.0F : 45.0F), color);
        }

        // Grands rayons au TAHHH.
        if (finalBeat) {
            float fade = Mth.clamp(1.0F - since / 120.0F, 0.0F, 1.0F);
            int bright = argb(120 * fade, 0xFFD070);
            for (int i = 0; i < 16; i++) {
                float a = i * 22.5F + since * 0.6F;
                quad(point(a - 1.2F, 68, -1.5F), point(a + 1.2F, 68, -1.5F),
                        point(a + 4.0F, 150, -1.5F), point(a - 4.0F, 150, -1.5F),
                        bright, bright, 0x00FFD070, 0x00FFD070);
            }
        }

        // Colonne de lumière entre le totem et le cadran.
        float width = (0.5F + 1.6F * power + 2.5F * pulse) * Math.min(1.0F, scale);
        beam(width, argb(150, 0xFFF4D0));
        beam(width * 3.0F, argb(50, 0xFFB347));

        trails();

        // Anneaux de lumière qui partent de l'horloge, au rythme des pulsations.
        if (rewind.pulse() >= 0.0F) {
            float u = rewind.pulse();
            float inner = 70.0F + 110.0F * u;
            int color = argb(150 * (1.0F - u), 0xB48CFF);
            ring(inner, inner + 7.0F, 2.0F, 0x00B48CFF, color, 72);
            disc(0, 0, 20.0F + 20.0F * u, 7.0F, argb(120 * (1.0F - u), 0xC9A8FF));
        }

        float u = implosion();
        if (u > 0.0F) suction(u);
    }

    private float implosion() {
        return Mth.clamp(depart / HorlogeEvenement.DEPART_TICKS, 0.0F, 1.0F);
    }

    /**
     * La lumière et la pluie aspirées vers le centre. Tout est dessiné à taille réelle (divisée par
     * « scale »), alors que l'horloge elle-même rétrécit.
     */
    private void suction(float u) {
        // Des centaines de traits de lumière qui tombent en spirale vers le centre, de tous les côtés.
        for (int i = 0; i < 420; i++) {
            float delay = noise(i, 1) * 0.55F;
            float p = (u - delay) / (1.0F - delay);
            if (p <= 0.0F || p >= 1.0F) continue;
            float dy = noise(i, 2) * 2.0F - 1.0F;
            float flat = Mth.sqrt(Math.max(0.0F, 1.0F - dy * dy));
            float around = noise(i, 3) * Mth.TWO_PI + p * p * 5.0F;      // tout tourne dans le même sens
            float head = (70.0F + noise(i, 4) * 140.0F) * (1.0F - p * p);
            float length = 4.0F + 55.0F * p;
            int rgb = i % 5 == 0 ? 0xFFD98A : i % 3 == 0 ? 0xB48CFF : 0xD8ECFF;
            int color = argb(235 * Math.min(1.0F, p * 4.0F), rgb);
            float half = 0.25F + 0.5F * noise(i, 5);
            float[] from = orbit(around, flat, dy, head);
            for (int k = 1; k <= 3; k++) {       // trois morceaux pour une traînée courbe
                float[] to = orbit(around - k * 0.22F * p, flat, dy, head + length * k / 3.0F);
                int near = fade(color, 1.0F - (k - 1) / 3.0F), far = fade(color, 1.0F - k / 3.0F);
                blade(from, to, half, near, far);
                from = to;
            }
        }

        // Ondes de choc à l'envers : elles se referment au lieu de s'ouvrir.
        for (int i = 0; i < 3; i++) {
            float p = u * 1.7F - i * 0.35F;
            if (p <= 0.0F || p >= 1.0F) continue;
            float radius = 210.0F * (1.0F - p * p) / scale;
            ring(radius, radius + (4.0F + 10.0F * p) / scale, 2.0F / scale,
                    argb(220 * p, 0xEAF4FF), 0x007FB8FF, 72);
        }

        // Le cœur, de plus en plus blanc et intense.
        disc(0, 0, (3.0F + 15.0F * u) / scale, 8.0F / scale, argb(255 * u, 0xFFFFFF));
        disc(0, 0, (18.0F + 40.0F * u * (1.0F - u)) / scale, 7.5F / scale, argb(170 * u, 0x9FCBFF));

        // Juste avant le « TK- » : deux éclats en croix.
        float flare = Mth.clamp((u - 0.82F) / 0.18F, 0.0F, 1.0F);
        if (flare > 0.0F) {
            float length = 150.0F * flare / scale, half = 1.6F * (1.0F - flare * 0.7F) / scale;
            for (int i = 0; i < 4; i++) {
                float a = i * 90.0F;
                quad(local(a, -half, 0, 9.0F / scale), local(a, half, 0, 9.0F / scale),
                        local(a, 0.05F, length, 9.0F / scale), local(a, -0.05F, length, 9.0F / scale),
                        0xFFFFFFFF, 0xFFFFFFFF, 0x00CFE4FF, 0x00CFE4FF);
            }
        }
    }

    /** Point autour du centre de l'horloge, à taille réelle. */
    private float[] orbit(float around, float flat, float dy, float radius) {
        return new float[] {cx + Mth.cos(around) * flat * radius, cy + dy * radius, cz + Mth.sin(around) * flat * radius};
    }

    /** Morceau de traînée, fait de deux lames croisées pour être vu de partout. */
    private void blade(float[] from, float[] to, float half, int near, int far) {
        float dx = to[0] - from[0], dz = to[2] - from[2];
        float flat = Mth.sqrt(dx * dx + dz * dz) + 1.0E-4F;
        float ax = -dz / flat * half, az = dx / flat * half;
        quad(new float[] {from[0] - ax, from[1], from[2] - az}, new float[] {from[0] + ax, from[1], from[2] + az},
                new float[] {to[0] + ax, to[1], to[2] + az}, new float[] {to[0] - ax, to[1], to[2] - az},
                near, near, far, far);
        quad(new float[] {from[0], from[1] - half, from[2]}, new float[] {from[0], from[1] + half, from[2]},
                new float[] {to[0], to[1] + half, to[2]}, new float[] {to[0], to[1] - half, to[2]},
                near, near, far, far);
    }

    private static int fade(int color, float amount) {
        return argb((color >>> 24) * amount, color & 0x00FFFFFF);
    }

    /** Hasard stable : la même valeur à chaque image pour le trait numéro « i ». */
    private static float noise(int i, int salt) {
        float v = Mth.sin(i * 12.9898F + salt * 78.233F) * 43758.547F;
        return v - Mth.floor(v);
    }

    // ------------------------------------------------------------------ éléments

    /** Traînées derrière les aiguilles quand elles tournent vite. */
    private void trails() {
        float strength = Mth.clamp((rewind.speed() - 0.4F) / 2.5F, 0.0F, 1.0F);
        if (strength <= 0.0F) return;
        float big = bigHandDeg() - back;
        float small = -30.0F + 5.0F * notches() - back / 12.0F;
        float step = Math.min(14.0F, rewind.speed() * 4.0F);    // l'aiguille recule : la traînée est devant
        for (int i = 1; i <= 10; i++) {
            float fade = strength * (1.0F - i / 11.0F);
            ghost(big + i * step, 54, 2.6F, 5.3F, argb(150 * fade, 0xC9D8FF));
            ghost(small + i * step / 6.0F, 30, 3.6F, 4.3F, argb(110 * fade, 0xFFD98A));
        }
    }

    private void ghost(float angle, float length, float half, float relief, int color) {
        quad(local(angle, -half * 0.8F, 8, relief), local(angle, half * 0.8F, 8, relief),
                local(angle, half * 0.55F, length, relief), local(angle, -half * 0.55F, length, relief), color);
    }

    /** Nombre de crans avancés, avec l'à-coup et son léger retour. */
    private float notches() {
        if (beat == 0) return 0.0F;
        return beat - 1 + jerk(finalBeat ? 22.0F : 10.0F, 0.18F);
    }

    private float jerk(float duration, float overshoot) {
        float t = Mth.clamp(since / duration, 0.0F, 1.0F);
        if (t < 0.35F) return (1.0F - cube(1.0F - t / 0.35F)) * (1.0F + overshoot);
        float u = (t - 0.35F) / 0.65F;
        return 1.0F + overshoot * (1.0F - u * u * (3.0F - 2.0F * u));
    }

    /** La grande aiguille part à 6 h et arrive à 12 h, 30 degrés par coup. */
    private float bigHandDeg() {
        if (beat == 0) return 180.0F + spin;
        return 180.0F + 30.0F * (beat - 1 + jerk(finalBeat ? 22.0F : 10.0F, finalBeat ? 0.35F : 0.17F)) + spin;
    }

    /** Les chiffres 7 à 11 s'allument au passage de l'aiguille ; au TAHHH, ils s'allument tous. */
    private boolean isLit(int hour) {
        if (finalBeat) return true;
        return hour >= 7 && hour <= 6 + beat;
    }

    private void numeral(int hour, int color) {
        String text = ROMAN[hour];
        float angle = hour * 30.0F;
        float total = 0.0F;
        for (char c : text.toCharArray()) total += c == 'I' ? 2.2F : 4.6F;
        float x = -total / 2.0F;
        for (char c : text.toCharArray()) {
            float w = c == 'I' ? 2.2F : 4.6F;
            float mid = x + w / 2.0F;
            if (c == 'I') {
                line(angle, mid, -4, mid, 4, color);
            } else if (c == 'V') {
                line(angle, mid - 1.8F, 4, mid, -4, color);
                line(angle, mid + 1.8F, 4, mid, -4, color);
            } else {
                line(angle, mid - 1.8F, -4, mid + 1.8F, 4, color);
                line(angle, mid + 1.8F, -4, mid - 1.8F, 4, color);
            }
            x += w;
        }
    }

    /** Trait d'un chiffre, dans le repère local du chiffre (posé à 49 blocs du centre). */
    private void line(float angle, float x1, float y1, float x2, float y2, int color) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = Mth.sqrt(dx * dx + dy * dy);
        float nx = -dy / len * 0.6F, ny = dx / len * 0.6F;
        float relief = 1.6F;
        quad(local(angle, x1 + nx, 49 + y1 + ny, relief), local(angle, x1 - nx, 49 + y1 - ny, relief),
                local(angle, x2 - nx, 49 + y2 - ny, relief), local(angle, x2 + nx, 49 + y2 + ny, relief), color);
    }

    /** Aiguille effilée avec contrepoids et losange près de la pointe. */
    private void hand(float angle, float length, float half, float relief, int color, int core) {
        quad(local(angle, -half, -13, relief), local(angle, half, -13, relief),
                local(angle, half * 0.55F, length, relief), local(angle, -half * 0.55F, length, relief), color);
        quad(local(angle, -half * 0.3F, -8, relief + 0.2F), local(angle, half * 0.3F, -8, relief + 0.2F),
                local(angle, half * 0.15F, length - 4, relief + 0.2F),
                local(angle, -half * 0.15F, length - 4, relief + 0.2F), core);
        diamond(angle, length - 9, half * 2.1F, 6, relief + 0.1F, color);
        diamond(angle, length + 2, half, 5, relief + 0.1F, color);
        disc(13, angle + 180.0F, half * 1.8F, relief + 0.1F, color);
        disc(13, angle + 180.0F, half * 0.8F, relief + 0.3F, core);
    }

    private void diamond(float angle, float at, float half, float tall, float relief, int color) {
        quad(local(angle, 0, at - tall, relief), local(angle, half, at, relief),
                local(angle, 0, at + tall, relief), local(angle, -half, at, relief), color);
    }

    private void gear(float angle, float distance, float radius, int teeth, float turn, float relief) {
        float[] c = point(angle, distance, relief);
        float[] spokes = point(angle, distance, relief + 0.12F);   // étagés pour éviter le scintillement
        float[] hub = point(angle, distance, relief + 0.24F);
        for (int i = 0; i < teeth; i++) {
            float a = turn + i * 360.0F / teeth;
            float w = 120.0F / teeth;
            quad(around(c, a - w, radius * 0.62F), around(c, a + w, radius * 0.62F),
                    around(c, a + w * 0.7F, radius), around(c, a - w * 0.7F, radius), BRONZE);
            quad(around(c, a - 180.0F / teeth, radius * 0.5F), around(c, a + 180.0F / teeth, radius * 0.5F),
                    around(c, a + 180.0F / teeth, radius * 0.72F), around(c, a - 180.0F / teeth, radius * 0.72F),
                    BRONZE);
        }
        for (int i = 0; i < 4; i++) {
            float a = turn + i * 90.0F;
            quad(around(spokes, a - 90, radius * 0.07F), around(spokes, a + 90, radius * 0.07F),
                    around(spokes, a + 7, radius * 0.6F), around(spokes, a - 7, radius * 0.6F), GOLD);
        }
        for (int i = 0; i < 8; i++) {
            quad(hub, around(hub, i * 45.0F, radius * 0.2F), around(hub, i * 45.0F + 22.5F, radius * 0.2F),
                    around(hub, i * 45.0F + 45.0F, radius * 0.2F), GOLD);
        }
    }

    /** Disque ; en mode lumière, il s'estompe vers le bord. */
    private void disc(float distance, float angle, float radius, float relief, int color) {
        float[] c = point(angle, distance, relief);
        int edge = solid ? color : color & 0x00FFFFFF;
        for (int i = 0; i < 16; i += 2) {
            quad(c, around(c, i * 22.5F, radius), around(c, (i + 1) * 22.5F, radius),
                    around(c, (i + 2) * 22.5F, radius), color, edge, edge, edge);
        }
    }

    private void ring(float inner, float outer, float relief, int innerColor, int outerColor, int steps) {
        float step = 360.0F / steps;
        for (int i = 0; i < steps; i++) {
            float a = i * step, b = a + step;
            quad(point(a, inner, relief), point(b, inner, relief), point(b, outer, relief), point(a, outer, relief),
                    innerColor, innerColor, outerColor, outerColor);
        }
    }

    private void wall(float radius, float low, float high, int color, int steps) {
        float step = 360.0F / steps;
        for (int i = 0; i < steps; i++) {
            float a = i * step, b = a + step;
            quad(point(a, radius, low), point(b, radius, low), point(b, radius, high), point(a, radius, high), color);
        }
    }

    /** Anneau en relief : dessus et deux flancs. */
    private void band(float inner, float outer, float relief, int top, int side) {
        ring(inner, outer, relief, top, top, 72);
        wall(inner, -1.0F, relief, side, 72);
        wall(outer, -1.0F, relief, side, 72);
    }

    private void sector(float inner, float outer, float a, float b, float relief, int color) {
        quad(point(a, inner, relief), point(b, inner, relief),
                point(b - 0.6F, outer, relief), point(a + 0.6F, outer, relief), color);
    }

    private void stroke(float angle, float from, float to, float width, float relief, int color) {
        quad(local(angle, -width / 2, from, relief), local(angle, width / 2, from, relief),
                local(angle, width / 2, to, relief), local(angle, -width / 2, to, relief), color);
    }

    private void groundWave(float radius, int color) {
        float y = groundY + 0.3F;
        int faded = color & 0x00FFFFFF;
        float ex = radius + 3.0F;
        for (int i = 0; i < 64; i++) {
            float a = i * Mth.TWO_PI / 64, b = (i + 1) * Mth.TWO_PI / 64;
            quad(new float[] {cx + Mth.cos(a) * radius, y, cz + Mth.sin(a) * radius},
                    new float[] {cx + Mth.cos(b) * radius, y, cz + Mth.sin(b) * radius},
                    new float[] {cx + Mth.cos(b) * ex, y, cz + Mth.sin(b) * ex},
                    new float[] {cx + Mth.cos(a) * ex, y, cz + Mth.sin(a) * ex},
                    faded, faded, color, color);
        }
    }

    private void beam(float half, int color) {
        int faded = color & 0x00FFFFFF;
        float top = cy - 7.0F;
        for (int i = 0; i < 4; i++) {
            float a = i * Mth.HALF_PI / 2.0F + time * 0.03F;
            float dx = Mth.cos(a) * half, dz = Mth.sin(a) * half;
            quad(new float[] {cx - dx, groundY, cz - dz}, new float[] {cx + dx, groundY, cz + dz},
                    new float[] {cx + dx, top, cz + dz}, new float[] {cx - dx, top, cz - dz},
                    color, color, faded, faded);
        }
    }

    // ------------------------------------------------------------------ repères et sommets

    private float[] world(float right, float up, float relief) {
        return new float[] {
                cx + (rightX * right + upX * up) * scale,
                cy - relief * scale,
                cz + (rightZ * right + upZ * up) * scale};
    }

    private float[] point(float angle, float radius, float relief) {
        float a = angle * Mth.DEG_TO_RAD;
        return world(Mth.sin(a) * radius, Mth.cos(a) * radius, relief);
    }

    /** Point dans un repère tourné de « angle » : x en travers, y vers l'extérieur. */
    private float[] local(float angle, float x, float y, float relief) {
        float a = angle * Mth.DEG_TO_RAD;
        float sin = Mth.sin(a), cos = Mth.cos(a);
        return world(x * cos + y * sin, -x * sin + y * cos, relief);
    }

    /** Point autour d'un centre déjà placé sur le cadran. */
    private float[] around(float[] center, float angle, float radius) {
        float a = angle * Mth.DEG_TO_RAD;
        float right = Mth.sin(a) * radius * scale, up = Mth.cos(a) * radius * scale;
        return new float[] {center[0] + rightX * right + upX * up, center[1], center[2] + rightZ * right + upZ * up};
    }

    private void quad(float[] a, float[] b, float[] c, float[] d, int color) {
        quad(a, b, c, d, color, color, color, color);
    }

    private void quad(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd) {
        vertex(a, ca);
        vertex(b, cb);
        vertex(c, cc);
        vertex(d, cd);
        if (!solid) {       // les lumières sont visibles des deux côtés
            vertex(d, cd);
            vertex(c, cc);
            vertex(b, cb);
            vertex(a, ca);
        }
    }

    private void vertex(float[] p, int color) {
        VertexConsumer v = out.addVertex(pose, p[0], p[1], p[2]).setColor(color);
        if (solid) {
            // Normale fixe vers le haut : les couleurs restent celles choisies, sans ombrage.
            v.setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(0.0F, 1.0F, 0.0F);
        }
    }

    private static int argb(float alpha, int rgb) {
        return Mth.clamp((int) alpha, 0, 255) << 24 | rgb;
    }

    private static float square(float v) {
        return v * v;
    }

    private static float cube(float v) {
        return v * v * v;
    }
}
