package com.enerico.divinite;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Côté client uniquement : associe l'entité à son rendu. */
@EventBusSubscriber(modid = EnericoDivinite.MOD_ID, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EnericoDivinite.DIVINITE.get(), DivineRenderer::new);
    }
}
