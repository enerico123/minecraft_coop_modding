package com.enerico.concert;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;

import net.neoforged.fml.loading.FMLPaths;

/**
 * Le programme du concert : tempo, scènes, « cues » (effets ponctuels) et l'enveloppe de la musique
 * (9 canaux à 30 images/s, calculés à l'avance : 8 bandes de fréquences + les attaques).
 * Lu depuis le mod, ou depuis config/enerico_concert/concert.json s'il existe.
 */
final class Spectacle {
    /** Une partie du concert, avec son « identité » : couches actives, formations, couleurs. */
    record Scene(String nom, double debut, double fin, double intensite, String couches, List<String> poses,
                 List<String> ecrans, float[] palette, boolean arcEnCiel, int motif, String strobo,
                 boolean stroboFinPhrase, double brume, double vitesse, boolean montee, boolean flashPhrase) {}

    /** Un effet ponctuel. */
    record Cue(double t, String type, double duree) {}

    static final int CANAUX = 13;         // 8 bandes, attaques, mélodie (hauteur, netteté), basse (hauteur, netteté)
    static final double IMAGES = 30.0;    // images d'enveloppe par seconde

    private static final String BUILT_IN = "/data/enerico_concert/concert_timeline.json";
    private static final String ENVELOPPE = "/data/enerico_concert/concert_enveloppe.bin";
    private static final String EVENEMENTS = "/data/enerico_concert/concert_evenements.json";
    private static double[][] accents, claps;   // {temps[], force[]}
    private static byte[] enveloppe;

    final double bpm;
    final double premierTemps;
    final double duree;
    final double decalageAudio;
    final double porteeRendu;
    final double porteeSon;
    final double assombrissement;
    final double stroboHz;
    final double brume;
    final List<Scene> scenes;
    final List<Cue> cues;

    private Spectacle(JsonObject r) {
        bpm = num(r, "bpm", 140.0);
        premierTemps = num(r, "premier_temps", 0.0);
        duree = num(r, "duree", 222.0);
        decalageAudio = num(r, "decalage_audio", 0.0);
        porteeRendu = num(r, "portee_rendu", 300.0);
        porteeSon = num(r, "portee_son", 165.0);
        assombrissement = num(r, "assombrissement", 0.75);
        stroboHz = num(r, "stroboscopes_max_hz", 9.5);
        brume = num(r, "brume", 1.0);
        scenes = new ArrayList<>();
        for (JsonElement e : r.getAsJsonArray("scenes")) {
            JsonObject s = e.getAsJsonObject();
            List<Float> teintes = new ArrayList<>();
            if (s.has("palette")) {
                for (JsonElement h : s.getAsJsonArray("palette")) teintes.add(h.getAsFloat());
            }
            float[] palette = new float[teintes.size()];
            for (int i = 0; i < palette.length; i++) palette[i] = teintes.get(i);
            scenes.add(new Scene(str(s, "nom", "?"), num(s, "debut", 0), num(s, "fin", 0), num(s, "intensite", 0.5),
                    str(s, "couches", "ABCD"), liste(s, "poses", "parallele"), liste(s, "ecrans", "spectre"),
                    palette, bool(s, "arc_en_ciel", false) || palette.length == 0, (int) Math.max(1, num(s, "motif", 2)),
                    str(s, "strobo", "aucun"), bool(s, "strobo_fin_phrase", false), num(s, "brume", 1.0),
                    num(s, "vitesse", 1.0), bool(s, "montee", false), bool(s, "flash_phrase", false)));
        }
        cues = new ArrayList<>();
        if (r.has("cues")) {
            for (JsonElement e : r.getAsJsonArray("cues")) {
                JsonObject c = e.getAsJsonObject();
                cues.add(new Cue(num(c, "t", 0), str(c, "type", "flash"), num(c, "duree", 0.6)));
            }
        }
    }

    // ------------------------------------------------------------------ lecture

    static Path fichierConfig() {
        return FMLPaths.CONFIGDIR.get().resolve(EnericoConcert.MOD_ID).resolve("concert.json");
    }

    static Spectacle charger() {
        JsonObject racine = JsonParser.parseString(integre()).getAsJsonObject();
        Path fichier = fichierConfig();
        if (Files.exists(fichier)) {
            try {
                JsonParser.parseString(Files.readString(fichier, StandardCharsets.UTF_8)).getAsJsonObject()
                        .entrySet().forEach(entree -> racine.add(entree.getKey(), entree.getValue()));
            } catch (IOException | RuntimeException e) {
                LogUtils.getLogger().error("{} illisible, programme d'origine utilisé", fichier, e);
            }
        }
        return new Spectacle(racine);
    }

    /** Durée seulement (pour le serveur). */
    static double dureeTotale() {
        return charger().duree;
    }

