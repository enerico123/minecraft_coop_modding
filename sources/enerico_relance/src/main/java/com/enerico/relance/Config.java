package com.enerico.relance;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Fichier config/enerico_relance-client.toml. */
public class Config {
    static final ModConfigSpec.ConfigValue<String> PRISM_PATH;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        PRISM_PATH = builder
                .comment("Chemin complet de prismlauncher.exe, seulement si la détection automatique échoue.",
                        "Exemple : 'C:\\Jeux\\PrismLauncher\\prismlauncher.exe'")
                .define("prismPath", "");
        SPEC = builder.build();
    }
}
