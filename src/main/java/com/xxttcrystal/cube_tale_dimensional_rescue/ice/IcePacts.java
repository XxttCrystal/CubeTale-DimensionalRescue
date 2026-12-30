package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CharacterSkills;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class IcePacts {
    private static final int DURATION = 600;
    private static final String SAVED = DimensionalRescue.id("bound_pact").toString();
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final java.util.function.Supplier<AttachmentType<Link>> LINK = TYPES.register("ice_link",
            () -> AttachmentType.builder(Link::new).build());
    private static final class Link {
        UUID owner, partner;
        long until, recoveryReady, healReady;
        MobEffectInstance edge, pact;
    }

    private IcePacts() {}

    static void register(IEventBus bus) {
        TYPES.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var link = p.getExistingDataOrNull(LINK);
            if (link != null && !valid(p, link)) end(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.getPersistentData().contains(SAVED) && !p.hasData(LINK)) {
                // A server crash may save the effects without their runtime-only link.
                p.removeEffect(p.getPersistentData().getBoolean(SAVED) ? IceEffects.EDGE : IceEffects.PACT);
                p.getPersistentData().remove(SAVED);
            }
        });
    }

    /** Reset only the partner's strike timers. The pact still belongs to both players. */
    public static void refreshStrikes(ServerPlayer player) {
        var link = player.getExistingDataOrNull(LINK);
        if (link != null && player.getUUID().equals(link.partner)) {
            link.recoveryReady = 0;
            link.healReady = 0;
        }
    }

    static boolean free(ServerPlayer p) {
        return !p.hasData(LINK) && !p.hasEffect(IceEffects.EDGE) && !p.hasEffect(IceEffects.PACT);
    }

    private static List<Spell> four(ServerPlayer p) {
        return CharacterSkills.available(p).stream().limit(4).toList();
    }

    static void start(ServerPlayer owner, ServerPlayer partner) {
        Link link = new Link();
        link.owner = owner.getUUID();
        link.partner = partner.getUUID();
        link.until = owner.level().getGameTime() + DURATION;
        link.edge = new MobEffectInstance(IceEffects.EDGE, DURATION, 0, false, false, true);
        link.pact = new MobEffectInstance(IceEffects.PACT, DURATION, 0, false, false, true);
        for (ServerPlayer player : List.of(owner, partner)) {
            SpellCaster.refresh(player, four(player));
            Mana.setWithOverflow(player, Math.max(Mana.max(player), Mana.get(player)));
            player.setData(LINK, link);
            player.getPersistentData().putBoolean(SAVED, player == owner);
            player.addEffect(player == owner ? link.edge : link.pact, owner);
        }
    }

    private static boolean valid(ServerPlayer player, Link link) {
        if (player.level().getGameTime() >= link.until) return false;
        var online = player.server.getPlayerList();
        var caster = online.getPlayer(link.owner);
        var partner = online.getPlayer(link.partner);
        return caster != null && partner != null && caster.isAlive() && partner.isAlive()
                && caster.level() == partner.level() && IceSkills.owner(caster)
                && SpellRelations.isAlly(caster, partner)
                && caster.getExistingDataOrNull(LINK) == link && partner.getExistingDataOrNull(LINK) == link
                && caster.getEffect(IceEffects.EDGE) == link.edge && partner.getEffect(IceEffects.PACT) == link.pact;
    }

    /** Shared Frost Edge borrows the live caster's ice factor, never their attack or damage credit. */
    public static ServerPlayer onStrike(ServerPlayer p) {
        var link = p.getExistingDataOrNull(LINK);
        if (link == null || !p.getUUID().equals(link.partner) || !valid(p, link)) return p;
        var owner = p.server.getPlayerList().getPlayer(link.owner);
        long now = p.level().getGameTime();
        double current = Vitality.getLogicalHealth(p);
        double half = p.getMaxHealth() * .5;
        if (current > half && now >= link.recoveryReady) {
            link.recoveryReady = now + 60;
            for (var member : List.of(owner, p)) {
                SpellCaster.advanceRecovery(member, four(member), 20);
                IceFx.at(member, IceFx.Kind.ECHO);
            }
        } else if (current < half && now >= link.healReady) {
            link.healReady = now + 40;
            p.heal(6);
            owner.heal(6);
            IceFx.at(p, IceFx.Kind.HEAL);
            IceFx.at(owner, IceFx.Kind.HEAL);
        }
        return owner;
    }

    static void end(ServerPlayer player) {
        var link = player.getExistingDataOrNull(LINK);
        if (link == null) return;
        for (UUID id : List.of(link.owner, link.partner)) {
            var p = id.equals(player.getUUID()) ? player : player.server.getPlayerList().getPlayer(id);
            if (p == null || p.getExistingDataOrNull(LINK) != link) continue;
            p.removeData(LINK);
            p.getPersistentData().remove(SAVED);
            var effect = id.equals(link.owner) ? link.edge : link.pact;
            if (p.getEffect(effect.getEffect()) == effect) p.removeEffect(effect.getEffect());
            IceFx.at(p, IceFx.Kind.EXPIRE);
        }
    }
}
