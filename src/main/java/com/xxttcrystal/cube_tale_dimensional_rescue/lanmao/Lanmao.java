package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageSettlement;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.form.FormDefinition;
import com.xxttcrystal.cube_tale_magic_lib.api.form.FormPassive;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.PlayerHealthChangeEvent;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.List;
import java.util.function.Supplier;
import net.combat_roll.api.CombatRoll;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

/** Melody is measured in tenths of one percent. It is never converted to or from Mana. */
public final class Lanmao {
    private Lanmao() {}
    public static final ResourceLocation LIGHT = id("lanmao_light"), DARK = id("lanmao_dark");
    private static final ResourceLocation TRANSFER = id("melodic_transfer"), POWER = id("melodic_power");
    private static final DeferredRegister<FormDefinition> FORMS = DeferredRegister.create(PlayerForms.KEY, DimensionalRescue.MOD_ID);
    static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    public static final Supplier<AttachmentType<Integer>> MELODY = TYPES.register("melody", () ->
            AttachmentType.builder(() -> 1000).serialize(Codec.intRange(0, 1000)).copyOnDeath()
                    .sync((holder, viewer) -> holder == viewer, ByteBufCodecs.VAR_INT).build());

    // Dimension presence works beyond entity tracking range. No player's music preference is sent to the server.
    private static final Supplier<AttachmentType<Boolean>> PRESENT = TYPES.register("performer_present", () ->
            AttachmentType.builder(() -> false).sync((holder, viewer) -> holder == viewer, ByteBufCodecs.BOOL).build());
    public static boolean present(Player p) { return Boolean.TRUE.equals(p.getExistingDataOrNull(PRESENT)); }

    // Absolute world times survive a relog. Only the performer receives the resource and private cooldowns.
    static final Supplier<AttachmentType<Long>> SHOT = clock("liufeng_ready"), SWITCH = clock("liufeng_switch"),
            ECHO = clock("polyphony_until"), FINALE = clock("curtain_until"), BURST = clock("inspiration_until"),
            REST = clock("exhaustion_until"), BATTLE = clock("curtain_battle_until"), REFUND = clock("chord_refund");
    static final Supplier<AttachmentType<Integer>> USES = TYPES.register("curtain_per_battle", () ->
            AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath()
                    .sync((h, v) -> h == v, ByteBufCodecs.VAR_INT).build());
    static final Supplier<AttachmentType<Performance>> LIVE = TYPES.register("lanmao_performance",
            () -> AttachmentType.builder(Performance::new).build());

    private static Supplier<AttachmentType<Long>> clock(String key) {
        return TYPES.register(key, () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath()
                .sync((h, v) -> h == v, ByteBufCodecs.VAR_LONG).build());
    }

    public static List<Entry> modifiers() {
        return List.of(new Entry(Attributes.MOVEMENT_SPEED, .15, ADD_MULTIPLIED_BASE),
                new Entry(CombatRoll.Attributes.COUNT.entry, 1, ADD_VALUE),
                new Entry(CombatRoll.Attributes.DISTANCE.entry, .10, ADD_MULTIPLIED_BASE),
                new Entry(ModAttributes.get("dodge_chance"), .10, ADD_VALUE),
                new Entry(ModAttributes.get("armor_penetration"), 6, ADD_VALUE));
    }

