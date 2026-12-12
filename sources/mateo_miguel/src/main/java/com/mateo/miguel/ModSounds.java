package com.mateo.miguel;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, MateoMiguelMod.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> FART = register("fart");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIGUEL_MUSIC = register("miguel_music");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(MateoMiguelMod.MODID, name)
        ));
    }

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
