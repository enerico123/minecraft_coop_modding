package com.enerico.concert;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Le spectacle : lasers, lyres, stroboscopes, écran géant, fumée, jets, confettis.
 * Tout est calculé à partir du temps de la musique (aucun état conservé d'une image à l'autre) :
 * on peut donc sauter n'importe où dans le concert avec /concert seek.
 */
@EventBusSubscriber(modid = EnericoConcert.MOD_ID, value = Dist.CLIENT)
public final class ConcertRendu {
    // ----- le matériel (positions locales : x droite, y haut, z vers le public)
    private static final double[] LASER_HAUT_X = {-17.5, -12.5, -7.5, -2.5, 2.5, 7.5, 12.5, 17.5};
    private static final double[] LASER_SOL_X = {-19.0, -11.4, -3.8, 3.8, 11.4, 19.0};
    private static final double[] TOUR_X = {-25.0, 25.0};
    private static final double[] LYRE_HAUT_X = {-18, -14, -10, -6, -2, 2, 6, 10, 14, 18};
    private static final double[] LYRE_SOL_X = {-13, -6, 6, 13};
    private static final double[] STROBO_X = {-16, -11.5, -7, -2.5, 2.5, 7, 11.5, 16};
    private static final double Y_TRAVERSE = 13.2, Z_TRAVERSE = 2.0;
    private static final double LONGUEUR = 130.0;

    private ConcertRendu() {}

    // ------------------------------------------------------------------ état d'une image

    /** Tout ce qu'il faut savoir de l'instant t. */
    private static final class Etat {
        Spectacle sp;
        Spectacle.Scene sc;
        double t, tb, barre, locBarres, u;
        int motif, phraseBarre;
        float phase, kick, pulse, grave, medium, aigu;
        float intensite, tension, apparition, strobo, eclair;
        boolean salve;
        int accN, clapN;
        float accAge, accF, clapAge, clapF, hiE, leadP, leadC, bassP;
        final float[] c0 = new float[3];

        float[] couleur(int k, int i) {
            float[] out = new float[3];
            couleur(k, i, out);
            return out;
        }

        void couleur(int k, int i, float[] out) {
            double teinte;
            if (sc.arcEnCiel()) {
                teinte = (t * 16.0D + k * 41.0D + i * 11.0D) % 360.0D;
            } else {
                float[] pal = sc.palette();
                teinte = pal[Math.floorMod(motif + k, pal.length)];
            }
            if (teinte < 0.0D) {
                hsv(0.0D, 0.0D, 1.0D, out);
            } else {
                hsv(teinte, Math.max(0.40D, 1.0D - 0.60D * tension), 1.0D, out);
            }
        }
    }

    private static Etat calculer(Spectacle sp, double t) {
        Etat e = new Etat();
        e.sp = sp;
        e.t = t;
        e.sc = sp.scene(t);
        double temps = 60.0D / sp.bpm;
        e.tb = (t - sp.premierTemps) / temps;
        e.barre = Math.floor(e.tb / 4.0D);
        e.phraseBarre = Math.floorMod((int) e.barre, 8);
        e.phase = (float) (e.tb - Math.floor(e.tb));
        e.locBarres = Math.max(0.0D, (t - e.sc.debut()) / (temps * 4.0D));
        e.motif = (int) (e.locBarres / e.sc.motif());
        double duree = Math.max(0.5D, e.sc.fin() - e.sc.debut());
        double local = Mth.clamp((t - e.sc.debut()) / duree, 0.0D, 1.0D);
        e.tension = e.sc.montee() ? (float) (local * local * (3.0D - 2.0D * local)) : 0.0F;
        e.u = e.locBarres * 4.0D * e.sc.vitesse() * (1.0D + 0.5D * e.tension);

        e.grave = Math.max(Spectacle.tenu(0, t, 0.8F), Math.max(Spectacle.tenu(1, t, 0.8F), Spectacle.tenu(2, t, 0.8F)));
        e.medium = Math.max(Spectacle.tenu(3, t, 0.8F), Spectacle.tenu(4, t, 0.8F));
        e.aigu = Math.max(Spectacle.tenu(6, t, 0.8F), Spectacle.tenu(7, t, 0.8F));
        e.kick = (float) Math.pow(1.0D - e.phase, 2.6D);
        Spectacle.Evenement acc = Spectacle.accent(t), clap = Spectacle.clap(t);
        e.accN = acc.numero();
        e.accAge = (float) acc.age();
        e.accF = (float) acc.force();
        e.clapN = clap.numero();
        e.clapAge = (float) clap.age();
        e.clapF = (float) clap.force();
        e.hiE = Math.max(Spectacle.tenu(6, t, 0.8F), Spectacle.tenu(7, t, 0.8F));
        e.leadP = Spectacle.moyen(9, t, 4);
        e.leadC = Mth.clamp((Spectacle.moyen(10, t, 4) - 0.12F) / 0.4F, 0.0F, 1.0F);
        e.bassP = Spectacle.moyen(11, t, 4);
        // Le pouls : les basses et les accents de la musique, pas une grille arbitraire.
        e.pulse = Math.max(e.grave, eclat(e.accAge, 0.22F) * (0.5F + 0.5F * e.accF));

        e.apparition = (float) smooth(t / 2.5D);
        double eclair = 0.0D;
        for (Spectacle.Cue c : sp.cues) {
            double a = t - c.t();
            if (a < 0.0D || a > 4.0D) continue;
            if (c.type().equals("flash") && a < c.duree()) eclair = Math.max(eclair, Math.pow(1.0D - a / c.duree(), 2.0D));
            if (c.type().equals("salve") && a < c.duree()) e.salve = true;
        }
        e.eclair = (float) eclair;

        float base = (float) e.sc.intensite();
        if (e.sc.montee()) base = Mth.lerp(e.tension, 0.5F, 1.0F);
        e.intensite = (e.salve ? 1.0F : base) * (0.70F + 0.30F * e.pulse) * e.apparition;
        e.strobo = strobo(e);
        e.couleur(0, 0, e.c0);
        return e;
    }

