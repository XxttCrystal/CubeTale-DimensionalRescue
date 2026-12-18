package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ThreefoldEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ThreefoldDash;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.GroundFracture;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record ThreefoldCue(Style style, int caster, long castTick, Vec3 origin, Vec3 end, @Nullable GroundFracture fracture) implements CustomPacketPayload {
    public enum Style { FOREHAND, BACKHAND, CLEAVE, LUNGE, DRIVE, CLARITY }
    private static final Type<ThreefoldCue> TYPE = new Type<>(DimensionalRescue.id("threefold_cue"));
    private static final StreamCodec<FriendlyByteBuf, ThreefoldCue> CODEC = StreamCodec.of((buffer, cue) -> {
        buffer.writeEnum(cue.style()); buffer.writeVarInt(cue.caster()); buffer.writeLong(cue.castTick());
        buffer.writeVec3(cue.origin()); buffer.writeVec3(cue.end());
        buffer.writeNullable(cue.fracture(), (out, path) -> out.writeNbt(path.save()));
    }, buffer -> new ThreefoldCue(buffer.readEnum(Style.class), buffer.readVarInt(), buffer.readLong(), buffer.readVec3(), buffer.readVec3(),
            buffer.readNullable(in -> GroundFracture.load(Objects.requireNonNull(in.readNbt())))));

    @Override public Type<ThreefoldCue> type() { return TYPE; }
    static void send(ServerPlayer player, Style style, Vec3 origin, Vec3 end) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ThreefoldCue(style, player.getId(), player.level().getGameTime(), origin, end, null));
    }
    static void segment(ServerPlayer player, long tick, Vec3 origin, Vec3 end) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ThreefoldCue(Style.LUNGE, player.getId(), tick, origin, end, null));
    }
    static void drive(ServerPlayer player, long tick, Vec3 origin, Vec3 end) {
        PacketDistributor.sendToPlayer(player, new ThreefoldCue(Style.DRIVE, player.getId(), tick, origin, end, null));
    }
    static void cleave(ServerPlayer player, Vec3 origin, Vec3 end, @Nullable GroundFracture path) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ThreefoldCue(Style.CLEAVE, player.getId(), player.level().getGameTime(), origin, end, path));
    }
    public record DashFinished(long castTick) implements CustomPacketPayload {
        private static final Type<DashFinished> TYPE = new Type<>(DimensionalRescue.id("threefold_dash_finished"));
        private static final StreamCodec<FriendlyByteBuf, DashFinished> CODEC = StreamCodec.of(
                (out, ack) -> out.writeLong(ack.castTick()), in -> new DashFinished(in.readLong()));
        @Override public Type<DashFinished> type() { return TYPE; }
    }
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToClient(TYPE, CODEC, (cue, context) -> context.enqueueWork(() -> {
            if (cue.style() == Style.CLARITY) com.xxttcrystal.cube_tale_dimensional_rescue.client.ClarityEffects.flash(cue);
            else if (cue.style() == Style.DRIVE) ThreefoldDash.start(cue);
            else ThreefoldEffects.accept(cue);
        }));
        registrar.playToServer(DashFinished.TYPE, DashFinished.CODEC, (ack, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) ThreefoldRotation.finishDash(player, ack.castTick());
        }));
    }
}
