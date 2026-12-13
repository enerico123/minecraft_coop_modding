package com.couscous.skills.network;

import java.util.List;

import com.couscous.skills.CouscousSkills;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur -> client : argent, niveaux, switch de vitesse. */
public record SyncPayload(double money, List<Integer> levels, boolean speedOn) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CouscousSkills.MODID, "sync"));

    public static final StreamCodec<ByteBuf, SyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, SyncPayload::money,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), SyncPayload::levels,
            ByteBufCodecs.BOOL, SyncPayload::speedOn,
            SyncPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
