package com.enerico.coffeeshop;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sons du mod (fichiers OGG dans assets/enerico_coffee_shop/sounds/, synthétisés par tools/generer_assets.py). */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SONS = DeferredRegister.create(Registries.SOUND_EVENT, EnericoCoffeeShop.MOD_ID);

    /** Inspiration : l'air est aspiré. */
    public static final DeferredHolder<SoundEvent, SoundEvent> INSPIRATION = enregistrer("inhale");
    /** Souffle de fumée. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUFFLE = enregistrer("exhale");
    /** Crépitement de la braise. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CREPITEMENT = enregistrer("crackle");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> enregistrer(String nom) {
        return SONS.register(nom, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(EnericoCoffeeShop.MOD_ID, nom)));
    }
}
