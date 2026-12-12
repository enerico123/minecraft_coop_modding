package com.mateo.miguel;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, MateoMiguelMod.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> MIGUEL_CAMERA =
            EFFECTS.register("miguel_camera", MiguelCameraEffect::new);

    private ModEffects() {}

    public static void register(IEventBus eventBus) {
        EFFECTS.register(eventBus);
    }
}
