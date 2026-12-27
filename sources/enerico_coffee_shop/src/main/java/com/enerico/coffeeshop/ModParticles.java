package com.enerico.coffeeshop;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICULES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, EnericoCoffeeShop.MOD_ID);

    public static final DeferredHolder<ParticleType<?>, ParticleType<SmokeOptions>> FUMEE =
            PARTICULES.register("smoke", () -> new ParticleType<SmokeOptions>(false) {
                @Override
                public MapCodec<SmokeOptions> codec() {
                    return SmokeOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, SmokeOptions> streamCodec() {
                    return SmokeOptions.STREAM_CODEC;
                }
            });

    private ModParticles() {}
}
