package com.couscous.clone.menu;

import org.jetbrains.annotations.Nullable;

import com.couscous.clone.Balance;
import com.couscous.clone.block.CloningControllerBlockEntity;
import com.couscous.clone.registry.ModBlocks;
import com.couscous.clone.registry.ModItems;
import com.couscous.clone.registry.ModMenus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class CloningMenu extends AbstractContainerMenu {
    public static final int MACHINE_SLOTS = 1 + Balance.MATERIAL_SLOTS;

    private final Container container;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    @Nullable
    private final CloningControllerBlockEntity blockEntity;

    /** Côté client. */
    public CloningMenu(int id, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(id, playerInventory, new SimpleContainer(MACHINE_SLOTS), new SimpleContainerData(4), ContainerLevelAccess.NULL, null);
        buf.readBlockPos();
    }

    /** Côté serveur. */
    public CloningMenu(int id, Inventory playerInventory, CloningControllerBlockEntity be) {
        this(id, playerInventory, be.getInventory(), be.getData(),
                ContainerLevelAccess.create(be.getLevel(), be.getBlockPos()), be);
    }

    private CloningMenu(int id, Inventory playerInventory, Container container, ContainerData data,
            ContainerLevelAccess access, @Nullable CloningControllerBlockEntity be) {
        super(ModMenus.CLONING.get(), id);
        this.container = container;
        this.data = data;
        this.access = access;
        this.blockEntity = be;
        checkContainerSize(container, MACHINE_SLOTS);

        // Seringue d'ADN
        addSlot(new Slot(container, 0, 8, 20) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.DNA_SYRINGE.get());
            }
        });
        // Matériaux : grille 3 x 2
        for (int i = 0; i < Balance.MATERIAL_SLOTS; i++) {
            addSlot(new Slot(container, 1 + i, 36 + 18 * (i % 3), 20 + 18 * (i / 3)));
        }
        // Inventaire du joueur
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, 9 + row * 9 + col, 8 + col * 18, 130 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 188));
        }
        addDataSlots(data);
    }

    public int getState() {
        return data.get(0);
    }

    public int getProgress() {
        return data.get(1);
    }

    public int getTotal() {
        return data.get(2);
    }

    public int getModulesFound() {
        return data.get(3);
    }

    @Nullable
    public CloningControllerBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int countMaterial(Item item) {
        int n = 0;
        for (int i = 1; i < MACHINE_SLOTS; i++) {
            ItemStack s = container.getItem(i);
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < MACHINE_SLOTS) {
                if (!moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, 0, MACHINE_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.CLONING_CONTROLLER.get());
    }
}