    /** Une décroissance rapide : 1 à l'instant de l'événement, presque 0 après quelques durées. */
    static float eclat(double age, double duree) {
        return age < 0.0D ? 0.0F : (float) Math.exp(-age / duree);
    }

    /**
     * Le stroboscope part sur les claquements aigus et les accents forts de la musique
     * (jamais plus de stroboscopes_max_hz éclairs par seconde). Pendant les montées, il accélère.
     */
    private static float strobo(Etat e) {
        String mode = e.sc.strobo();
        if (e.salve) mode = "rafale";
        else if (e.sc.stroboFinPhrase() && e.phraseBarre == 7 && mode.equals("aucun")) mode = "accent";
        if (mode.equals("montee")) {
            mode = e.tension < 0.35F ? "accent" : e.tension < 0.7F ? "croche" : e.tension < 0.93F ? "double" : "rafale";
        }
        switch (mode) {
            case "accent":
                return Math.max(eclat(e.clapAge, 0.07D) * (0.6F + 0.4F * e.clapF),
                        e.accF > 0.7F ? eclat(e.accAge, 0.07D) : 0.0F);
            case "croche":
            case "double": {
                double hz = Math.min(e.sp.stroboHz, mode.equals("croche") ? 280.0D / 60.0D : 560.0D / 60.0D);
                double cycle = (e.t * hz) % 1.0D;
                return (float) Math.max(0.0D, 1.0D - cycle / 0.28D);
            }
            case "rafale": {
                double cycle = (e.t * Math.min(e.sp.stroboHz, 8.0D)) % 1.0D;
                return (float) Math.max(0.0D, 1.0D - cycle / 0.28D);
            }
            default:
                return 0.0F;
        }
    }

    // ------------------------------------------------------------------ point d'entrée

