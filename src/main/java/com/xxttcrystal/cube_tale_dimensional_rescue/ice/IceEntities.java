package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.LivingDeathConfirmedEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class IceEntities {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<FrostGuard>> GUARD = TYPES.register("frost_guard",
            () -> EntityType.Builder.of(FrostGuard::new, MobCategory.MISC).sized(.74f, 2.24f)
                    .clientTrackingRange(8).updateInterval(1).noSave().noSummon().build(DimensionalRescue.id("frost_guard").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<IceStatue>> STATUE = TYPES.register("ice_statue",
            () -> EntityType.Builder.of(IceStatue::new, MobCategory.MISC).sized(1.36f, 2.65f)
                    .clientTrackingRange(8).updateInterval(2).noSave().noSummon().build(DimensionalRescue.id("ice_statue").toString()));
    private static final DeferredRegister<AttachmentType<?>> RUNTIME =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<State>> STATE = RUNTIME.register("ice_runtime", () -> AttachmentType.builder(State::new).build());

    // A guard or a revival candidate can be outside the client's tracking distance. Only send the
    // information required for the owner's range toggle, never other players' coordinates.
    record Readiness(int count, boolean charging, boolean canSeal) {
        static final Readiness EMPTY = new Readiness(0, false, false);
    }
    private static final Supplier<AttachmentType<Readiness>> READY = RUNTIME.register("ice_readiness",
            () -> AttachmentType.builder(() -> Readiness.EMPTY).sync((owner, to) -> owner == to,
                    StreamCodec.composite(ByteBufCodecs.VAR_INT, Readiness::count,
                            ByteBufCodecs.BOOL, Readiness::charging,
                            ByteBufCodecs.BOOL, Readiness::canSeal, Readiness::new)).build());

    static Readiness readiness(LivingEntity caster) {
        var state = caster.getExistingDataOrNull(READY);
        return state == null ? Readiness.EMPTY : state;
    }

    private static void syncReadiness(ServerPlayer p, State state) {
        var old = readiness(p);
        int count = state == null ? 0 : state.guards.size();
        boolean charging = state != null && state.guards.stream().anyMatch(FrostGuard::charging);
        boolean canSeal = p.tickCount % 5 == 0 ? FrostCoffin.available(p) : old.canSeal();
        if (old.count != count || old.charging != charging || old.canSeal != canSeal)
            p.setData(READY, new Readiness(count, charging, canSeal));
    }

    // These actors are temporary. The attachment is not copied across deaths or saved in player NBT.
    static final class State {
        final List<FrostGuard> guards = new ArrayList<>(4);
        final List<FrostChain.Pull> pulls = new ArrayList<>();
        final List<IceStatue> statues = new ArrayList<>();
        boolean confirmedDeath;
        IceStatue sealed;
        LivingEntity focus;
        long focusUntil;
    }

    private IceEntities() {}
    static State state(ServerPlayer player) { return player.getData(STATE); }

    static boolean waiting(ServerPlayer player) {
        State state = player.getExistingDataOrNull(STATE);
        boolean dead = state != null && state.confirmedDeath && player.isDeadOrDying();
        return (dead || player.isSpectator() && player.isAlive()) && !player.wonGame
                && !player.hasDisconnected() && !player.getTags().contains("spec") && !PlayerRescue.downed(player);
    }

    // This NeoForge build can retain a stale previous game type. Record the actual transition,
    // including across logout, and never grant creative mode on revival.
    private static final String ADVENTURE_BEFORE_SPECTATING =
            DimensionalRescue.id("adventure_before_spectating").toString();

    static GameType returnMode(ServerPlayer player) {
        var data = player.getPersistentData();
        boolean adventure = data.contains(ADVENTURE_BEFORE_SPECTATING)
                ? data.getBoolean(ADVENTURE_BEFORE_SPECTATING)
                : player.gameMode.getPreviousGameModeForPlayer() == GameType.ADVENTURE;
        return adventure ? GameType.ADVENTURE : GameType.SURVIVAL;
    }

    static void unseal(ServerPlayer player, IceStatue statue) {
        var state = player.getExistingDataOrNull(STATE);
        if (state != null && state.sealed == statue) state.sealed = null;
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        RUNTIME.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerEvent.PlayerChangeGameModeEvent.class, event -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            if (event.getNewGameMode() == GameType.SPECTATOR) {
                player.getPersistentData().putBoolean(ADVENTURE_BEFORE_SPECTATING,
                        event.getCurrentGameMode() == GameType.ADVENTURE);
            } else if (event.getCurrentGameMode() == GameType.SPECTATOR) {
                player.getPersistentData().remove(ADVENTURE_BEFORE_SPECTATING);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer attacker) focus(attacker, event.getEntity());
            if (event.getEntity() instanceof ServerPlayer victim && event.getSource().getEntity() instanceof LivingEntity enemy)
                focus(victim, enemy);
        });
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(GUARD.get(), FrostGuard.attributes().build());
            event.put(STATUE.get(), IceStatue.attributes().build());
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathConfirmedEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                IceSkills.leave(p);
                state(p).confirmedDeath = true;
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) IceSkills.leave(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            // Clear this player's own skills, but a spectator can watch another dimension while sealed.
            var state = p.getExistingDataOrNull(STATE);
            var seal = state == null ? null : state.sealed;
            if (state != null) state.sealed = null;
            IceSkills.leave(p);
            if (seal != null && !seal.isRemoved()) state(p).sealed = seal;
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone e) -> {
            if (e.getOriginal() instanceof ServerPlayer old) dismiss(old);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer player)) return;
            State state = player.getExistingDataOrNull(STATE);
            if (state == null) {
                if (player.isAlive() && IceSkills.owner(player)) syncReadiness(player, null);
                return;
            }
            if (state.confirmedDeath) return;
            if (state.focus != null && (state.focusUntil <= player.level().getGameTime()
                    || !TargetSelector.canLock(player, state.focus))) state.focus = null;
            state.guards.removeIf(guard -> !guard.isAlive() || guard.level() != player.level());
            state.statues.removeIf(statue -> statue.isRemoved() || statue.level() != player.level());
            if (IceSkills.owner(player)) syncReadiness(player, state);
            if (PlayerRescue.downed(player) || !IceSkills.owner(player)) state.pulls.clear();
            else for (var pull : List.copyOf(state.pulls)) if (pull.finished(player)) state.pulls.remove(pull);
        });
    }

    private static void focus(ServerPlayer p, LivingEntity other) {
        if (!IceSkills.owner(p) || !IceCombat.enemy(p, other) || !TargetSelector.canLock(p, other)) return;
        var state = state(p);
        state.focus = other;
        state.focusUntil = p.level().getGameTime() + 120;
    }

    static void dismiss(ServerPlayer player) {
        if (player.hasData(READY)) player.removeData(READY);
        State state = player.getExistingDataOrNull(STATE);
        if (state == null) return;
        player.removeData(STATE);
        state.guards.forEach(FrostGuard::discard);
        state.statues.forEach(IceStatue::discard);
        if (state.sealed != null) state.sealed.discard();
    }
}
