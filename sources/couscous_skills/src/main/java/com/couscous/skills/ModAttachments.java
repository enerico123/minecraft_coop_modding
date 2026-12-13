package com.couscous.skills;

import java.util.function.Supplier;

import com.couscous.skills.skills.PlayerSkills;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Données sauvegardées sur chaque joueur (argent, niveaux des skills). */
public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, CouscousSkills.MODID);

    public static final Supplier<AttachmentType<PlayerSkills>> SKILLS = ATTACHMENTS.register(
            "skills",
            () -> AttachmentType.builder(() -> new PlayerSkills())
                    .serialize(PlayerSkills.CODEC)
                    .copyOnDeath() // l'argent et les skills sont gardés à la mort
                    .build());

    private ModAttachments() {}
}
