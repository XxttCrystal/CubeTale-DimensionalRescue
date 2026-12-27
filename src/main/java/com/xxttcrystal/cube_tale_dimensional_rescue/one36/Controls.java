package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.player.PlayerGameplayPayloadEvent;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** No target IDs, positions, stacks, mana totals or unbounded scroll amounts are trusted from the client. */
public enum Controls implements CustomPacketPayload {
    PRESS, RELEASE, BLINK, NEARER, FARTHER;

    private static final Type<Controls> TYPE = new Type<>(DimensionalRescue.id("136_input"));
    private static final StreamCodec<FriendlyByteBuf, Controls> CODEC =
            StreamCodec.of(FriendlyByteBuf::writeEnum, b -> b.readEnum(Controls.class));
    @Override public Type<Controls> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (key, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer p) || !One36.owner(p)) return;
            if (key == RELEASE) {
                if (PlayerGameplayPayloadEvent.allows(p, key)) TenthSlot.release(p);
                else TenthSlot.stop(p);
                return;
            }
            if (!One36.active(p) || ActionRestrictions.stunned(p) || !PlayerGameplayPayloadEvent.allows(p, key)) return;
            switch (key) {
                case PRESS -> TenthSlot.press(p);
                case BLINK -> Binding.blink(p);
                case NEARER, FARTHER -> {
                    int step = key == NEARER ? -1 : 1;
                    if (Poltergeist.distance(p) > 0) Poltergeist.adjust(p, step);
                    else if (doorSelected(p)) DoorMaker.adjust(p, step);
                }
                default -> {}
            }
        }));
        Scene.register(event);
    }

    public static boolean doorSelected(Player p) {
        return ActiveSpellSlots.entry(p, ActiveSpellSlots.selected(p))
                .filter(s -> s.characterSkill() && s.spell().equals(One36.DOOR.getId())).isPresent();
    }
}