    public static void register(IEventBus bus) {
        FORMS.register(LIGHT.getPath(), () -> form(LIGHT, false));
        FORMS.register(DARK.getPath(), () -> form(DARK, true));
        FORMS.register(bus);
        TYPES.register(bus);
        LanmaoSkills.register(bus);
        ScoreEffects.register(bus);
        MusicNote.register(bus);
        ScoreSound.register(bus);
        bus.addListener(ScoreCue::register);
        NeoForge.EVENT_BUS.addListener(Lanmao::tick);
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, event -> {
            if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
            boolean performing = level.players().stream().anyMatch(p -> owner(p) && p.isAlive() && !p.isSpectator());
            for (var viewer : level.players()) {
                if (present(viewer) != performing) viewer.setData(PRESENT, performing);
            }
        });
        NeoForge.EVENT_BUS.addListener(Lanmao::damage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerHealthChangeEvent.class, event -> {
            if (event.proposedHealth() < 1 && owner(event.player()) && burst(event.player())) event.replaceWith(1);
        });
        NeoForge.EVENT_BUS.addListener(SpellEvent.PreCast.class, event -> {
            var ctx = event.context();
            if (ctx.caster() instanceof ServerPlayer p && owner(p) && requiresMana(ctx)) {
                p.displayClientMessage(Component.translatable("message.cube_tale_dimensional_rescue.melody_only"), true);
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SpellEvent.Resolve.class, event -> {
            if (event.context().caster() instanceof ServerPlayer p && owner(p)
                    && (requiresMana(event.context()) || event.manaCost() > 0)) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer p) clearLive(p);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer p) clearLive(p);
        });
    }

    private static boolean requiresMana(SpellCastContext ctx) {
        return ctx.spell().manaCost(ctx) > 0 || ctx.spell().spendRemainingMana();
    }

    private static FormDefinition form(ResourceLocation key, boolean dark) {
        String prefix = "form." + key.toLanguageKey();
        return new FormDefinition(Component.translatable(prefix + ".name"), Component.translatable(prefix + ".description"),
                id("hud/" + key.getPath()), List.of(new FormPassive() {
            @Override public void onActivate(ServerPlayer p, Activation reason) {
                if (owner(p)) updateTransfer(p, dark);
            }
            @Override public void onRemove(ServerPlayer p, Removal reason) {
                strength(p, dark).removeModifier(TRANSFER);
            }
        }), List.of(), List.of());
    }

    public static boolean owner(Player p) { return Characters.selectedId(p).filter(Characters.LANMAO::equals).isPresent(); }
    static boolean active(ServerPlayer p) {
        return owner(p) && p.isAlive() && !p.isSpectator() && !CharacterSelection.locked(p) && !PlayerRescue.downed(p);
    }
    public static boolean dark(Player p) { return PlayerForms.currentId(p).filter(DARK::equals).isPresent(); }
    static long now(Player p) { return p.level().getGameTime(); }
    static long at(Player p, Supplier<AttachmentType<Long>> key) {
        Long time = p.getExistingDataOrNull(key);
        return time == null ? 0 : time;
    }
    static int left(Player p, Supplier<AttachmentType<Long>> key) {
        return (int)Math.clamp(at(p, key) - now(p), 0L, Integer.MAX_VALUE);
    }
    public static int finaleTicks(Player p) { return Math.max(left(p, FINALE), left(p, BURST)); }
    public static boolean burst(Player p) { return left(p, BURST) > 0; }
    public static int restTicks(Player p) { return left(p, REST); }
    public static int echoTicks(Player p) { return left(p, ECHO); }
    public static int weaponTicks(Player p, boolean switchForm) { return left(p, switchForm ? SWITCH : SHOT); }
    public static int uses(Player p) {
        Integer count = p.getExistingDataOrNull(USES);
        return left(p, BATTLE) == 0 || count == null ? 0 : count;
    }
    public static int melody(Player p) {
        Integer units = p.getExistingDataOrNull(MELODY);
        return units == null ? 1000 : units;
    }

    static void adjust(ServerPlayer p, int delta) {
        int before = melody(p);
        int after = restTicks(p) > 0 ? 0 : burst(p) ? 800 : Math.clamp(before + delta, 0, 1000);
        if (before != after) {
            p.setData(MELODY, after);
            updatePower(p);
        }
        if (delta < 0 && restTicks(p) == 0) ScoreCue.spend(p, -delta);
    }

    private static void updatePower(ServerPlayer p) {
        modifier(p.getAttribute(ModAttributes.get("final_damage_multiplier")), POWER,
                Math.min(700, melody(p)) / 2000.0, ADD_MULTIPLIED_TOTAL);
    }

    private static void modifier(AttributeInstance instance, ResourceLocation key, double value,
                                 AttributeModifier.Operation operation) {
        var old = instance.getModifier(key);
        if (value <= 0) {
            if (old != null) instance.removeModifier(key);
        } else if (old == null || old.amount() != value) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(key, value, operation));
        }
    }

    private static AttributeInstance strength(Player p, boolean dark) {
        return p.getAttribute(ModAttributes.get(dark ? "dark_power" : "light_power"));
    }

    // Evaluate the same vanilla modifier groups without temporarily mutating a tracked attribute.
    private static double nativePower(AttributeInstance a) {
        if (!a.hasModifier(TRANSFER)) return a.getValue();
        var copy = new AttributeInstance(a.getAttribute(), unused -> {});
        copy.setBaseValue(a.getBaseValue());
        for (var m : a.getModifiers()) if (!m.id().equals(TRANSFER)) copy.addTransientModifier(m);
        return copy.getValue();
    }
    private static double conversion(Player p, boolean dark) {
        return .5 * Math.max(0, nativePower(strength(p, !dark)) - 1);
    }
    static void updateTransfer(ServerPlayer p, boolean dark) {
        strength(p, !dark).removeModifier(TRANSFER);
        var to = strength(p, dark);
        // Use an additive modifier in the ordinary case. Compensate for external percentage modifiers.
        double base = 1, total = 1;
        for (var m : to.getModifiers()) {
            if (m.operation() == ADD_MULTIPLIED_BASE) base += m.amount();
            if (m.operation() == ADD_MULTIPLIED_TOTAL) total *= 1 + m.amount();
        }
        double scale = base * total;
        modifier(to, TRANSFER, scale > 0 ? conversion(p, dark) / scale : 0, ADD_VALUE);
    }
    public static double factor(Player p, boolean dark) {
        double elemental = nativePower(strength(p, dark)) + conversion(p, dark);
        return ModAttributes.value(p, "spell_power") * 1.3 * elemental;
    }

    static boolean changeVoice(ServerPlayer p, ResourceLocation form) {
        // The generic form switch clamps surplus mana. Changing melody must leave that reserve intact.
        double mana = Mana.get(p);
        if (!PlayerForms.set(p, form)) return false;
        if (mana > Mana.max(p)) Mana.setWithOverflow(p, mana);
        return true;
    }

    public static void enter(ServerPlayer p) {
        if (!p.hasData(MELODY)) p.setData(MELODY, 1000);
        changeVoice(p, LIGHT);
        restore(p);
    }
    public static void restore(ServerPlayer p) {
        if (PlayerForms.currentId(p).filter(x -> x.equals(LIGHT) || x.equals(DARK)).isEmpty()) changeVoice(p, LIGHT);
        updateTransfer(p, dark(p));
        updatePower(p);
    }
    private static void clearLive(ServerPlayer p) {
        var live = p.getExistingDataOrNull(LIVE);
        if (live != null) live.clear(p);
        p.removeData(LIVE);
    }
    public static void leave(ServerPlayer p) {
        SpellCaster.activeCast(p).filter(ctx -> ctx.spell() == LanmaoSkills.ASCENT.get())
                .ifPresent(ctx -> SpellCaster.cancel(p, ctx.castId()));
        SpellPipeline.cancelCharacterChain(p, LanmaoSkills.CURTAIN, CastEndReason.INTERRUPTED_CONDITION);
        if (PlayerForms.currentId(p).filter(x -> x.equals(LIGHT) || x.equals(DARK)).isPresent()) PlayerForms.clear(p);
        clearLive(p);
        ScoreCue.cast(p, ScoreCue.Kind.CLEAR);
        for (var key : List.of(ECHO, FINALE, BURST)) p.removeData(key);
        strength(p, false).removeModifier(TRANSFER);
        strength(p, true).removeModifier(TRANSFER);
        p.getAttribute(ModAttributes.get("final_damage_multiplier")).removeModifier(POWER);
    }

    private static void damage(LivingDamageEvent.Post event) {
        var target = event.getEntity();
        if (target.level().isClientSide || DamageSettlement.of(event).total() <= 0) return;
        var source = event.getSource();
        if (source.getDirectEntity() instanceof MusicNote note) note.settled();
        if (source.getEntity() instanceof ServerPlayer p && owner(p) && IceCombat.hostileHit(p, target)) {
            if (uses(p) > 0) p.setData(BATTLE, now(p) + 300);
            var direct = source.getDirectEntity();
            if (dark(p) && (direct == p && source.is(DamageTypes.PLAYER_ATTACK)
                    || direct instanceof Projectile && !(direct instanceof MusicNote))) ScoreEffects.stasis(p, target, 1);
        }
        if (target instanceof ServerPlayer p && owner(p) && uses(p) > 0
                && source.getEntity() instanceof LivingEntity attacker && IceCombat.hostileHit(p, attacker))
            p.setData(BATTLE, now(p) + 300);
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !owner(p) || !p.isAlive()) return;
        if (PlayerForms.currentId(p).isEmpty()) changeVoice(p, LIGHT);
        updateTransfer(p, dark(p));
        p.getData(LIVE).tick(p);
        if (active(p)) adjust(p, 1);
    }
}
