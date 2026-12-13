package com.couscous.skills.client;

import java.util.Locale;

import com.couscous.skills.CouscousSkills;
import com.couscous.skills.network.TogglePayload;
import com.couscous.skills.skills.Skill;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Touches, affichage de l'argent à l'écran. */
public final class ClientEvents {
    public static final String CATEGORY = "key.categories.couscous_skills";

    /** K : ouvre l'arbre de compétences (modifiable dans Options > Contrôles). */
    public static final KeyMapping OPEN_KEY = new KeyMapping("key.couscous_skills.open", InputConstants.KEY_K, CATEGORY);
    /** V : active / désactive la vitesse. */
    public static final KeyMapping SPEED_KEY = new KeyMapping("key.couscous_skills.speed", InputConstants.KEY_V, CATEGORY);

    private ClientEvents() {}

    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_KEY);
        event.register(SPEED_KEY);
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();

        while (OPEN_KEY.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                minecraft.setScreen(new SkillScreen());
            }
        }
        while (SPEED_KEY.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                PacketDistributor.sendToServer(TogglePayload.INSTANCE);
            }
        }
    }

    /** Petit affichage en haut à gauche : argent + état de la vitesse. */
    public static void onRegisterHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(CouscousSkills.MODID, "money"), (graphics, deltaTracker) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.options.hideGui || minecraft.player == null) return;

            graphics.drawString(minecraft.font, String.format(Locale.ROOT, "%.2f $", ClientData.money), 6, 6, 0xFFFFD700, true);
            if (ClientData.levels[Skill.SPEED.ordinal()] > 0) {
                String state = ClientData.speedOn ? "Vitesse : ON" : "Vitesse : OFF";
                graphics.drawString(minecraft.font, state, 6, 17, ClientData.speedOn ? 0xFF55FF55 : 0xFFAAAAAA, true);
            }
        });
    }
}
