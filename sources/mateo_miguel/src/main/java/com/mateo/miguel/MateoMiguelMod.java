package com.mateo.miguel;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(MateoMiguelMod.MODID)
public final class MateoMiguelMod {
    public static final String MODID = "mateo_miguel";

    public MateoMiguelMod(IEventBus modEventBus, ModContainer modContainer) {
        ModItems.register(modEventBus);
        ModSounds.register(modEventBus);
        ModEffects.register(modEventBus);
    }
}
