package com.couscous.clone.data;

import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/** Génome prélevé : type d'entité, et pour un joueur son UUID + pseudo (pour le skin du clone). */
public record DnaData(ResourceLocation entityType, Optional<UUID> playerUuid, String playerName) {

    public static final Codec<DnaData> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("entity").forGetter(DnaData::entityType),
            UUIDUtil.CODEC.optionalFieldOf("player_uuid").forGetter(DnaData::playerUuid),
            Codec.STRING.optionalFieldOf("player_name", "").forGetter(DnaData::playerName))
            .apply(i, DnaData::new));

    public static final StreamCodec<ByteBuf, DnaData> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, DnaData::entityType,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), DnaData::playerUuid,
            ByteBufCodecs.STRING_UTF8, DnaData::playerName,
            DnaData::new);

    public boolean isPlayer() {
        return playerUuid.isPresent();
    }

    public Component displayName() {
        if (isPlayer()) {
            return Component.literal(playerName);
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(entityType)
                .map(EntityType::getDescription)
                .orElse(Component.literal(entityType.toString()));
    }
}
