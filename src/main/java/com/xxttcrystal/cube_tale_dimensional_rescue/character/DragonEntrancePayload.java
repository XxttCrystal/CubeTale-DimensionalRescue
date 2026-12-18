package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.DragonEntranceClient;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record DragonEntrancePayload(UUID target, BlockPos center, List<BlockPos> pillars, long start, int phase) implements CustomPacketPayload {
    public static final int RESTORE = 0, ENTRANCE = 1, STOP = 2;
    private static final Type<DragonEntrancePayload> TYPE = new Type<>(DimensionalRescue.id("dragon_entrance"));
    private static final StreamCodec<FriendlyByteBuf, DragonEntrancePayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, DragonEntrancePayload::target, BlockPos.STREAM_CODEC, DragonEntrancePayload::center,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(16)), DragonEntrancePayload::pillars,
            ByteBufCodecs.VAR_LONG, DragonEntrancePayload::start, ByteBufCodecs.VAR_INT, DragonEntrancePayload::phase, DragonEntrancePayload::new);

    @Override public Type<DragonEntrancePayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> context.enqueueWork(() -> DragonEntranceClient.accept(packet)));
    }
}