    private static String integre() {
        try (InputStream in = Spectacle.class.getResourceAsStream(BUILT_IN)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | NullPointerException e) {
            throw new IllegalStateException("Programme du concert introuvable", e);
        }
    }

    private static synchronized byte[] enveloppe() {
        if (enveloppe == null) {
            try (InputStream in = Spectacle.class.getResourceAsStream(ENVELOPPE)) {
                enveloppe = in.readAllBytes();
            } catch (IOException | NullPointerException e) {
                LogUtils.getLogger().error("Enveloppe de la musique introuvable", e);
                enveloppe = new byte[CANAUX * 2];
            }
        }
        return enveloppe;
    }

    // ------------------------------------------------------------------ requêtes

    /** Niveau (0..1) d'un canal de l'enveloppe à l'instant t, interpolé. */
    static float env(int canal, double t) {
        byte[] d = enveloppe();
        int images = d.length / CANAUX;
        double f = Math.max(0.0, t) * IMAGES;
        int i = (int) f;
        if (i >= images - 1) return (d[(images - 1) * CANAUX + canal] & 0xFF) / 255.0F;
        float k = (float) (f - i);
        float a = (d[i * CANAUX + canal] & 0xFF) / 255.0F;
        float b = (d[(i + 1) * CANAUX + canal] & 0xFF) / 255.0F;
        return a + (b - a) * k;
    }

    /** Comme env, mais avec une retombée lente : le « maintien du pic » des vumètres. */
    static float tenu(int canal, double t, float retombee) {
        float meilleur = 0.0F;
        float poids = 1.0F;
        for (int k = 0; k < 7; k++) {
            meilleur = Math.max(meilleur, env(canal, t - k / IMAGES) * poids);
            poids *= retombee;
        }
        return meilleur;
    }

    // ------------------------------------------------------------------ événements de la musique

    private static synchronized void chargerEvenements() {
        if (accents != null) return;
        try (InputStream in = Spectacle.class.getResourceAsStream(EVENEMENTS)) {
            JsonObject o = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            accents = tableau(o.getAsJsonArray("accents"));
            claps = tableau(o.getAsJsonArray("claps"));
        } catch (IOException | NullPointerException e) {
            LogUtils.getLogger().error("Événements de la musique introuvables", e);
            accents = new double[][]{{}, {}};
            claps = new double[][]{{}, {}};
        }
    }

    private static double[][] tableau(JsonArray liste) {
        double[][] r = new double[2][liste.size()];
        for (int i = 0; i < liste.size(); i++) {
            r[0][i] = liste.get(i).getAsJsonArray().get(0).getAsDouble();
            r[1][i] = liste.get(i).getAsJsonArray().get(1).getAsDouble();
        }
        return r;
    }

    /** Un événement sonore : combien se sont déjà produits, depuis combien de temps le dernier, et sa force. */
    record Evenement(int numero, double age, double force) {}

    private static Evenement dernier(double[][] tab, double t) {
        double[] temps = tab[0];
        int lo = 0, hi = temps.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (temps[mid] <= t) lo = mid + 1; else hi = mid;
        }
        if (lo == 0) return new Evenement(0, 99.0D, 0.0D);
        return new Evenement(lo, t - temps[lo - 1], tab[1][lo - 1]);
    }

    /** Les accents marquants du morceau (frappes, coups de synthé). */
    static Evenement accent(double t) {
        chargerEvenements();
        return dernier(accents, t);
    }

    /** Les claquements aigus (caisse claire, claps). */
    static Evenement clap(double t) {
        chargerEvenements();
        return dernier(claps, t);
    }

    /** Un canal lissé sur quelques images (les hauteurs de notes sont un peu nerveuses). */
    static float moyen(int canal, double t, int images) {
        float somme = 0.0F;
        for (int k = 0; k < images; k++) somme += env(canal, t - k / IMAGES);
        return somme / images;
    }

    Scene scene(double t) {
        Scene courante = scenes.get(0);
        for (Scene s : scenes) {
            if (s.debut() <= t) courante = s;
        }
        return courante;
    }

    // ------------------------------------------------------------------ JSON

    private static double num(JsonObject o, String k, double def) {
        return o.has(k) ? o.get(k).getAsDouble() : def;
    }

    private static boolean bool(JsonObject o, String k, boolean def) {
        return o.has(k) ? o.get(k).getAsBoolean() : def;
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) ? o.get(k).getAsString() : def;
    }

    private static List<String> liste(JsonObject o, String k, String def) {
        List<String> out = new ArrayList<>();
        if (o.has(k)) {
            JsonArray a = o.getAsJsonArray(k);
            for (JsonElement e : a) out.add(e.getAsString());
        }
        if (out.isEmpty()) out.add(def);
        return out;
    }
}
