package com.enerico.relance;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/** Mod purement client : sur un serveur dédié, aucune de ses classes n'est chargée. */
@Mod(value = EnericoRelance.MOD_ID, dist = Dist.CLIENT)
public class EnericoRelance {
    public static final String MOD_ID = "enerico_relance";

    /** À placer dans le message du « kick » de redémarrage (deploy.sh). */
    public static final String RESTART_MARKER = "[COOP-RESTART]";

    public EnericoRelance(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        Retry.readMarker();   // sait-on qu'on vient d'être relancé ?
    }
}
