package com.xxttcrystal.cube_tale_dimensional_rescue.roll;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.RollFeedback;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record RollDodge(int actor, Vec3 at) implements CustomPacketPayload {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND =
            SOUNDS.register("roll_dodge", SoundEvent::createVariableRangeEvent);
    private static final Type<RollDodge> TYPE = new Type<>(DimensionalRescue.id("roll_dodge"));
    private static final StreamCodec<FriendlyByteBuf, RollDodge> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeVarInt(cue.actor);
        buf.writeVec3(cue.at);
    }, buf -> new RollDodge(buf.readVarInt(), buf.readVec3()));

    @Override public Type<RollDodge> type() { return TYPE; }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").playToClient(
                TYPE, CODEC, (cue, ctx) -> ctx.enqueueWork(() -> RollFeedback.show(cue))));
    }

    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new RollDodge(player.getId(), player.position()));
    }
}
