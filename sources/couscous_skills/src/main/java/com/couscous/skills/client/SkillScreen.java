package com.couscous.skills.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.couscous.skills.network.BuyPayload;
import com.couscous.skills.network.TogglePayload;
import com.couscous.skills.skills.Skill;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** L'arbre de compétences : une ligne par skill avec son niveau, son prix et un bouton Acheter. */
public class SkillScreen extends Screen {
    private static final int ROW_HEIGHT = 46;
    private static final int PANEL_WIDTH = 320;

    private final List<Button> buyButtons = new ArrayList<>();
    private Button toggleButton;

    public SkillScreen() {
        super(Component.literal("Compétences"));
    }

    private int left() {
        return this.width / 2 - PANEL_WIDTH / 2;
    }

    private int top() {
        return this.height / 2 - (Skill.values().length * ROW_HEIGHT + 50) / 2;
    }

    private int rowY(int index) {
        return top() + 36 + index * ROW_HEIGHT;
    }

    @Override
    protected void init() {
        buyButtons.clear();
        Skill[] skills = Skill.values();

        for (int i = 0; i < skills.length; i++) {
            final int index = i;
            Button button = Button.builder(Component.literal("Acheter"),
                            btn -> PacketDistributor.sendToServer(new BuyPayload(index)))
                    .bounds(left() + PANEL_WIDTH - 110, rowY(i) + 2, 110, 20)
                    .build();
            buyButtons.add(this.addRenderableWidget(button));
        }

        // Bouton ON/OFF de la vitesse, sous le bouton "Acheter" de la ligne vitesse.
        toggleButton = this.addRenderableWidget(Button.builder(Component.literal("Vitesse"),
                        btn -> PacketDistributor.sendToServer(TogglePayload.INSTANCE))
                .bounds(left() + PANEL_WIDTH - 110, rowY(Skill.SPEED.ordinal()) + 24, 110, 16)
                .build());

        refreshButtons();
    }

    private void refreshButtons() {
        Skill[] skills = Skill.values();
        for (int i = 0; i < skills.length && i < buyButtons.size(); i++) {
            Button button = buyButtons.get(i);
            int level = ClientData.levels[i];
            if (level >= Skill.MAX_LEVEL) {
                button.setMessage(Component.literal("MAX"));
                button.active = false;
            } else {
                button.setMessage(Component.literal("Acheter"));
                button.active = ClientData.money + 1e-9 >= skills[i].costForNext(level);
            }
        }
        if (toggleButton != null) {
            toggleButton.setMessage(Component.literal("Vitesse : " + (ClientData.speedOn ? "ON" : "OFF")));
            toggleButton.active = ClientData.levels[Skill.SPEED.ordinal()] > 0;
        }
    }

    @Override
    public void tick() {
        refreshButtons();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick); // fond + boutons

        graphics.drawCenteredString(this.font, "Arbre de compétences", this.width / 2, top(), 0xFFFFFF);
        graphics.drawCenteredString(this.font,
                String.format(Locale.ROOT, "Argent : %.2f $", ClientData.money), this.width / 2, top() + 14, 0xFFFFD700);

        Skill[] skills = Skill.values();
        for (int i = 0; i < skills.length; i++) {
            Skill skill = skills[i];
            int level = ClientData.levels[i];
            int x = left();
            int y = rowY(i);

            graphics.drawString(this.font, skill.title, x, y, 0xFFFFFF);
            graphics.drawString(this.font, skill.description, x, y + 11, 0xFF8A8A8A);
            graphics.drawString(this.font,
                    "Niveau " + level + "/" + Skill.MAX_LEVEL + "  (actuel : +" + Skill.percent(skill.bonusAt(level)) + ")",
                    x, y + 22, 0xFFAAAAAA);

            if (level >= Skill.MAX_LEVEL) {
                graphics.drawString(this.font, "Niveau maximum", x, y + 33, 0xFFFFAA00);
            } else {
                double cost = skill.costForNext(level);
                boolean affordable = ClientData.money + 1e-9 >= cost;
                graphics.drawString(this.font,
                        "Prochain : +" + Skill.percent(skill.bonusAt(level + 1)) + "  -  "
                                + String.format(Locale.ROOT, "%.2f $", cost),
                        x, y + 33, affordable ? 0xFF55FF55 : 0xFFFF5555);
            }
        }

        graphics.drawCenteredString(this.font,
                "Touche V : activer / désactiver la vitesse", this.width / 2, rowY(skills.length) + 2, 0xFF8A8A8A);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Appuyer à nouveau sur la touche d'ouverture ferme l'écran.
        if (ClientEvents.OPEN_KEY.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false; // le jeu continue de tourner pendant que tu choisis
    }
}
