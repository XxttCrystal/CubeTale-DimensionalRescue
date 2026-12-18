package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.CharacterSelectionClient;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CharacterPackets {
    private CharacterPackets() {}

    public record Choices(UUID session, List<ResourceLocation> candidates, boolean rejected) implements CustomPacketPayload {
        public static final Type<Choices> TYPE = new Type<>(DimensionalRescue.id("character_choices"));
        static final StreamCodec<FriendlyByteBuf, Choices> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Choices::session,
                ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(Characters.MAX_ENTRIES)), Choices::candidates,
                ByteBufCodecs.BOOL, Choices::rejected, Choices::new);
        public Type<Choices> type() { return TYPE; }
    }

    public record Commit(UUID session, ResourceLocation character) implements CustomPacketPayload {
        public static final Type<Commit> TYPE = new Type<>(DimensionalRescue.id("choose_character"));
        static final StreamCodec<FriendlyByteBuf, Commit> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Commit::session, ResourceLocation.STREAM_CODEC, Commit::character, Commit::new);
        public Type<Commit> type() { return TYPE; }
    }

    public record Finished(Optional<ResourceLocation> character) implements CustomPacketPayload {
        public static final Type<Finished> TYPE = new Type<>(DimensionalRescue.id("character_selection_finished"));
        static final StreamCodec<FriendlyByteBuf, Finished> CODEC =
                ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC).map(Finished::new, Finished::character).cast();
        public Type<Finished> type() { return TYPE; }
    }

    public record AdmissionChoices(Choices choices) implements CustomPacketPayload {
        public static final Type<AdmissionChoices> TYPE = new Type<>(DimensionalRescue.id("admission_choices"));
        static final StreamCodec<FriendlyByteBuf, AdmissionChoices> CODEC = Choices.CODEC.map(AdmissionChoices::new, AdmissionChoices::choices);
        public Type<AdmissionChoices> type() { return TYPE; }
    }

    public record AdmissionCommit(Commit commit) implements CustomPacketPayload {
        public static final Type<AdmissionCommit> TYPE = new Type<>(DimensionalRescue.id("admission_commit"));
        static final StreamCodec<FriendlyByteBuf, AdmissionCommit> CODEC = Commit.CODEC.map(AdmissionCommit::new, AdmissionCommit::commit);
        public Type<AdmissionCommit> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2").optional();
        registrar.configurationToClient(AdmissionChoices.TYPE, AdmissionChoices.CODEC, (payload, context) ->
                CharacterSelectionClient.showAdmission(payload.choices(), context));
        registrar.configurationToServer(AdmissionCommit.TYPE, AdmissionCommit.CODEC, (payload, context) ->
                CharacterAdmission.commit(payload.commit(), context));
        registrar.playToClient(Choices.TYPE, Choices.CODEC, (payload, context) ->
                context.enqueueWork(() -> CharacterSelectionClient.show(payload)));
        registrar.playToClient(Finished.TYPE, Finished.CODEC, (payload, context) ->
                context.enqueueWork(() -> CharacterSelectionClient.finish(payload)));
        registrar.playToServer(Commit.TYPE, Commit.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) CharacterSelection.commit(player, payload);
        }));
    }
}
