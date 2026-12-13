package com.couscous.skills.client;

import com.couscous.skills.CouscousSkills;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

/** Chargée uniquement sur le client (pas sur le serveur). */
@Mod(value = CouscousSkills.MODID, dist = Dist.CLIENT)
public class CouscousSkillsClient {
    public CouscousSkillsClient(IEventBus modEventBus) {
        modEventBus.addListener(ClientEvents::onRegisterKeys);
        modEventBus.addListener(ClientEvents::onRegisterHud);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onClientTick);
    }
}
