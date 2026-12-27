package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The spell order here is shared by the selection dossier and the five fixed character slots. */
public final class One36 {
    private One36() {}
    static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<Spell> SKILLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, Spell> BINDING = SKILLS.register("heavenly_binding", Binding::new);
    public static final DeferredHolder<Spell, Spell> DOOR = SKILLS.register("door_maker", DoorMaker.FACTORY);
    public static final DeferredHolder<Spell, Spell> BABEL = SKILLS.register("babel", Babel::new);
    public static final DeferredHolder<Spell, Spell> EDICTS = SKILLS.register("edicts", Edicts::new);
    public static final DeferredHolder<Spell, Spell> POLTERGEIST = SKILLS.register("poltergeist", Poltergeist.FACTORY);
    public static final List<DeferredHolder<Spell, Spell>> ORDER = List.of(BINDING, DOOR, BABEL, EDICTS, POLTERGEIST);
    public static final DeferredHolder<SpellChain, SpellChain> GATES = CHAINS.register("door_maker",
            () -> SpellChain.builder().head(DOOR).thenManual(DOOR, 2400).thenManual(DOOR, 2400).maxSegments(3).build());
    public static final DeferredHolder<SpellChain, SpellChain> TOWER = CHAINS.register("babel",
            () -> SpellChain.builder().head(BABEL).thenManual(BABEL, 300).maxSegments(2).build());

    // Non-persistent per-server data. Both ends of an interdimensional gate share one lifetime and budget.
    static final class World {
        final DoorMaker.Gates gates = new DoorMaker.Gates();
        final Babel.Rides rides = new Babel.Rides();
        final Edicts.Areas areas = new Edicts.Areas();
    }

    private static final Supplier<AttachmentType<World>> WORLD = TYPES.register("136_sessions",
            () -> AttachmentType.builder(World::new).build());

    static World existing(net.minecraft.server.MinecraftServer server) {
        return server == null ? null : server.overworld().getExistingDataOrNull(WORLD);
    }
    static World world(ServerPlayer p) { return p.server.overworld().getData(WORLD); }

    public static void register(IEventBus bus) {
        SKILLS.register(bus);
        CHAINS.register(bus);
        Binding.register(bus);
        TenthSlot.register();
        Babel.register();
        Edicts.register();
        TYPES.register(bus);
        bus.addListener(Controls::register);
        var events = NeoForge.EVENT_BUS;
        events.addListener((ServerTickEvent.Post event) -> {
            var server = event.getServer();
            var world = server.overworld().getExistingDataOrNull(WORLD);
            if (world == null) return;
            world.gates.tick(server);
            world.rides.tick(server);
            world.areas.tick(server);
        });
        events.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer p) {
                TenthSlot.stop(p);
                cleanup(p);
            }
        });
        events.addListener((ServerStoppingEvent event) -> {
            var world = event.getServer().overworld().getExistingDataOrNull(WORLD);
            if (world != null) world.rides.clear();
        });
    }

    public static boolean owner(Player p) { return Characters.selectedId(p).filter(Characters.ONE36::equals).isPresent(); }
    static boolean active(ServerPlayer p) {
        return p != null && p.isAlive() && !p.isSpectator() && owner(p) && !CharacterSelection.locked(p) && !PlayerRescue.downed(p);
    }

    private static void cleanup(ServerPlayer p) {
        var w = p.server.overworld().getExistingDataOrNull(WORLD);
        if (w == null) return;
        w.gates.remove(p);
        w.rides.remove(p);
        w.areas.remove(p);
    }

    public static void leave(ServerPlayer p) {
        TenthSlot.returnStack(p);
        Binding.clear(p);
        cleanup(p);
    }

    abstract static class Skill extends Spell {
        Skill(int seconds, double mana) {
            this(SpellProperties.builder(CastMode.INSTANT).cooldown(seconds * 20).manaCost(mana));
        }
        Skill(SpellProperties.Builder builder) { super(builder.level(1, 1).noBook().build()); }
        @Override public final boolean characterSkill() { return true; }
        @Override public final CastResult checkPreCast(SpellCastContext ctx) {
            if (!(ctx.caster() instanceof ServerPlayer p) || !active(p)) return CastResult.fail(CastFailure.INVALID_CASTER);
            return check(p, ctx);
        }
        CastResult check(ServerPlayer p, SpellCastContext ctx) { return CastResult.success(); }
        static CastResult reject(String reason) {
            return CastResult.fail(CastFailure.SPELL_REJECTED, text(reason));
        }
        static int stage(SpellCastContext ctx) { return ctx.chain() == null ? 0 : ctx.chain().segment(); }
        @Override public boolean reacquireOnManualRecast() { return true; }
    }

    static Component text(String key, Object... args) {
        return Component.translatable("one36.cube_tale_dimensional_rescue." + key, args);
    }

    static boolean valid(LivingEntity e) {
        return e != null && e.isAlive() && !e.isSpectator() && !(e instanceof Player p && CharacterSelection.locked(p));
    }
}
