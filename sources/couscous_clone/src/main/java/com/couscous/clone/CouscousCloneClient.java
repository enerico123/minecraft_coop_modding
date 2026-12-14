package com.couscous.clone;

import com.couscous.clone.client.CloneScreen;
import com.couscous.clone.client.CloningScreen;
import com.couscous.clone.client.PlayerCloneRenderer;
import com.couscous.clone.registry.ModEntities;
import com.couscous.clone.registry.ModMenus;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Tout le code client (écrans, rendu) est ici, chargé uniquement côté client : sinon le serveur dédié plante. */
@Mod(value = CouscousClone.MODID, dist = Dist.CLIENT)
public class CouscousCloneClient {
    public CouscousCloneClient(IEventBus modBus) {
        modBus.addListener(CouscousCloneClient::registerRenderers);
        modBus.addListener(CouscousCloneClient::registerScreens);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.PLAYER_CLONE.get(), PlayerCloneRenderer::new);
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.CLONING.get(), CloningScreen::new);
        event.register(ModMenus.CLONE.get(), CloneScreen::new);
    }
}
