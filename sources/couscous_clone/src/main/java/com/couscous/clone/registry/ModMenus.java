package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;
import com.couscous.clone.menu.CloneMenu;
import com.couscous.clone.menu.CloningMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, CouscousClone.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<CloningMenu>> CLONING =
            MENUS.register("cloning", () -> IMenuTypeExtension.create(CloningMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<CloneMenu>> CLONE =
            MENUS.register("clone", () -> IMenuTypeExtension.create(CloneMenu::new));

    private ModMenus() {}
}
