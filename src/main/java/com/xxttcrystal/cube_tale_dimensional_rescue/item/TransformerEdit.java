package com.xxttcrystal.cube_tale_dimensional_rescue.item;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.TransformerScreen;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record TransformerEdit(InteractionHand hand, UUID session, String name) implements CustomPacketPayload {
    private static final Type<TransformerEdit> TYPE = new Type<>(DimensionalRescue.id("transformer_edit"));
    private static final StreamCodec<FriendlyByteBuf, TransformerEdit> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL.map(offhand -> offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                    hand -> hand == InteractionHand.OFF_HAND), TransformerEdit::hand,
            UUIDUtil.STREAM_CODEC, TransformerEdit::session, ByteBufCodecs.stringUtf8(16), TransformerEdit::name, TransformerEdit::new);

    public Type<TransformerEdit> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playBidirectional(TYPE, CODEC, (edit, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) BlackDragonTransformer.save(player, edit);
            else TransformerScreen.open(edit);
        }));
    }
}
