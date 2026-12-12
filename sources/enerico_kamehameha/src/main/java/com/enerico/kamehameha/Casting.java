package com.enerico.kamehameha;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Marqueur « ce joueur lance un Kamehameha » : un modificateur d'attribut, que Minecraft
 * synchronise tout seul vers tous les clients (immobilisation, et plus tard les visuels).
 */
public final class Casting {
    public static final ResourceLocation MARKER =
            ResourceLocation.fromNamespaceAndPath(EnericoKamehameha.MOD_ID, "casting");

    /** Marqueur du mod enerico_ko : lu s'il existe, sans dépendre de ce mod. */
    private static final ResourceLocation KO_MARKER =
            ResourceLocation.fromNamespaceAndPath("enerico_ko", "ko");

    public static boolean isCasting(Player player) {
        return hasModifier(player, MARKER);
    }

    public static boolean isKo(Player player) {
        return hasModifier(player, KO_MARKER);
    }

    private static boolean hasModifier(Player player, ResourceLocation id) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(id);
    }

    private Casting() {}
}
