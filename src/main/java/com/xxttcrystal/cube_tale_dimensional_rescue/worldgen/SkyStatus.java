package com.xxttcrystal.cube_tale_dimensional_rescue.worldgen;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.lang.ref.WeakReference;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SkyStatus(boolean enabled) implements CustomPacketPayload {
    private static final Type<SkyStatus> TYPE = new Type<>(DimensionalRescue.id("sky_status"));
    private static final StreamCodec<FriendlyByteBuf,SkyStatus> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL,SkyStatus::enabled,SkyStatus::new);
    private static volatile WeakReference<Connection> active = new WeakReference<>(null);

    @Override public Type<SkyStatus> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,CODEC,(packet,context) ->
                active = new WeakReference<>(packet.enabled() ? context.connection() : null));
    }

    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            PacketDistributor.sendToPlayer(player,new SkyStatus(SkyWorld.active(player.server.overworld())));
    }

    public static boolean active(Connection connection) { return connection!=null && active.get()==connection; }
}
