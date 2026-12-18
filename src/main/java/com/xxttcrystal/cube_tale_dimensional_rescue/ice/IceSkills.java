package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.registry.ElementTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration order is also the character's fixed skill order. */
public final class IceSkills {
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, Spell> CHAIN = SPELLS.register("frost_chain", FrostChain::new);
    public static final DeferredHolder<Spell, Spell> SLASH = SPELLS.register("rending_frost", RendingFrost::new);
    public static final DeferredHolder<Spell, Spell> COMMAND = SPELLS.register("frost_command", FrostCommand::new);
    public static final DeferredHolder<Spell, Spell> COFFIN = SPELLS.register("ice_coffin", FrostCoffin::new);
    public static final DeferredHolder<Spell, Spell> PACT = SPELLS.register("winter_pact", WinterPact::new);
    public static final List<DeferredHolder<Spell, Spell>> ORDER = List.of(CHAIN, SLASH, COMMAND, COFFIN, PACT);

    private IceSkills() {}

    static SpellIndicator.Placed blocked(Vec3 at) {
        return new SpellIndicator.Placed(SpellIndicator.ring(SpellIndicator.Anchor.TARGET, .45f, 0xCBFF626B), at);
    }

    public static boolean owner(Player player) {
        return Characters.selectedId(player).filter(Characters.ICE::equals).isPresent();
    }

    public static void register(IEventBus bus) {
        SPELLS.register(bus);
        IceEntities.register(bus);
        IcePacts.register(bus);
        IceFx.PARTICLES.register(bus);
        IceFx.SOUNDS.register(bus);
        bus.addListener(IceFx::register);
    }

    public static void leave(ServerPlayer player) {
        IcePacts.end(player);
        IceEntities.dismiss(player);
    }

    abstract static class Skill extends Spell {
        Skill(SpellProperties.Builder builder) {
            super(builder.primaryElement(ElementTypes.WATER.getKey()).level(1, 1).noBook().build());
        }

        @Override public final boolean characterSkill() { return true; }

        @Override public final CastResult checkPreCast(SpellCastContext ctx) {
            if (!(ctx.caster() instanceof ServerPlayer p) || !owner(p) || PlayerRescue.downed(p))
                return CastResult.fail(CastFailure.NOT_LEARNED);
            ctx.data().putBoolean("sneaking", p.isShiftKeyDown());
            return prepare(p, ctx);
        }

        CastResult prepare(ServerPlayer player, SpellCastContext ctx) { return CastResult.success(); }

        @Override public boolean canContinue(SpellCastContext ctx) {
            return ctx.caster() instanceof ServerPlayer p && owner(p) && !PlayerRescue.downed(p);
        }

        static boolean sneaking(SpellCastContext ctx) { return ctx.data().getBoolean("sneaking"); }

        static CastResult reject(ServerPlayer player, String reason) {
            player.displayClientMessage(Component.translatable("ice.cube_tale_dimensional_rescue." + reason), true);
            return CastResult.fail(CastFailure.SPELL_REJECTED);
        }

        @Override public void onComplete(SpellCastContext ctx, CastEndReason reason) {
            if (ctx.properties().chantTicks() > 0 && ctx.resolveCount() == 0)
                IceFx.at(ctx.caster(), IceFx.Kind.CANCEL);
        }
    }
}
