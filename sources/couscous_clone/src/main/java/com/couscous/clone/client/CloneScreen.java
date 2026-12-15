package com.couscous.clone.client;

import com.couscous.clone.Balance;
import com.couscous.clone.entity.OrderType;
import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.menu.CloneMenu;
import com.couscous.clone.network.CloneOrderPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

public class CloneScreen extends AbstractContainerScreen<CloneMenu> {
    private static final int DARK = 0xFF404040;
    private static final int PANEL_W = 84;

    private EditBox amountBox;
    private EditBox layerBox;

    public CloneScreen(CloneMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 244;
        this.inventoryLabelY = 151;
    }

    @Override
    protected void init() {
        super.init();
        int px = leftPos + imageWidth + 6;
        int w = PANEL_W - 4;
        amountBox = new EditBox(font, px, topPos + 30, w, 16, Component.empty());
        amountBox.setFilter(s -> s.matches("\\d{0,4}"));
        amountBox.setValue(String.valueOf(Balance.DEFAULT_MINE_BLOCKS));
        addRenderableWidget(amountBox);
        layerBox = new EditBox(font, px, topPos + 62, w, 16, Component.empty());
        layerBox.setFilter(s -> s.matches("-?\\d{0,4}"));
        addRenderableWidget(layerBox);
        addRenderableWidget(Button.builder(Component.translatable("gui.couscous_clone.order_mine"), b -> send(OrderType.MINE_FORWARD))
                .bounds(px, topPos + 84, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.couscous_clone.order_follow"), b -> send(OrderType.FOLLOW))
                .bounds(px, topPos + 106, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.couscous_clone.order_stay"), b -> send(OrderType.STAY))
                .bounds(px, topPos + 128, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.couscous_clone.order_stop"), b -> send(OrderType.NONE))
                .bounds(px, topPos + 150, w, 20).build());
    }

    private void send(OrderType type) {
        int amount = Balance.DEFAULT_MINE_BLOCKS;
        try {
            amount = Integer.parseInt(amountBox.getValue());
        } catch (NumberFormatException ignored) {
            // garde la valeur par défaut
        }
        boolean hasLayer = false;
        int layer = 0;
        try {
            layer = Integer.parseInt(layerBox.getValue());
            hasLayer = true;
        } catch (NumberFormatException ignored) {
            // champ vide : on mine à la hauteur actuelle
        }
        PacketDistributor.sendToServer(new CloneOrderPayload(menu.containerId, type.ordinal(), amount, hasLayer, layer));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) { // Echap
            onClose();
            return true;
        }
        EditBox box = amountBox != null && amountBox.isFocused() ? amountBox : (layerBox != null && layerBox.isFocused() ? layerBox : null);
        if (box != null && box.canConsumeInput()) {
            box.keyPressed(keyCode, scanCode, modifiers);
            return true; // empêche la touche inventaire de fermer l'écran pendant la saisie
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF1E1E1E);
        g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFC6C6C6);
        for (Slot s : menu.slots) {
            g.fill(leftPos + s.x - 1, topPos + s.y - 1, leftPos + s.x + 17, topPos + s.y + 17, 0xFF8B8B8B);
            g.fill(leftPos + s.x, topPos + s.y, leftPos + s.x + 16, topPos + s.y + 16, 0xFF373737);
        }
        // Panneau d'ordres à droite
        int px = leftPos + imageWidth + 2;
        g.fill(px, topPos + 4, px + PANEL_W + 4, topPos + 206, 0xFF1E1E1E);
        g.fill(px + 1, topPos + 5, px + PANEL_W + 3, topPos + 205, 0xFFC6C6C6);
        g.drawString(font, Component.translatable("gui.couscous_clone.orders"), px + 4, topPos + 9, DARK, false);
        g.drawString(font, Component.translatable("gui.couscous_clone.amount"), px + 4, topPos + 20, DARK, false);
        g.drawString(font, Component.translatable("gui.couscous_clone.layer"), px + 4, topPos + 52, DARK, false);

        PlayerCloneEntity clone = menu.getClone();
        if (clone != null) {
            g.drawString(font, Component.translatable(clone.getStatus().translationKey()), px + 4, topPos + 176, DARK, false);
            if (clone.getRemaining() > 0) {
                g.drawString(font, Component.translatable("gui.couscous_clone.remaining", clone.getRemaining()), px + 4, topPos + 187, DARK, false);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        g.drawString(font, Component.translatable("gui.couscous_clone.slot_head"), 28, 22, DARK, false);
        g.drawString(font, Component.translatable("gui.couscous_clone.slot_chest"), 28, 40, DARK, false);
        g.drawString(font, Component.translatable("gui.couscous_clone.slot_legs"), 28, 58, DARK, false);
        g.drawString(font, Component.translatable("gui.couscous_clone.slot_feet"), 28, 76, DARK, false);
        g.drawString(font, Component.translatable("gui.couscous_clone.slot_main"), 120, 22, DARK, false);
        g.drawString(font, Component.translatable("gui.couscous_clone.slot_off"), 120, 40, DARK, false);
    }
}