    @SubscribeEvent
    public static void rendu(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (!ConcertClient.actif()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().toString().equals(ConcertClient.dimension())) return;
        Spectacle sp = ConcertClient.spectacle();
        double t = ConcertClient.temps();
        if (t < -0.2D || t > sp.duree + 3.0D) return;

        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        Vec3 scene = ConcertClient.scene();
        double dist = cam.distanceTo(scene);
        if (dist > sp.porteeRendu) return;

        Etat e = calculer(sp, t);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource tampons = mc.renderBuffers().bufferSource();
        double fx = ConcertClient.faceX(), fz = ConcertClient.faceZ();

        // 1) La salle s'éteint : le monde est assombri et teinté de bleu nuit.
        double proche = smooth(1.0D - (dist - 110.0D) / 190.0D);
        float noir = (float) (sp.assombrissement * proche * e.apparition * fondu(sp, t));
        if (noir > 0.01F) {
            Pinceau p = new Pinceau(tampons.getBuffer(ConcertTypes.ASSOMBRIR), pose.last().pose(), cam, scene, fx, fz, camera);
            p.ecran(camera, 1.0F - 0.80F * noir, 1.0F - 0.78F * noir, 1.0F - 0.62F * noir, 1.0F);
            tampons.endBatch(ConcertTypes.ASSOMBRIR);
        }

        // 2) La structure de la scène.
        Pinceau solide = new Pinceau(tampons.getBuffer(ConcertTypes.SOLIDE), pose.last().pose(), cam, scene, fx, fz, camera);
        structure(solide, e);
        tampons.endBatch(ConcertTypes.SOLIDE);

        // 3) Toutes les lumières.
        Pinceau lumiere = new Pinceau(tampons.getBuffer(ConcertTypes.LUMIERE), pose.last().pose(), cam, scene, fx, fz, camera);
        int detail = dist < 90.0D ? 2 : 1;
        brume(lumiere, e, detail);
        ecranGeant(lumiere, e);
        lasers(lumiere, e);
        stroboscopes(lumiere, e);
        effets(lumiere, e);
        tampons.endBatch(ConcertTypes.LUMIERE);

        // 4) Les éclairs plein écran (atténués avec la distance).
        float proximite = (float) Mth.clamp(1.15D - (dist - 40.0D) / 90.0D, 0.12D, 1.0D);
        float flash = ConcertClient.stroboscopes() ? e.eclair * 0.55F + e.strobo * 0.20F : e.eclair * 0.25F;
        flash *= proximite * (float) fondu(sp, t);
        if (flash > 0.01F) {
            Pinceau p = new Pinceau(tampons.getBuffer(ConcertTypes.ECRAN), pose.last().pose(), cam, scene, fx, fz, camera);
            p.ecran(camera, 0.9F, 0.92F, 1.0F, Math.min(0.6F, flash));
            tampons.endBatch(ConcertTypes.ECRAN);
        }
    }

    /** Fondu de sortie après la fin de la musique. */
    private static double fondu(Spectacle sp, double t) {
        return smooth((sp.duree + 2.5D - t) / 2.5D);
    }

    // ------------------------------------------------------------------ la scène (solide)

    private static void structure(Pinceau p, Etat e) {
        float[] w = e.c0;
        float lum = 0.06F + 0.20F * e.intensite;
        float tr = 0.05F + w[0] * lum, tg = 0.05F + w[1] * lum, tb = 0.07F + w[2] * lum;

        p.boite(0, 0.5, -1.0, 46, 1.0, 17, 0.055F + w[0] * lum * 0.4F, 0.055F + w[1] * lum * 0.4F, 0.07F + w[2] * lum * 0.4F);
        p.boite(0, 9.5, -8.4, 31, 14, 0.5, 0.02F, 0.02F, 0.03F);
        p.boite(0, Y_TRAVERSE, Z_TRAVERSE, 44, 0.5, 0.5, tr, tg, tb);
        p.boite(0, 10.0, 3.0, 44, 0.4, 0.4, tr, tg, tb);
        p.boite(0, 16.6, -8.0, 36, 0.6, 0.6, tr, tg, tb);
        for (double x : new double[]{-22.0, 22.0}) {
            p.boite(x, 7.0, Z_TRAVERSE, 0.7, 14.0, 0.7, tr, tg, tb);
            p.boite(x * 0.8, 8.5, -8.0, 0.7, 17.0, 0.7, tr, tg, tb);
        }
        // Enceintes, qui gonflent avec les basses
        double pompe = 1.0D + 0.035D * e.grave;
        for (double x : new double[]{-29.0, 29.0}) {
            for (int r = 0; r < 4; r++) {
                p.boite(x, 2.2 + r * 3.7, 2.0, 3.4 * pompe, 3.5, 3.0 * pompe, 0.05F, 0.05F, 0.06F);
            }
        }
        p.boite(0, 1.9, -2.0, 7, 1.8, 2.4, 0.04F, 0.04F, 0.05F);
        for (double x : LASER_HAUT_X) p.boite(x, Y_TRAVERSE - 0.6, Z_TRAVERSE, 0.9, 0.7, 0.9, 0.03F, 0.03F, 0.04F);
        for (double x : LASER_SOL_X) p.boite(x, 1.3, 7.0, 0.9, 0.7, 0.9, 0.03F, 0.03F, 0.04F);
        for (double x : TOUR_X) p.boite(x, 2.0, 0.0, 1.0, 1.0, 1.0, 0.03F, 0.03F, 0.04F);
        for (double x : LYRE_HAUT_X) p.boite(x, 9.4, 3.0, 0.8, 1.0, 0.8, 0.04F, 0.04F, 0.05F);
        for (double x : LYRE_SOL_X) p.boite(x, 1.6, -4.0, 0.8, 1.0, 0.8, 0.04F, 0.04F, 0.05F);
        for (double x : STROBO_X) p.boite(x, 11.8, 3.0, 2.0, 1.0, 0.4, 0.08F, 0.08F, 0.09F);
    }

