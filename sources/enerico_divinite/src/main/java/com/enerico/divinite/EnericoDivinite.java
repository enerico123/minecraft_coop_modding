package com.enerico.divinite;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Point d'entrée du mod : déclare l'entité « divinité ». La logique est dans {@link Invocation}. */
@Mod(EnericoDivinite.MOD_ID)
public class EnericoDivinite {
    public static final String MOD_ID = "enerico_divinite";

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<DivineEntity>> DIVINITE =
            ENTITIES.register("divinite", () -> EntityType.Builder.<DivineEntity>of(DivineEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .noSave()               // jamais sauvegardée avec le monde
                    .fireImmune()
                    .clientTrackingRange(8) // visible jusqu'à 8 chunks
                    .updateInterval(1)      // position envoyée à chaque tick (mouvement fluide)
                    .build("divinite"));

    public EnericoDivinite(IEventBus modBus) {
        ENTITIES.register(modBus);
    }
}
