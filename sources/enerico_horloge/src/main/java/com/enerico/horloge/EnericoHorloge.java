package com.enerico.horloge;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Point d'entree du mod enerico_horloge. */
@Mod(EnericoHorloge.MOD_ID)
public class EnericoHorloge {
    public static final String MOD_ID = "enerico_horloge";

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<HorlogeEntity>> HORLOGE =
            ENTITIES.register("horloge", () -> EntityType.Builder.<HorlogeEntity>of(HorlogeEntity::new, MobCategory.MISC)
                    .sized(2.0F, 2.0F)
                    .noSave()               // jamais sauvegardee avec le monde
                    .fireImmune()
                    .clientTrackingRange(24) // visible jusqu'a 24 chunks (384 blocs)
                    .updateInterval(1)       // mouvement fluide tick par tick
                    .build("horloge"));

    public EnericoHorloge(IEventBus modBus) {
        ENTITIES.register(modBus);
        ModSounds.register(modBus);
    }
}