    // ------------------------------------------------------------------ fumée et lumières d'ambiance

    private static void brume(Pinceau p, Etat e, int detail) {
        float base = (float) (e.sc.brume() * e.sp.brume);
        float[] c = e.c0;
        float vie = 0.25F + 0.75F * e.intensite;
        int n = detail == 2 ? 30 : 16;
        for (int i = 0; i < n; i++) {
            double h1 = hash(i, 1), h2 = hash(i, 2), h3 = hash(i, 3), h4 = hash(i, 4);
            double x = -36.0D + 72.0D * h1 + 3.5D * Math.sin(e.t * 0.11D + i);
            double z = -12.0D + 58.0D * h2 + 3.5D * Math.cos(e.t * 0.09D + i * 1.7D);
            double y = 1.0D + 10.0D * h3 + 0.8D * Math.sin(e.t * 0.2D + i * 2.3D);
            float a = 0.040F * base * vie * e.apparition;
            p.halo(x, y, z, 8.0D + 9.0D * h4, 0.35F + c[0] * 0.55F, 0.38F + c[1] * 0.50F, 0.45F + c[2] * 0.50F, a, 8);
        }
        // Nappe basse qui court sur le sol
        for (int i = 0; i < 6; i++) {
            double x = -30.0D + 12.0D * i + 2.0D * Math.sin(e.t * 0.15D + i);
            p.tache(x, 0.9, 16.0D + 8.0D * Math.sin(i * 1.9D + e.t * 0.05D), 17.0D,
                    0.4F + c[0] * 0.5F, 0.4F + c[1] * 0.5F, 0.5F + c[2] * 0.5F, 0.06F * base * vie * e.apparition);
        }
        // Lumières d'ambiance qui colorent la scène
        for (int i = 0; i < 7; i++) {
            double x = -21.0D + 7.0D * i;
            float[] ci = e.couleur(i, 2);
            p.halo(x, 8.0, -6.5, 9.5, ci[0], ci[1], ci[2], 0.12F * e.intensite * (0.6F + 0.6F * e.grave), 10);
        }
        p.tache(0, 1.05, 9.0, 24.0, c[0], c[1], c[2], 0.09F * e.intensite);
    }

    // ------------------------------------------------------------------ écran géant

