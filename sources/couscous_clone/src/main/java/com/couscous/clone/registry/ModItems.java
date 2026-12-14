package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;
import com.couscous.clone.item.CloneNetItem;
import com.couscous.clone.item.SyringeItem;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CouscousClone.MODID);

    public static final DeferredItem<SyringeItem> EMPTY_SYRINGE = ITEMS.registerItem(
            "empty_syringe", p -> new SyringeItem(p, false), new Item.Properties().stacksTo(16));
    public static final DeferredItem<SyringeItem> DNA_SYRINGE = ITEMS.registerItem(
            "dna_syringe", p -> new SyringeItem(p, true), new Item.Properties().stacksTo(1));
    public static final DeferredItem<CloneNetItem> CLONE_NET = ITEMS.registerItem(
            "clone_net", p -> new CloneNetItem(p, false), new Item.Properties().stacksTo(1));
    public static final DeferredItem<CloneNetItem> CLONE_NET_FULL = ITEMS.registerItem(
            "clone_net_full", p -> new CloneNetItem(p, true), new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> CLONING_CONTROLLER =
            ITEMS.registerSimpleBlockItem("cloning_controller", ModBlocks.CLONING_CONTROLLER);
    public static final DeferredItem<BlockItem> CHAMBER_MODULE =
            ITEMS.registerSimpleBlockItem("chamber_module", ModBlocks.CHAMBER_MODULE);

    private ModItems() {}
}
