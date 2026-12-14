package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;
import com.mojang.serialization.Codec;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, CouscousClone.MODID);

    /** Dernier tick de jeu où cette entité a été prélevée (cooldown anti-farm). copyOnDeath : mourir ne reset pas le cooldown. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> LAST_SAMPLED =
            ATTACHMENT_TYPES.register("last_sampled",
                    () -> AttachmentType.builder(() -> -1_000_000_000L).serialize(Codec.LONG).copyOnDeath().build());

    /** Marque les mobs issus d'un clonage (pas de loot, pas d'XP). */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> CLONED =
            ATTACHMENT_TYPES.register("cloned",
                    () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());

    private ModAttachments() {}
}
