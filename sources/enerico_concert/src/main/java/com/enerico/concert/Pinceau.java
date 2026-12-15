package com.enerico.concert;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

/**
 * Dessine des formes colorées autour de la scène. Les coordonnées « locales » sont celles de la scène :
 * x vers la droite du public, y vers le haut, z vers le public. Tout est converti en
 * coordonnées relatives à la caméra (ce que Minecraft attend à ce stade du rendu).
 */
final class Pinceau {
    /** Un vecteur, sans fioritures. */
    record V(double x, double y, double z) {
        V add(V o) { return new V(x + o.x, y + o.y, z + o.z); }
        V sub(V o) { return new V(x - o.x, y - o.y, z - o.z); }
        V mul(double k) { return new V(x * k, y * k, z * k); }
        double dot(V o) { return x * o.x + y * o.y + z * o.z; }
        V cross(V o) { return new V(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }
        double len() { return Math.sqrt(x * x + y * y + z * z); }
        V norm() {
            double l = len();
            return l < 1.0E-9D ? new V(0, 1, 0) : new V(x / l, y / l, z / l);
        }
    }

    private final VertexConsumer vc;
    private final Matrix4f m;
    private final double ox, oy, oz;      // origine de la scène, relative à la caméra
    private final double fx, fz;          // « devant » de la scène (vers le public)
    private final double rx, rz;          // « droite » du public
    private final V droiteCam, hautCam;   // axes de l'écran, pour les halos

    /** Rayon d'élargissement des faisceaux avec la distance : ils restent visibles de loin. */
    private static final double AUREOLE = 0.0032D;

    Pinceau(VertexConsumer vc, Matrix4f m, Vec3 camera, Vec3 scene, double faceX, double faceZ, Camera cam) {
        this.vc = vc;
        this.m = m;
        this.ox = scene.x - camera.x;
        this.oy = scene.y - camera.y;
        this.oz = scene.z - camera.z;
        this.fx = faceX;
        this.fz = faceZ;
        this.rx = faceZ;
        this.rz = -faceX;
        Vector3f gauche = cam.getLeftVector();
        Vector3f haut = cam.getUpVector();
        this.droiteCam = new V(-gauche.x, -gauche.y, -gauche.z);
        this.hautCam = new V(haut.x, haut.y, haut.z);
    }

    // ------------------------------------------------------------------ repères

    V lp(double x, double y, double z) {
        return new V(ox + rx * x + fx * z, oy + y, oz + rz * x + fz * z);
    }

    V ld(double x, double y, double z) {
        return new V(rx * x + fx * z, y, rz * x + fz * z);
    }

    /** Direction locale à partir d'un cap (0 = vers le public, positif = vers la droite) et d'une inclinaison. */
    static double[] sph(double cap, double pente) {
        double c = Math.cos(pente);
        return new double[]{Math.sin(cap) * c, Math.sin(pente), Math.cos(cap) * c};
    }

    // ------------------------------------------------------------------ sommets

    private void s(V p, float r, float g, float b, float a) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }

    void quad(V a, V b, V c, V d, float r, float g, float bl, float aa, float ab, float ac, float ad) {
        s(a, r, g, bl, aa);
        s(b, r, g, bl, ab);
        s(c, r, g, bl, ac);
        s(d, r, g, bl, ad);
    }

    // ------------------------------------------------------------------ lumière

    /** Un ruban tourné vers la caméra, brillant au centre et transparent sur les bords. */
    void ruban(V a, V b, double wa, double wb, float r, float g, float bl, float aa, float ab) {
        V d = b.sub(a);
        V sa = d.cross(a);
        V sb = d.cross(b);
        if (sa.len() < 1.0E-9D || sb.len() < 1.0E-9D) return;
        sa = sa.norm().mul(wa + a.len() * AUREOLE * (wa * 12.0D + 0.3D));
        sb = sb.norm().mul(wb + b.len() * AUREOLE * (wb * 12.0D + 0.3D));
        V la = a.sub(sa), ra = a.add(sa), lb = b.sub(sb), rb = b.add(sb);
        quad(la, a, b, lb, r, g, bl, 0.0F, aa, ab, 0.0F);
        quad(a, ra, rb, b, r, g, bl, aa, 0.0F, 0.0F, ab);
    }