    private static void ecranGeant(Pinceau p, Etat e) {
        String motif = choix(e.sc.ecrans(), e.motif);
        if (motif.equals("noir")) return;
        int cols = 30, rows = 12;
        float vie = 0.30F + 0.70F * e.intensite;
        double tb = e.tb;
        float[] rgb = new float[3];
        double base = e.sc.arcEnCiel() ? e.t * 20.0D : paletteTeinte(e, 0);
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                double teinte = base + c * 4.0D + r * 3.0D;
                double v = 0.0D;
                switch (motif) {
                    case "spectre" -> {
                        double band = c * 7.0D / (cols - 1);
                        int b0 = (int) band;
                        float niveau = Mth.lerp((float) (band - b0), Spectacle.tenu(b0, e.t, 0.75F),
                                Spectacle.tenu(Math.min(7, b0 + 1), e.t, 0.75F));
                        double haut = Math.pow(niveau, 0.8D) * rows;
                        v = r < haut ? 1.0D : (r < haut + 1.0D ? 0.55D : 0.07D);
                        teinte = (e.sc.arcEnCiel() ? 200.0D : paletteTeinte(e, 0)) + r * 14.0D;
                    }
                    case "pulse" -> {
                        double d = Math.hypot(c - (cols - 1) / 2.0D, (r - (rows - 1) / 2.0D) * 1.8D);
                        double anneau = e.accAge * 30.0D;
                        v = Math.exp(-Math.pow(d - anneau, 2.0D) / 5.0D) + 0.10D + 0.35D * eclat(e.accAge, 0.2D) * Math.exp(-d / 8.0D);
                    }
                    case "tunnel" -> {
                        double d = Math.max(Math.abs(c - (cols - 1) / 2.0D) / 1.7D, Math.abs(r - (rows - 1) / 2.0D));
                        v = 0.5D + 0.5D * Math.sin(d * 1.15D - tb * 2.6D);
                        v = v * v;
                    }
                    case "arc" -> {
                        v = 0.45D + 0.45D * Math.sin(r * 0.5D + tb * 1.1D + c * 0.15D);
                        teinte = c * 9.0D + tb * 25.0D;
                    }
                    case "damier" -> {
                        boolean on = (c / 3 + r / 3 + e.accN) % 2 == 0;
                        v = on ? 0.95D : 0.06D;
                        teinte += e.accN * 40.0D;
                    }
                    default -> v = 0.0D;
                }
                if (v < 0.03D) continue;
                hsv(teinte % 360.0D, e.sc.arcEnCiel() || motif.equals("arc") ? 0.9D : 0.75D, 1.0D, rgb);
                p.cellule(-14.5 + c, 4.5 + r, -7.9, 0.9, 0.9, rgb[0], rgb[1], rgb[2], (float) Math.min(1.0D, v) * 0.85F * vie);
            }
        }
        p.halo(0, 10, -7.0, 17.0, e.c0[0], e.c0[1], e.c0[2], 0.10F * vie, 12);
    }

    private static double paletteTeinte(Etat e, int k) {
        float[] pal = e.sc.palette();
        if (pal.length == 0) return 200.0D;
        float h = pal[Math.floorMod(e.motif + k, pal.length)];
        return h < 0.0F ? 200.0D : h;
    }

    // ------------------------------------------------------------------ lasers : une identité par instrument

    private static void lasers(Pinceau p, Etat e) {
        String couches = e.sc.couches();
        if (e.intensite <= 0.003F || couches.isEmpty()) return;
        if (couches.indexOf('A') >= 0) formations(p, e);
        if (couches.indexOf('B') >= 0) melodie(p, e);
        if (couches.indexOf('C') >= 0) basse(p, e);
        if (couches.indexOf('E') >= 0) tours(p, e);
        if (couches.indexOf('D') >= 0) lyres(p, e);
    }

    private static String choix(List<String> liste, int i) {
        return liste.get(Math.floorMod(i, liste.size()));
    }

    /**
     * Couche A : les lasers du haut forment une figure qui SAUTE à chaque accent de la musique
     * (un éclair de lumière, puis la figure reste en place jusqu'au prochain).
     */
    private static void formations(Pinceau p, Etat e) {
        float[] c = new float[3];
        float flash = eclat(e.accAge, 0.22D) * (0.5F + 0.5F * e.accF);
        float I = e.intensite * (0.50F + 0.50F * flash);
        for (int k = 0; k < LASER_HAUT_X.length; k++) {
            double px = LASER_HAUT_X[k];
            String nom = choix(e.sc.poses(), e.accN + (k % 2));
            for (int j = 0; j < 3; j++) {
                double[] d = pose(nom, px, k, j, e);
                e.couleur(k, j, c);
                p.faisceau(px, Y_TRAVERSE - 0.9, Z_TRAVERSE, d[0], d[1], d[2], LONGUEUR, c[0], c[1], c[2], I, 0.085D);
            }
            e.couleur(k, 0, c);
            p.halo(px, Y_TRAVERSE - 0.9, Z_TRAVERSE, 0.9D + 0.7D * flash, c[0], c[1], c[2], 0.5F * I, 6);
        }
    }

    /** Direction (locale) du faisceau j (0..2) d'un boîtier du haut, pour une figure donnée. */
    private static double[] pose(String nom, double px, int k, int j, Etat e) {
        double sg = px >= 0 ? 1.0D : -1.0D;
        double jj = j - 1.0D;
        double derive = 0.04D * Math.sin(e.u * 0.5D + k);
        switch (nom) {
            case "v": return Pinceau.sph(sg * (0.14D + 0.22D * (j + 1)) + derive, -0.30D + 0.05D * jj);
            case "x": return Pinceau.sph(-sg * (0.14D + 0.20D * (j + 1)) + derive, -0.28D + 0.06D * jj);
            case "eventail": return Pinceau.sph(jj * 0.34D + derive, -0.26D + 0.04D * sg * jj);
            case "large": return Pinceau.sph((k - 3.5D) * 0.17D + jj * 0.04D + derive, -0.16D + jj * 0.05D);
            case "ciel": return Pinceau.sph(sg * 0.08D * (j + 1) + derive, 0.95D + jj * 0.14D);
            case "croix_ciel": return Pinceau.sph(-sg * (0.20D + 0.12D * j), 0.70D + jj * 0.10D);
            case "bas": return Pinceau.sph(jj * 0.10D + derive, -0.75D + 0.05D * jj);
            case "converge": {
                double tx = jj * 1.2D, ty = 15.0D - 5.0D * e.tension, tz = 28.0D;
                return new double[]{tx - px, ty - (Y_TRAVERSE - 0.9D), tz - Z_TRAVERSE};
            }
            default: return Pinceau.sph(derive + jj * 0.05D, -0.34D + 0.04D * jj);
        }
    }

    /** Couche B : la mélodie. Deux fois trois faisceaux dont la hauteur suit la note jouée. */
    private static void melodie(Pinceau p, Etat e) {
        if (e.leadC <= 0.02F) return;
        float[] c = new float[3];
        double hauteur = -0.22D + e.leadP * 0.95D;
        for (int k = 3; k <= 4; k++) {
            double px = LASER_HAUT_X[k];
            double sg = px >= 0 ? 1.0D : -1.0D;
            for (int j = 0; j < 3; j++) {
                double[] d = Pinceau.sph(sg * (0.10D + 0.14D * j), hauteur);
                if (e.sc.arcEnCiel()) {
                    hsv(e.leadP * 330.0D + j * 12.0D, 0.85D, 1.0D, c);
                } else {
                    double h = paletteTeinte(e, 0) + e.leadP * 70.0D + j * 8.0D;
                    hsv(h, 0.80D, 1.0D, c);
                }
                p.faisceau(px, Y_TRAVERSE - 0.9, Z_TRAVERSE, d[0], d[1], d[2], LONGUEUR, c[0], c[1], c[2],
                        e.intensite * e.leadC * 1.05F, 0.10D);
            }
            p.halo(px, Y_TRAVERSE - 0.9, Z_TRAVERSE, 1.2D, c[0], c[1], c[2], 0.5F * e.leadC * e.intensite, 6);
        }
    }

    /** Couche C : la basse. Les lasers du sol s'allongent et s'inclinent avec les graves. */
    private static void basse(Pinceau p, Etat e) {
        float[] c = new float[3];
        boolean lames = "bas".equals(e.sc.poses().get(0));
        float I = e.intensite * (0.25F + 0.95F * e.grave);
        int bascule = ((int) e.barre) % 2;
        for (int k = 0; k < LASER_SOL_X.length; k++) {
            double px = LASER_SOL_X[k];
            double sg = px >= 0 ? 1.0D : -1.0D;
            e.couleur(k + 20, 0, c);
            if (lames) {
                // Lames horizontales qui tournent : l'angle avance avec la hauteur de la basse.
                for (int j = 0; j < 3; j++) {
                    double cap = e.u * 0.45D * (k % 2 == 0 ? 1.0D : -1.0D) + e.bassP * 2.2D + j * 2.0944D;
                    double[] d = Pinceau.sph(cap, 0.05D);
                    p.faisceau(px, 1.7D, 7.0D, d[0], d[1], d[2], LONGUEUR, c[0], c[1], c[2], I, 0.085D);
                }
            } else {
                for (int j = 0; j < 2; j++) {
                    double[] d = Pinceau.sph((bascule == 0 ? sg : -sg) * (0.10D + 0.22D * j), 0.30D + e.bassP * 0.75D);
                    p.faisceau(px, 1.7D, 7.0D, d[0], d[1], d[2], LONGUEUR, c[0], c[1], c[2], I, 0.085D);
                }
            }
            p.halo(px, 1.7D, 7.0D, 0.9D + 0.8D * e.grave, c[0], c[1], c[2], 0.45F * I, 6);
        }
    }

    /** Couche E : deux tours verticales qui s'écartent avec la basse. */
    private static void tours(Pinceau p, Etat e) {
        float[] c = new float[3];
        float I = e.intensite * (0.45F + 0.75F * e.grave);
        for (int k = 0; k < TOUR_X.length; k++) {
            double sg = TOUR_X[k] >= 0 ? 1.0D : -1.0D;
            for (int j = 0; j < 3; j++) {
                double ecart = 0.06D + 0.10D * j + 0.25D * e.bassP;
                double[] d = cone(0.0D, Math.PI / 2.0D - 0.05D, ecart, (j * 2.0944D) + e.u * 0.3D * sg);
                e.couleur(k + 4, j, c);
                p.faisceau(TOUR_X[k], 2.6D, 0.0D, d[0], d[1], d[2], LONGUEUR, c[0], c[1], c[2], I, 0.10D);
            }
        }
    }

    /** Un point d'un cône : axe (cap, pente), demi-ouverture alpha, tour phi. */
    private static double[] cone(double cap, double pente, double alpha, double phi) {
        double[] a = Pinceau.sph(cap, pente);
        double ux = -a[2], uy = 0.0D, uz = a[0];
        double l = Math.sqrt(ux * ux + uz * uz);
        if (l < 1.0E-6D) {
            ux = 1.0D;
            uz = 0.0D;
            l = 1.0D;
        }
        ux /= l;
        uz /= l;
        double vx = a[1] * uz - a[2] * uy, vy = a[2] * ux - a[0] * uz, vz = a[0] * uy - a[1] * ux;
        double ca = Math.cos(alpha), sa = Math.sin(alpha), cp = Math.cos(phi), sp = Math.sin(phi);
        return new double[]{
                a[0] * ca + (ux * cp + vx * sp) * sa,
                a[1] * ca + (uy * cp + vy * sp) * sa,
                a[2] * ca + (uz * cp + vz * sp) * sa};
    }

    /**
     * Couche D : les lyres. Elles changent de cible à chaque claquement aigu de la musique,
     * et leur éclat suit les aigus. Dans les passages doux, elles balaient le ciel lentement.
     */
    private static void lyres(Pinceau p, Etat e) {
        float[] c = new float[3];
        boolean doux = e.sc.strobo().equals("aucun") && e.sc.intensite() < 0.6D;
        float flash = eclat(e.clapAge, 0.18D) * (0.5F + 0.5F * e.clapF);
        for (int k = 1; k < LYRE_HAUT_X.length; k += 2) {
            double px = LYRE_HAUT_X[k], py = 8.8D, pz = 3.0D;
            double[] d;
            if (doux) {
                d = Pinceau.sph(0.5D * Math.sin(e.u * 0.18D + k), 0.95D + 0.25D * Math.sin(e.u * 0.23D + k * 0.7D));
            } else {
                int n = e.clapN + k * 3;
                double tx = 22.0D * Math.sin(hash(n, 50) * 6.28D);
                double ty = 3.0D + 9.0D * hash(n, 51);
                double tz = 14.0D + 26.0D * hash(n, 52);
                d = new double[]{tx - px, ty - py, tz - pz};
            }
            e.couleur(k + 2, 0, c);
            float I = e.intensite * (0.25F + 0.55F * e.hiE + 0.6F * flash);
            p.cone(px, py, pz, d[0], d[1], d[2], 80.0D, 1.8D, c[0], c[1], c[2], I);
            p.halo(px, py, pz, 0.8D, c[0], c[1], c[2], 0.5F * I, 6);
            double n = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
            double dy = d[1] / n;
            if (dy < -0.03D) {
                double tt = py / -dy;
                if (tt < 110.0D) {
                    p.tache(px + d[0] / n * tt, 0.06, pz + d[2] / n * tt, 1.0D + tt * 0.06D, c[0], c[1], c[2], 0.5F * I);
                }
            }
        }
    }

    // ------------------------------------------------------------------ stroboscopes

    private static void stroboscopes(Pinceau p, Etat e) {
        if (e.strobo <= 0.02F && e.eclair <= 0.02F) return;
        float force = ConcertClient.stroboscopes() ? e.strobo : 0.0F;
        float f = Math.max(force, e.eclair);
        boolean alterne = e.sc.strobo().equals("croche") || e.sc.strobo().equals("double");
        for (int i = 0; i < STROBO_X.length; i++) {
            // Une moitié sur deux s'allume en alternance sur les croches.
            float gain = alterne && (i + (int) Math.floor(e.tb * 2.0D)) % 2 == 0 ? 0.55F : 1.0F;
            p.halo(STROBO_X[i], 11.8, 3.6, 3.4D + 4.0D * f, 0.95F, 0.97F, 1.0F, 0.85F * f * gain, 8);
            p.cellule(STROBO_X[i], 11.8, 3.25, 1.7, 0.8, 1.0F, 1.0F, 1.0F, f * gain);
        }
        p.halo(-8, 5.0, 8.0, 5.0, 1.0F, 0.95F, 0.85F, 0.55F * f, 8);
        p.halo(8, 5.0, 8.0, 5.0, 1.0F, 0.95F, 0.85F, 0.55F * f, 8);
    }

    // ------------------------------------------------------------------ jets, étincelles, confettis

    private static void effets(Pinceau p, Etat e) {
        for (Spectacle.Cue cue : e.sp.cues) {
            double a = e.t - cue.t();
            if (a < 0.0D) continue;
            switch (cue.type()) {
                case "co2" -> {
                    if (a < 3.2D) jets(p, e, a);
                }
                case "etincelles" -> {
                    if (a < 2.8D) etincelles(p, a);
                }
                case "confettis" -> {
                    if (a < 13.0D) confettis(p, a);
                }
                default -> { }
            }
        }
    }

    private static void jets(Pinceau p, Etat e, double a) {
        float[] c = e.c0;
        for (int j = 0; j < 8; j++) {
            double x = -21.0D + 6.0D * j;
            for (int i = 0; i < 12; i++) {
                double age = a - i * 0.09D - hash(j, 20) * 0.1D;
                if (age < 0.0D || age > 2.5D) continue;
                double h = 24.0D * (1.0D - Math.exp(-age * 1.45D));
                double deriv = (hash(i + j * 12, 21) - 0.5D) * 2.4D * age;
                float al = 0.19F * (float) Math.pow(1.0D - age / 2.5D, 1.3D);
                p.halo(x + deriv, 1.2D + h, 9.0D + (hash(i, 22) - 0.5D) * 1.5D * age, 1.3D + age * 3.0D,
                        0.75F + c[0] * 0.25F, 0.8F + c[1] * 0.2F, 0.9F + c[2] * 0.1F, al, 6);
            }
        }
    }

    private static void etincelles(Pinceau p, double a) {
        for (int f = 0; f < 6; f++) {
            double fx0 = -15.0D + 6.0D * f;
            for (int i = 0; i < 34; i++) {
                double v = 9.0D + 9.0D * hash(i + f * 40, 30);
                double vx = (hash(i + f * 40, 31) - 0.5D) * 7.0D, vz = (hash(i + f * 40, 32) - 0.5D) * 7.0D;
                double age = a - hash(i + f * 40, 33) * 0.25D;
                if (age < 0.0D || age > 2.2D) continue;
                double y = 1.5D + v * age - 7.0D * age * age;
                if (y < 0.1D) continue;
                float al = 0.9F * (float) (1.0D - age / 2.2D);
                p.halo(fx0 + vx * age, y, 8.0D + vz * age, 0.28D, 1.0F, 0.72F, 0.28F, al, 4);
            }
        }
    }

    private static void confettis(Pinceau p, double a) {
        float[] c = new float[3];
        for (int i = 0; i < 240; i++) {
            double h = hash(i, 40);
            double vy = 1.3D + 1.8D * hash(i, 41);
            double age = a - hash(i, 42) * 1.2D;
            if (age < 0.0D) continue;
            double y = 10.0D + 17.0D * h - vy * age;
            if (y < 0.3D) continue;
            double x = -27.0D + 54.0D * hash(i, 43) + 2.0D * Math.sin(age * 1.7D + i);
            double z = 40.0D * hash(i, 44) + 1.5D * Math.cos(age * 1.3D + i * 0.7D);
            hsv(hash(i, 45) * 360.0D, 0.85D, 1.0D, c);
            double battement = Math.abs(Math.cos(age * 4.0D + i));
            p.paillette(p.lp(x, y, z), 0.12D + 0.11D * battement, age * 3.0D + i, c[0], c[1], c[2], 0.95F);
        }
    }

    // ------------------------------------------------------------------ utilitaires

    static double smooth(double x) {
        double c = Mth.clamp(x, 0.0D, 1.0D);
        return c * c * (3.0D - 2.0D * c);
    }

    /** Un « hasard » reproductible : mêmes valeurs à chaque image, pour chaque numéro. */
    static double hash(int i, int graine) {
        double v = Math.sin(i * 12.9898D + graine * 78.233D) * 43758.5453D;
        return v - Math.floor(v);
    }

    static void hsv(double h, double s, double v, float[] out) {
        double hh = ((h % 360.0D) + 360.0D) % 360.0D / 60.0D;
        int i = (int) hh;
        double f = hh - i;
        double p = v * (1.0D - s), q = v * (1.0D - s * f), t = v * (1.0D - s * (1.0D - f));
        double r, g, b;
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        out[0] = (float) r;
        out[1] = (float) g;
        out[2] = (float) b;
    }
}
