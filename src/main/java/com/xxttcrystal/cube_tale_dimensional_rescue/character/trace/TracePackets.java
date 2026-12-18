package com.xxttcrystal.cube_tale_dimensional_rescue.character.trace;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.trace.TraceClient;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class TracePackets {
    private TracePackets() {}

    public record Snapshot(ResourceLocation role, UUID revision, int balance, TraceTree tree,
                           Map<String, Integer> paid, boolean conflict) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(DimensionalRescue.id("trace_snapshot"));
        private static final Codec<Snapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("role").forGetter(Snapshot::role),
                UUIDUtil.CODEC.fieldOf("revision").forGetter(Snapshot::revision),
                Codec.INT.fieldOf("balance").forGetter(Snapshot::balance),
                TraceTree.CODEC.fieldOf("tree").forGetter(Snapshot::tree),
                TraceProgress.PAYMENTS.fieldOf("paid").forGetter(Snapshot::paid),
                Codec.BOOL.fieldOf("conflict").forGetter(Snapshot::conflict)
        ).apply(i, Snapshot::new));
        @Override public Type<Snapshot> type() { return TYPE; }
    }

    public record Change(ResourceLocation role, UUID revision, String node, boolean refund) implements CustomPacketPayload {
        public static final Type<Change> TYPE = new Type<>(DimensionalRescue.id("trace_change"));
        @Override public Type<Change> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        registrar.playToClient(Snapshot.TYPE, ByteBufCodecs.fromCodec(Snapshot.CODEC),
                (data, ctx) -> ctx.enqueueWork(() -> TraceClient.accept(data)));
        registrar.playToServer(Change.TYPE, StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Change::role, UUIDUtil.STREAM_CODEC, Change::revision,
                ByteBufCodecs.stringUtf8(64), Change::node, ByteBufCodecs.BOOL, Change::refund, Change::new),
                (data, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) TraceService.change(player, data);
                }));
    }
}