    /** Un faisceau laser : cœur blanc, halo coloré, voile large. Les directions sont locales. */
    void faisceau(double px, double py, double pz, double dx, double dy, double dz, double longueur,
                  float r, float g, float b, float intensite, double largeur) {
        if (intensite <= 0.003F) return;
        V a = lp(px, py, pz);
        V fin = a.add(ld(dx, dy, dz).norm().mul(longueur));
        float blanc = 0.45F;
        float cr = r + (1.0F - r) * blanc, cg = g + (1.0F - g) * blanc, cb = b + (1.0F - b) * blanc;
        ruban(a, fin, largeur * 4.5D, largeur * 5.0D, r, g, b, 0.08F * intensite, 0.04F * intensite);
        ruban(a, fin, largeur * 2.2D, largeur * 2.4D, r, g, b, 0.30F * intensite, 0.17F * intensite);
        ruban(a, fin, largeur * 0.8D, largeur * 0.9D, cr, cg, cb, 1.0F * Math.min(1.0F, intensite * 1.2F), 0.62F * intensite);
    }

    /** Le faisceau large d'une lyre : un cône qui s'évase. */
    void cone(double px, double py, double pz, double dx, double dy, double dz, double longueur,
              double evasement, float r, float g, float b, float intensite) {
        if (intensite <= 0.003F) return;
        V a = lp(px, py, pz);
        V fin = a.add(ld(dx, dy, dz).norm().mul(longueur));
        ruban(a, fin, 0.12D, evasement, r, g, b, 0.20F * intensite, 0.06F * intensite);
        ruban(a, fin, 0.07D, evasement * 0.55D, r, g, b, 0.30F * intensite, 0.10F * intensite);
        float cr = r + (1.0F - r) * 0.6F, cg = g + (1.0F - g) * 0.6F, cb = b + (1.0F - b) * 0.6F;
        ruban(a, fin, 0.04D, evasement * 0.2D, cr, cg, cb, 0.65F * intensite, 0.2F * intensite);
    }

    /** Une nappe : un éventail plein de lumière entre deux faisceaux. Dirs = directions locales. */
    void nappe(double px, double py, double pz, double[][] dirs, double longueur,
               float r, float g, float b, float intensite) {
        V a = lp(px, py, pz);
        V prev = a.add(ld(dirs[0][0], dirs[0][1], dirs[0][2]).norm().mul(longueur));
        for (int j = 1; j < dirs.length; j++) {
            V cur = a.add(ld(dirs[j][0], dirs[j][1], dirs[j][2]).norm().mul(longueur));
            quad(a, prev, cur, a, r, g, b, 0.30F * intensite, 0.07F * intensite, 0.07F * intensite, 0.30F * intensite);
            prev = cur;
        }
    }

    /** Un halo rond, doux, tourné vers la caméra. */
    void halo(V c, double rayon, float r, float g, float b, float a, int segments) {
        if (a <= 0.002F) return;
        V[] anneau = new V[segments + 1];
        V[] milieu = new V[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double an = i * 2.0D * Math.PI / segments;
            V dirAn = droiteCam.mul(Math.cos(an)).add(hautCam.mul(Math.sin(an)));
            anneau[i] = c.add(dirAn.mul(rayon));
            milieu[i] = c.add(dirAn.mul(rayon * 0.42D));
        }
        for (int i = 0; i < segments; i++) {
            quad(c, milieu[i], milieu[i + 1], c, r, g, b, a, a * 0.30F, a * 0.30F, a);
            quad(milieu[i], anneau[i], anneau[i + 1], milieu[i + 1], r, g, b, a * 0.30F, 0.0F, 0.0F, a * 0.30F);
        }
    }

