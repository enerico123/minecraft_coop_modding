package com.couscous.clone.menu;

import org.jetbrains.annotations.Nullable;

import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.registry.ModMenus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Inventaire d'un clone de joueur : 6 slots d'équipement (0..5) + 27 slots de stockage (6..32). */
public class CloneMenu extends AbstractContainerMenu {
    private static final int CLONE_SLOTS = PlayerCloneEntity.TOTAL_SLOTS;

    private final int entityId;
    @Nullable
    private final PlayerCloneEntity clone;

    /** Côté client. */
    public CloneMenu(int id, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(id, playerInventory, buf.readVarInt(), new SimpleContainer(CLONE_SLOTS));
    }

    /** Côté serveur. */
    public CloneMenu(int id, Inventory playerInventory, PlayerCloneEntity clone) {
        this(id, playerInventory, clone.getId(), clone.getInventory());
    }

    private CloneMenu(int id, Inventory playerInventory, int entityId, Container container) {
        super(ModMenus.CLONE.get(), id);
        this.entityId = entityId;
        Entity e = playerInventory.player.level().getEntity(entityId);
        this.clone = e instanceof PlayerCloneEntity c ? c : null;
        checkContainerSize(container, CLONE_SLOTS);

        // Équipement : index container = ordre de PlayerCloneEntity.SLOT_ORDER (main, off, tête, torse, jambes, pieds)
        addSlot(new EquipSlot(container, 0, 100, 18, EquipmentSlot.MAINHAND, playerInventory.player));
        addSlot(new EquipSlot(container, 1, 100, 36, EquipmentSlot.OFFHAND, playerInventory.player));
        addSlot(new EquipSlot(container, 2, 8, 18, EquipmentSlot.HEAD, playerInventory.player));
        addSlot(new EquipSlot(container, 3, 8, 36, EquipmentSlot.CHEST, playerInventory.player));
        addSlot(new EquipSlot(container, 4, 8, 54, EquipmentSlot.LEGS, playerInventory.player));
        addSlot(new EquipSlot(container, 5, 8, 72, EquipmentSlot.FEET, playerInventory.player));
        // Stockage 3 x 9
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(container, PlayerCloneEntity.EQUIP_SLOTS + row * 9 + col, 8 + col * 18, 94 + row * 18));
            }
        }
        // Inventaire du joueur
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, 9 + row * 9 + col, 8 + col * 18, 162 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 220));
        }
    }

    public int getEntityId() {
        return entityId;
    }

    @Nullable
    public PlayerCloneEntity getClone() {
        return clone;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < CLONE_SLOTS) {
                if (!moveItemStackTo(stack, CLONE_SLOTS, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, 0, CLONE_SLOTS, false)) {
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
        return clone == null || (clone.isAlive() && player.distanceToSqr(clone) < 64.0);
    }

    private static class EquipSlot extends Slot {
        private final EquipmentSlot type;
        private final LivingEntity reference;

        EquipSlot(Container container, int index, int x, int y, EquipmentSlot type, LivingEntity reference) {
            super(container, index, x, y);
            this.type = type;
            this.reference = reference;
        }

        private boolean isArmor() {
            return type == EquipmentSlot.HEAD || type == EquipmentSlot.CHEST
                    || type == EquipmentSlot.LEGS || type == EquipmentSlot.FEET;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!isArmor()) {
                return true;
            }
            return reference.getEquipmentSlotForItem(stack) == type;
        }

        @Override
        public int getMaxStackSize() {
            return isArmor() ? 1 : super.getMaxStackSize();
        }
    }
}
