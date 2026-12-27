package com.enerico.coffeeshop.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * Animation à la première personne : pendant l'inspiration, l'objet quitte la position "main au repos" et
 * monte vers la bouche, légèrement incliné vers le visage. À la fin, il redescend.
 * (Les valeurs ci-dessous se règlent à l'œil : positions en unités de caméra.)
 */
public class MainTenue implements IClientItemExtensions {
    /** Durée de la montée vers la bouche (ticks). */
    private static final float MONTEE = 7.0f;

    // position "main au repos" (celle de Minecraft) -> position "à la bouche"
    private static final float[] REPOS = {0.56f, -0.52f, -0.72f};
    private static final float[] BOUCHE = {0.12f, -0.36f, -0.60f};

    @Override
    public boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer joueur, HumanoidArm bras, ItemStack pile,
                                           float partialTick, float equipProcess, float swingProcess) {
        if (!joueur.isUsingItem() || !ItemStack.isSameItem(joueur.getUseItem(), pile)) {
            return false;                      // animation normale de Minecraft
        }
        int cote = bras == HumanoidArm.RIGHT ? 1 : -1;
        float ticks = joueur.getTicksUsingItem() + partialTick;
        float t = Mth.clamp(ticks / MONTEE, 0.0f, 1.0f);
        t = t * t * (3.0f - 2.0f * t);          // départ et arrivée en douceur

        poseStack.translate(
                cote * Mth.lerp(t, REPOS[0], BOUCHE[0]),
                Mth.lerp(t, REPOS[1], BOUCHE[1]),
                Mth.lerp(t, REPOS[2], BOUCHE[2]));
        poseStack.mulPose(Axis.YP.rotationDegrees(cote * -25.0f * t));
        poseStack.mulPose(Axis.XP.rotationDegrees(-18.0f * t));
        poseStack.mulPose(Axis.ZP.rotationDegrees(cote * 14.0f * t));

        // minuscule tremblement : on "aspire"
        float souffle = Mth.sin(ticks * 0.45f) * 0.003f * t;
        poseStack.translate(0.0f, souffle, 0.0f);
        return true;
    }
}
