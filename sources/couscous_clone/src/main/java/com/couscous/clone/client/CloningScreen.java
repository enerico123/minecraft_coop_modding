package com.couscous.clone.client;

import java.util.List;

import com.couscous.clone.Balance;
import com.couscous.clone.block.CloningControllerBlockEntity;
import com.couscous.clone.data.DnaData;
import com.couscous.clone.menu.CloningMenu;
import com.couscous.clone.network.StartCloningPayload;
import com.couscous.clone.registry.ModComponents;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public class CloningScreen extends AbstractContainerScreen<CloningMenu> {
    private static final int GREEN = 0xFF2E7D32;
    private static final int RED = 0xFFC62828;
    private static final int DARK = 0xFF404040;

    private Button startButton;

    public CloningScreen(CloningMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 212;
        this.inventoryLabelY = 118;
    }

    @Override
    protected void init() {
        super.init();
        startButton = addRenderableWidget(Button.builder(Component.translatable("gui.couscous_clone.start"),
                b -> PacketDistributor.sendToServer(new StartCloningPayload(menu.containerId)))
                .bounds(leftPos + 100, topPos + 18, 68, 20).build());
    }

    private DnaData currentDna() {
        ItemStack syringe = menu.getSlot(0).getItem();
        return syringe.get(ModComponents.DNA.get());
    }

    private boolean canStart() {
        DnaData dna = currentDna();
        if (menu.getState() != CloningControllerBlockEntity.STATE_IDLE || dna == null) {
            return false;
        }
        if (menu.getModulesFound() < Balance.requiredModules(dna)) {
            return false;
        }
        for (Balance.Cost cost : Balance.costs(dna)) {
            if (menu.countMaterial(cost.item()) < cost.count()) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        startButton.active = canStart();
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
        // Barre de progression
        int bx = leftPos + 100;
        int by = topPos + 44;
        int bw = 68;
        g.fill(bx, by, bx + bw, by + 8, 0xFF1E1E1E);
        int total = menu.getTotal();
        if (menu.getState() == CloningControllerBlockEntity.STATE_RUNNING && total > 0) {
            int w = (bw - 2) * Math.min(menu.getProgress(), total) / total;
            g.fill(bx + 1, by + 1, bx + 1 + w, by + 7, 0xFF4CAF50);
        } else if (menu.getState() == CloningControllerBlockEntity.STATE_DONE) {
            g.fill(bx + 1, by + 1, bx + bw - 1, by + 7, 0xFF4CAF50);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        int y = 62;
        int state = menu.getState();
        DnaData dna = currentDna();

        if (state == CloningControllerBlockEntity.STATE_DONE) {
            g.drawString(font, Component.translatable("gui.couscous_clone.done"), 8, y, GREEN, false);
            g.drawString(font, Component.translatable("gui.couscous_clone.use_net"), 8, y + 10, DARK, false);
            return;
        }
        if (state == CloningControllerBlockEntity.STATE_RUNNING) {
            int total = Math.max(1, menu.getTotal());
            int percent = 100 * Math.min(menu.getProgress(), total) / total;
            int secondsLeft = Math.max(0, (total - menu.getProgress()) / 20);
            g.drawString(font, Component.translatable("gui.couscous_clone.running", percent, secondsLeft), 8, y, DARK, false);
            g.drawString(font, Component.translatable("gui.couscous_clone.modules_running", menu.getModulesFound()), 8, y + 10, DARK, false);
            return;
        }
        if (dna == null) {
            g.drawString(font, Component.translatable("gui.couscous_clone.insert_dna"), 8, y, DARK, false);
            return;
        }

        g.drawString(font, Component.translatable("gui.couscous_clone.dna", dna.displayName()), 8, y, DARK, false);
        int required = Balance.requiredModules(dna);
        int found = menu.getModulesFound();
        g.drawString(font, Component.translatable("gui.couscous_clone.modules", found, required), 8, y + 9,
                found >= required ? GREEN : RED, false);
        List<Balance.Cost> costs = Balance.costs(dna);
        int line = y + 18;
        for (Balance.Cost cost : costs) {
            int have = menu.countMaterial(cost.item());
            g.drawString(font, Component.translatable("gui.couscous_clone.cost", have, cost.count(), cost.item().getDescription()),
                    8, line, have >= cost.count() ? GREEN : RED, false);
            line += 9;
        }
    }
}
