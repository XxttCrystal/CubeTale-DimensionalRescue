package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellChainEndEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;
import static com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiSkills.*;

/** Exclusive manual chain. The head buys the stance, only subsequent segments deliver rain. */
public final class MaofeiStorm {
    private MaofeiStorm() {}
    private static final Supplier<AttachmentType<Integer>> ENERGY = Maofei.TYPES.register("fire_rain_energy",
            () -> AttachmentType.builder(() -> 0).sync(ByteBufCodecs.VAR_INT).build());
    private static final Supplier<AttachmentType<Long>> DRAIN = Maofei.TYPES.register("fire_rain_drain",
            () -> AttachmentType.builder(() -> 0L).build());

    public static int energy(LivingEntity p) {
        Integer amount = p.getExistingDataOrNull(ENERGY);
        return amount == null ? 0 : amount;
    }

    static boolean active(LivingEntity p) { return energy(p) > 0; }

    static void register() {
        ActionRestrictions.registerControlImmunity(MaofeiStorm::active);
        NeoForge.EVENT_BUS.addListener(MaofeiStorm::tick);
        NeoForge.EVENT_BUS.addListener((SpellChainEndEvent e) -> {
            if (e.caster() instanceof ServerPlayer p && e.chain().value() == STORM.get()) clear(p);
        });
        NeoForge.EVENT_BUS.addListener((SpellEvent.PreCast e) -> {
            if (active(e.context().caster()) && e.context().spell() != RAIN.get()) e.setCanceled(true);
        });
    }

    private static void update(ServerPlayer p, int energy) {
        p.setData(ENERGY, energy);
        p.getAttribute(Attributes.ATTACK_DAMAGE).addOrUpdateTransientModifier(new AttributeModifier(
                id("fire_rain"), (100 - energy) / 100.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        p.displayClientMessage(Component.translatable("message.cube_tale_dimensional_rescue.rain_energy", energy), true);
    }

    private static void clear(ServerPlayer p) {
        p.removeData(ENERGY);
        p.removeData(DRAIN);
        p.getAttribute(Attributes.ATTACK_DAMAGE).removeModifier(id("fire_rain"));
        p.displayClientMessage(Component.empty(), true);
    }

    static void resolve(SpellCastContext ctx) {
        var p = (ServerPlayer)ctx.caster();
        if (ctx.chain().segment() == 0) {
            p.setData(DRAIN, p.level().getGameTime() + 20);
            update(p, 100);
            return;
        }
        int remaining = energy(p) - 10;
        update(p, remaining);
        MaofeiFire.windup(p);
        ctx.target().position(ctx.level()).ifPresent(at -> MaofeiFire.rain(p, at));
        if (remaining < 10) ctx.finishChainOnCompletion();
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !active(p)) return;
        if (SpellCaster.chainStatus(p).filter(s -> s.chain().value() == STORM.get()).isEmpty()) {
            clear(p);
            return;
        }
        long now = p.level().getGameTime();
        if (now < p.getData(DRAIN)) return;
        p.setData(DRAIN, now + 20);
        int remaining = energy(p) - 3;
        if (remaining < 10) SpellPipeline.cancelCharacterChain(p, STORM, CastEndReason.INTERRUPTED_CONDITION);
        else update(p, remaining);
    }
}
