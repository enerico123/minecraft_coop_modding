package com.enerico.coffeeshop.client;

import com.enerico.coffeeshop.Produit;
import com.enerico.coffeeshop.SmokeOptions;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;

/**
 * Un nuage de fumée : il apparaît vite, grossit en se diluant, monte doucement, tourne sur lui-même et
 * s'efface. Sa taille, sa couleur et sa durée viennent du produit fumé.
 */
public class FumeeParticule extends TextureSheetParticle {
    private final SpriteSet images;
    private final float tailleDepart;
    private final float opaciteMax;
    private final float rotation;

    protected FumeeParticule(ClientLevel niveau, double x, double y, double z, double vx, double vy, double vz,
                             SmokeOptions options, SpriteSet images) {
        super(niveau, x, y, z);
        Produit produit = Produit.parIndex(options.produit());
        if (produit == null) produit = Produit.CIGARETTE;
        float force = Mth.clamp(options.force(), 0.05f, 1.0f);

        this.images = images;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.lifetime = (int) (produit.fumeeVie * (0.75f + this.random.nextFloat() * 0.5f) * (0.6f + 0.4f * force));
        this.tailleDepart = produit.fumeeTaille * (0.75f + this.random.nextFloat() * 0.5f) * (0.55f + 0.45f * force) * options.echelle();
        this.quadSize = tailleDepart;
        this.opaciteMax = 0.42f + 0.28f * force;

        float v = 0.93f + this.random.nextFloat() * 0.07f;   // petites variations de teinte
        this.rCol = ((produit.fumeeCouleur >> 16) & 0xFF) / 255.0f * v;
        this.gCol = ((produit.fumeeCouleur >> 8) & 0xFF) / 255.0f * v;
        this.bCol = (produit.fumeeCouleur & 0xFF) / 255.0f * v;
        this.alpha = 0.0f;

        this.friction = 0.90f;
        this.gravity = -0.025f;          // gravité négative : la fumée MONTE
        this.hasPhysics = true;
        this.roll = this.random.nextFloat() * Mth.TWO_PI;
        this.oRoll = this.roll;
        this.rotation = (this.random.nextFloat() - 0.5f) * 0.07f;
        this.setSpriteFromAge(images);
    }

    @Override
    public void tick() {
        super.tick();   // déplacement, friction, âge, disparition en fin de vie
        if (this.removed) return;

        // légère turbulence
        this.xd += (this.random.nextFloat() - 0.5f) * 0.0035f;
        this.zd += (this.random.nextFloat() - 0.5f) * 0.0035f;
        this.yd += 0.0009f;

        this.oRoll = this.roll;
        this.roll += rotation;

        float t = this.age / (float) this.lifetime;
        float entree = Math.min(1.0f, this.age / 4.0f);                // apparition progressive
        this.alpha = opaciteMax * entree * (float) Math.pow(1.0f - t, 1.4);
        this.setSpriteFromAge(images);                                 // l'image se dilue avec l'âge
    }

    @Override
    public float getQuadSize(float partialTick) {
        float t = Mth.clamp((this.age + partialTick) / (float) this.lifetime, 0.0f, 1.0f);
        float grossit = 1.0f - (1.0f - t) * (1.0f - t);                // grossit vite puis ralentit
        return tailleDepart * (1.0f + 2.1f * grossit);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Fournisseur implements ParticleProvider<SmokeOptions> {
        private final SpriteSet images;

        public Fournisseur(SpriteSet images) {
            this.images = images;
        }

        @Override
        public Particle createParticle(SmokeOptions options, ClientLevel niveau, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new FumeeParticule(niveau, x, y, z, vx, vy, vz, options, images);
        }
    }
}
