package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CouscousClone.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.couscous_clone"))
                    .icon(() -> new ItemStack(ModItems.EMPTY_SYRINGE.get()))
                    .displayItems((params, out) -> {
                        out.accept(ModItems.EMPTY_SYRINGE.get());
                        out.accept(ModItems.CLONE_NET.get());
                        out.accept(ModItems.CLONING_CONTROLLER.get());
                        out.accept(ModItems.CHAMBER_MODULE.get());
                    }).build());

    private ModTabs() {}
}
