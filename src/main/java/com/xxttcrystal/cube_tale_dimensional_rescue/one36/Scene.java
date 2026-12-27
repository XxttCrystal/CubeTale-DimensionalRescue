package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.one36.client.Scenes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Short-lived client render snapshots. Repeated snapshots also reach players arriving after a cast. */
public record Scene(ResourceLocation dimension, int owner, int slot, Vec3 at, float yaw, int detail, int ticks)
        implements CustomPacketPayload {
    private static final Type<Scene> TYPE = new Type<>(DimensionalRescue.id("136_scene"));
    private static final StreamCodec<FriendlyByteBuf, Scene> CODEC = StreamCodec.of((b, s) -> {
        b.writeResourceLocation(s.dimension);
        b.writeVarInt(s.owner);
        b.writeByte(s.slot);
        b.writeVec3(s.at);
        b.writeFloat(s.yaw);
        b.writeVarInt(s.detail);
        b.writeVarInt(s.ticks);
    }, b -> new Scene(b.readResourceLocation(), b.readVarInt(), b.readByte(), b.readVec3(), b.readFloat(), b.readVarInt(), b.readVarInt()));
    @Override public Type<Scene> type() { return TYPE; }
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (s, ctx) -> ctx.enqueueWork(() -> Scenes.accept(s)));
    }

    static void send(ServerLevel level, ServerPlayer p, int slot, Vec3 at, float yaw, int detail, int ticks) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 80,
                new Scene(level.dimension().location(), p.getId(), slot, at, yaw, detail, ticks));
    }
}
