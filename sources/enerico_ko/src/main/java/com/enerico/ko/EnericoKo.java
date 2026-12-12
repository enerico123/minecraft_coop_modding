package com.enerico.ko;

import net.neoforged.fml.common.Mod;

/** Point d'entrée du mod. La logique est dans {@link KoHandler}. */
@Mod(EnericoKo.MOD_ID)
public class EnericoKo {
    public static final String MOD_ID = "enerico_ko";

    public EnericoKo() {
        // Les événements sont enregistrés automatiquement par @EventBusSubscriber dans KoHandler.
    }
}
