package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;
import com.couscous.clone.data.DnaData;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CouscousClone.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DnaData>> DNA =
            COMPONENTS.registerComponentType("dna",
                    b -> b.persistent(DnaData.CODEC).networkSynchronized(DnaData.STREAM_CODEC));

    /** Entité vivante capturée dans un filet (NBT complet : même animal, mêmes données). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CompoundTag>> CAPTURED =
            COMPONENTS.registerComponentType("captured", b -> b.persistent(CompoundTag.CODEC));

    private ModComponents() {}
}
