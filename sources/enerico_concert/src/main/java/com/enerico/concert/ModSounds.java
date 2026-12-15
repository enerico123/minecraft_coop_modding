package com.enerico.concert;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** La musique du concert (stéréo, portée définie dans sounds.json). */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, EnericoConcert.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> CONCERT = SOUNDS.register("concert",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(EnericoConcert.MOD_ID, "concert"), 170.0F));

    private ModSounds() {}

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
