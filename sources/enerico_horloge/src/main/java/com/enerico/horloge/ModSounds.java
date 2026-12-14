package com.enerico.horloge;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sons personnalises de l'horloge (mono, longue portee). */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, EnericoHorloge.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> TAC = register("tac", HorlogeEvenement.SOUND_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> TAHHH = register("tahhh", HorlogeEvenement.SOUND_RANGE);

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name, float range) {
        return SOUNDS.register(name, () -> SoundEvent.createFixedRangeEvent(
                ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, name), range));
    }

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
