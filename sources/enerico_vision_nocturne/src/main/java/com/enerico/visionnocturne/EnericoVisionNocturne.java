package com.enerico.visionnocturne;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/** Mod purement client : sur un serveur dédié, aucune de ses classes n'est chargée. */
@Mod(value = EnericoVisionNocturne.MOD_ID, dist = Dist.CLIENT)
public class EnericoVisionNocturne {
    public static final String MOD_ID = "enerico_vision_nocturne";

    public EnericoVisionNocturne() {
        // Tout se passe dans VisionNocturne (touche + effet).
    }
}
