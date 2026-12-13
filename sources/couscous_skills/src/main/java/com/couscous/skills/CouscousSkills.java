package com.couscous.skills;

import com.couscous.skills.network.ModNetwork;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** Point d'entrée du mod (côté client ET serveur). */
@Mod(CouscousSkills.MODID)
public class CouscousSkills {
    public static final String MODID = "couscous_skills";

    public CouscousSkills(IEventBus modEventBus) {
        ModAttachments.ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(ModNetwork::register);
    }
}
