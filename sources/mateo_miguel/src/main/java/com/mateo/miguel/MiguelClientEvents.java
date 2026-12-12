package com.mateo.miguel;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = MateoMiguelMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class MiguelClientEvents {
    private static CameraType previousCamera;
    private static boolean active;

    private MiguelClientEvents() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null) {
            if (active) restoreCamera(minecraft);
            return;
        }

        boolean shouldUseThirdPerson = minecraft.player.hasEffect(ModEffects.MIGUEL_CAMERA);

        if (shouldUseThirdPerson && !active) {
            previousCamera = minecraft.options.getCameraType();
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            active = true;
        } else if (!shouldUseThirdPerson && active) {
            restoreCamera(minecraft);
        }
    }

    private static void restoreCamera(Minecraft minecraft) {
        if (previousCamera != null) {
            minecraft.options.setCameraType(previousCamera);
        }
        active = false;
    }
}
