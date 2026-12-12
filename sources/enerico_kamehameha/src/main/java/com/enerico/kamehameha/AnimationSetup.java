package com.enerico.kamehameha;

import java.util.Optional;

import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.AdjustmentModifier;
import com.zigythebird.playeranimcore.enums.PlayState;
import com.zigythebird.playeranimcore.math.Vec3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Donne à chaque joueur une « couche » d'animation réservée au Kamehameha. */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID, value = Dist.CLIENT)
public class AnimationSetup {
    public static final ResourceLocation LAYER =
            ResourceLocation.fromNamespaceAndPath(EnericoKamehameha.MOD_ID, "kamehameha");

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1500, player -> {
            var controller = new PlayerAnimationController(player, (c, data, setter) -> PlayState.STOP);
            controller.addModifierLast(new AdjustmentModifier(bone -> aim(player, bone)));
            return controller;
        });
    }

    /** Tête baissée pendant la charge, en degrés. */
    private static final float HEAD_BOW = 30.0F;
    /** Respiration et effort du haut du corps. 1 = normal, 0 = désactivé, 2 = deux fois plus marqué. */
    private static final float EFFORT = 1.0F;

    /** Ajustements calculés en direct, ajoutés par-dessus l'animation et le regard du joueur. */
    private static Optional<AdjustmentModifier.PartModifier> aim(AbstractClientPlayer player, String bone) {
        int ticks = ClientCasts.ticks(player.getUUID());
        if (ticks <= 0) return Optional.empty();

        float time = ticks + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float pitch;
        if (bone.equals("head")) {
            pitch = headBow(time) * Mth.DEG_TO_RAD;
        } else if (bone.equals("body")) {
            pitch = lean(time) * EFFORT * Mth.DEG_TO_RAD;
        } else if (bone.endsWith("_arm")) {
            // Les mains montent et descendent avec le souffle ; au tir, les bras suivent le regard.
            pitch = ticks < Timeline.FIRE
                    ? breath(time) * 3.0F * EFFORT * Mth.DEG_TO_RAD
                    : player.getXRot() * Mth.DEG_TO_RAD;
        } else {
            return Optional.empty();
        }
        return Optional.of(new AdjustmentModifier.PartModifier(new Vec3f(pitch, 0, 0), new Vec3f(0, 0, 0)));
    }

    /** Respiration lente au début, de plus en plus rapide à mesure que l'énergie monte. */
    private static float breath(float time) {
        float power = smooth((time - Timeline.BALL_START) / (Timeline.FIRE - Timeline.BALL_START));
        return Mth.sin(time * (0.20F + 0.15F * power));
    }

    /** Inclinaison du haut du corps, en degrés (positif = vers l'avant). */
    private static float lean(float time) {
        if (time < Timeline.FIRE) {
            float power = smooth((time - Timeline.BALL_START) / (Timeline.FIRE - Timeline.BALL_START));
            return breath(time) * 2.0F + 6.0F * power; // il se ramasse sur sa boule
        }
        // Tir : coup de recul en arrière, puis il se penche contre la poussée en tremblant.
        float age = time - Timeline.FIRE;
        float recoil = -9.0F * (1.0F - smooth(age / 12.0F));
        float push = 5.0F * smooth(age / 12.0F) + Mth.sin(time * 2.4F) * 0.8F;
        float release = 1.0F - smooth((time - (Timeline.END - Timeline.BEAM_FADE)) / Timeline.BEAM_FADE);
        return (recoil + push) * release;
    }

    /** La tête s'incline au début (en respirant), puis se relève vers le curseur avant le tir. */
    private static float headBow(float time) {
        float down = smooth(time / 18.0F);
        float up = smooth((time - Timeline.AIM_START) / 25.0F);
        float breathing = Mth.sin(time * 0.22F) * 2.5F;
        return (HEAD_BOW + breathing) * down * (1.0F - up);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