    void halo(double lx, double ly, double lz, double rayon, float r, float g, float b, float a, int segments) {
        halo(lp(lx, ly, lz), rayon, r, g, b, a, segments);
    }

    /** Une tache posée à plat sur le sol de la scène (y local = hauteur donnée). */
    void tache(double lx, double ly, double lz, double rayon, float r, float g, float b, float a) {
        if (a <= 0.002F) return;
        V c = lp(lx, ly, lz);
        int n = 12;
        V[] bord = new V[n + 1];
        for (int i = 0; i <= n; i++) {
            double an = i * 2.0D * Math.PI / n;
            bord[i] = lp(lx + Math.cos(an) * rayon, ly, lz + Math.sin(an) * rayon);
        }
        for (int i = 0; i < n; i++) {
            quad(c, bord[i], bord[i + 1], c, r, g, b, a, 0.0F, 0.0F, a);
        }
    }

    /** Une case de l'écran géant : un rectangle dans le plan z = constante. */
    void cellule(double lx, double ly, double lz, double largeur, double hauteur, float r, float g, float b, float a) {
        double w = largeur / 2.0D, h = hauteur / 2.0D;
        quad(lp(lx - w, ly - h, lz), lp(lx + w, ly - h, lz), lp(lx + w, ly + h, lz), lp(lx - w, ly + h, lz), r, g, b, a, a, a, a);
    }

    /** Un petit carré de confetti tourné vers la caméra. */
    void paillette(V c, double taille, double angle, float r, float g, float b, float a) {
        double co = Math.cos(angle) * taille, si = Math.sin(angle) * taille;
        V u = droiteCam.mul(co).add(hautCam.mul(si));
        V v = droiteCam.mul(-si).add(hautCam.mul(co));
        quad(c.sub(u).sub(v), c.add(u).sub(v), c.add(u).add(v), c.sub(u).add(v), r, g, b, a, a, a, a);
    }

    // ------------------------------------------------------------------ solides

    /** Une boîte alignée sur la scène, légèrement ombrée selon la face. */
    void boite(double cx, double cy, double cz, double sx, double sy, double sz, float r, float g, float b) {
        double x0 = cx - sx / 2, x1 = cx + sx / 2, y0 = cy - sy / 2, y1 = cy + sy / 2, z0 = cz - sz / 2, z1 = cz + sz / 2;
        V a = lp(x0, y0, z0), bb = lp(x1, y0, z0), c = lp(x1, y1, z0), d = lp(x0, y1, z0);
        V e = lp(x0, y0, z1), f = lp(x1, y0, z1), gg = lp(x1, y1, z1), h = lp(x0, y1, z1);
        face(d, c, gg, h, r, g, b, 1.0F);      // dessus
        face(a, bb, f, e, r, g, b, 0.35F);     // dessous
        face(e, f, gg, h, r, g, b, 0.82F);     // face vers le public
        face(a, bb, c, d, r, g, b, 0.55F);     // dos
        face(a, e, h, d, r, g, b, 0.68F);      // côté gauche
        face(bb, f, gg, c, r, g, b, 0.68F);    // côté droit
    }

    private void face(V a, V b, V c, V d, float r, float g, float bl, float k) {
        quad(a, b, c, d, r * k, g * k, bl * k, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ plein écran

    /** Un rectangle devant la caméra qui couvre tout l'écran. */
    void ecran(Camera cam, float r, float g, float b, float a) {
        Vector3f regard = cam.getLookVector();
        V c = new V(regard.x * 0.4D, regard.y * 0.4D, regard.z * 0.4D);
        V u = droiteCam.mul(3.5D), v = hautCam.mul(3.5D);
        quad(c.sub(u).sub(v), c.add(u).sub(v), c.add(u).add(v), c.sub(u).add(v), r, g, b, a, a, a, a);
    }
}
