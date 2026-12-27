package com.enerico.coffeeshop.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.enerico.coffeeshop.EnericoCoffeeShop;
import com.enerico.coffeeshop.Produit;
import com.enerico.coffeeshop.SmokeOptions;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Fabrique la fumée à l'écran. Un souffle n'est pas un bloc : c'est un FLUX qui sort de la bouche pendant
 * ~1 seconde, dans la direction du regard (il suit la tête si on la tourne).
 */
@EventBusSubscriber(modid = EnericoCoffeeShop.MOD_ID, value = Dist.CLIENT)
public final class FumeeClient {
    private static final class Souffle {
        final int entite;
        final Produit produit;
        final float force;
        final int duree;
        int age;
        float reste;     // reliquat de particules non encore émises (nombres fractionnaires)

        Souffle(int entite, Produit produit, float force) {
            this.entite = entite;
            this.produit = produit;
            this.force = force;
            this.duree = 12 + Math.round(12 * force);
        }
    }

    private static final List<Souffle> SOUFFLES = new ArrayList<>();

    private FumeeClient() {}

    public static void demarrerSouffle(int idEntite, Produit produit, float force) {
        SOUFFLES.add(new Souffle(idEntite, produit, force));
    }

    /** Position de la bouche, un peu devant et sous le regard (visible en vue à la première personne). */
    private static Vec3 bouche(LivingEntity e, Vec3 regard) {
        return e.getEyePosition().add(regard.scale(0.40)).add(0, -0.20, 0);
    }

    /** Petite volute fine qui monte de la braise pendant l'inspiration. */
    public static void volute(Entity entite, Produit produit) {
        if (!(entite instanceof LivingEntity vivant) || !(entite.level() instanceof ClientLevel niveau)) return;
        Vec3 regard = vivant.getLookAngle();
        Vec3 droite = regard.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 p = vivant.getEyePosition().add(regard.scale(0.55)).add(droite.scale(0.18)).add(0, -0.22, 0);
        niveau.addParticle(new SmokeOptions(produit.ordinal(), 0.15f, 1.0f),
                p.x, p.y, p.z, regard.x * 0.004, 0.012, regard.z * 0.004);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel niveau = mc.level;
        if (niveau == null) {
            SOUFFLES.clear();
            return;
        }
        Iterator<Souffle> it = SOUFFLES.iterator();
        while (it.hasNext()) {
            Souffle s = it.next();
            Entity e = niveau.getEntity(s.entite);
            if (!(e instanceof LivingEntity vivant) || !vivant.isAlive() || s.age >= s.duree) {
                it.remove();
                continue;
            }
            Vec3 regard = vivant.getLookAngle();
            Vec3 b = bouche(vivant, regard);
            float avancement = s.age / (float) s.duree;
            // Quand on se voit soi-même à la première personne, la fumée est près de la caméra : plus petite. Les autres voient un souffle un peu plus généreux.
            float echelle = (vivant == mc.player && mc.options.getCameraType().isFirstPerson()) ? 0.55f : 1.3f;

            // Nombre de particules ce tick : le début du souffle est le plus dense.
            float parTick = s.produit.fumeeNombre * s.force / s.duree * (1.5f - avancement);
            s.reste += parTick;
            int n = (int) s.reste;
            s.reste -= n;

            for (int i = 0; i < n; i++) {
                double ecart = 0.16 + 0.10 * avancement;               // le jet s'ouvre un peu
                Vec3 dir = regard.add(
                        (niveau.random.nextDouble() - 0.5) * 2 * ecart,
                        (niveau.random.nextDouble() - 0.5) * 2 * ecart + 0.02,
                        (niveau.random.nextDouble() - 0.5) * 2 * ecart);
                double vitesse = s.produit.fumeeVitesse * (1.15 - 0.55 * avancement) * (0.7 + niveau.random.nextDouble() * 0.6);
                Vec3 v = dir.normalize().scale(vitesse);
                double bruit = 0.05;
                niveau.addParticle(new SmokeOptions(s.produit.ordinal(), s.force, echelle),
                        b.x + (niveau.random.nextDouble() - 0.5) * bruit,
                        b.y + (niveau.random.nextDouble() - 0.5) * bruit,
                        b.z + (niveau.random.nextDouble() - 0.5) * bruit,
                        v.x, v.y, v.z);
            }
            s.age++;
        }
    }
}
