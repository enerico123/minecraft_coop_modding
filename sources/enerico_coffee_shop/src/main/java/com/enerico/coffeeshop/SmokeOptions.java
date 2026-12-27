package com.enerico.coffeeshop;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Paramètres d'une particule de fumée : de quel produit elle vient et la force du souffle (0..1) et un facteur de taille (plus petit quand on se voit soi-même). */
public record SmokeOptions(int produit, float force, float echelle) implements ParticleOptions {
    public static final MapCodec<SmokeOptions> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("produit").forGetter(SmokeOptions::produit),
            Codec.FLOAT.fieldOf("force").forGetter(SmokeOptions::force),
            Codec.FLOAT.optionalFieldOf("echelle", 1.0f).forGetter(SmokeOptions::echelle)
    ).apply(i, SmokeOptions::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SmokeOptions> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SmokeOptions::produit,
            ByteBufCodecs.FLOAT, SmokeOptions::force,
            ByteBufCodecs.FLOAT, SmokeOptions::echelle,
            SmokeOptions::new);

    @Override
    public ParticleType<?> getType() {
        return ModParticles.FUMEE.get();
    }
}
