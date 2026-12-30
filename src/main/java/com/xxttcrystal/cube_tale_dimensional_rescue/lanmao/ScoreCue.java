package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client.ScoreScene;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A single world-space cue for a complete staff, chord or musical gesture. */
public record ScoreCue(int actor, Kind kind, Vec3 at, boolean dark, boolean red, int amount, float yaw)
        implements CustomPacketPayload {
    public enum Kind { SWITCH, FAN, GATHER, ASCENT, CADENCE, ECHO, FOLLOW, IMPACT, CHORD, FINALE, BURST, PULSE, RETURN, END, SPEND, CLEAR }
    private static final Type<ScoreCue> TYPE = new Type<>(DimensionalRescue.id("lanmao_score"));
    private static final StreamCodec<FriendlyByteBuf, ScoreCue> CODEC = StreamCodec.of((b, v) -> {
        b.writeVarInt(v.actor); b.writeEnum(v.kind); b.writeVec3(v.at); b.writeBoolean(v.dark);
        b.writeBoolean(v.red); b.writeVarInt(v.amount); b.writeFloat(v.yaw);
    }, b -> new ScoreCue(b.readVarInt(), b.readEnum(Kind.class), b.readVec3(), b.readBoolean(),
            b.readBoolean(), b.readVarInt(), b.readFloat()));
    @Override public Type<ScoreCue> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (cue, ctx) -> ctx.enqueueWork(() -> ScoreScene.show(cue)));
    }
    static void cast(ServerPlayer p, Kind kind) {
        at(p, kind, p.position(), Lanmao.dark(p), 0);
    }
    static void spend(ServerPlayer p, int units) { at(p, Kind.SPEND, p.position(), Lanmao.dark(p), units); }
    static void at(ServerPlayer p, Kind kind, Vec3 at, boolean dark, int amount) {
        boolean red = kind == Kind.IMPACT ? amount > 0 : kind == Kind.END || kind == Kind.RETURN
                || kind == Kind.PULSE || Lanmao.finaleTicks(p) > 0;
        PacketDistributor.sendToPlayersNear(p.serverLevel(), null, at.x, at.y, at.z, 48,
                new ScoreCue(p.getId(), kind, at, dark, red, amount, p.getYHeadRot()));
    }
}
