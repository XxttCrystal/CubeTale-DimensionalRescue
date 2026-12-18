package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.RelicFlightRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record RelicFrames(int caster, long cast, List<Frame> frames) implements CustomPacketPayload {
    public enum Style { SPEAR, SCATTER, CHASE, RETURN, ORBIT, STUCK, LIGHTNING }
    public record Frame(int index, Style style, Vec3 start, Vec3 end) {}
    private static final int LIMIT = 64;
    private static final Type<RelicFrames> TYPE = new Type<>(DimensionalRescue.id("relic_flights"));
    private static final StreamCodec<FriendlyByteBuf, RelicFrames> CODEC = StreamCodec.of((out, packet) -> {
        out.writeVarInt(packet.caster()); out.writeLong(packet.cast()); out.writeVarInt(packet.frames().size());
        for (var frame : packet.frames()) {
            out.writeVarInt(frame.index()); out.writeEnum(frame.style()); out.writeVec3(frame.start()); out.writeVec3(frame.end());
        }
    }, in -> {
        int caster = in.readVarInt(); long cast = in.readLong(); int count = in.readVarInt();
        if (count < 0 || count > LIMIT) throw new IllegalArgumentException("Invalid relic frame count");
        var frames = new ArrayList<Frame>(count);
        for (int index=0;index<count;index++) frames.add(new Frame(in.readVarInt(),in.readEnum(Style.class),in.readVec3(),in.readVec3()));
        return new RelicFrames(caster,cast,List.copyOf(frames));
    });
    @Override public Type<RelicFrames> type() { return TYPE; }
    static void send(ServerPlayer owner, long cast, List<Frame> frames) {
        for (int start=0;start<frames.size();start+=LIMIT) PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner,
                new RelicFrames(owner.getId(),cast,List.copyOf(frames.subList(start,Math.min(start+LIMIT,frames.size())))));
    }
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,CODEC,(frames,context) -> context.enqueueWork(() -> RelicFlightRenderer.accept(frames)));
    }
}
