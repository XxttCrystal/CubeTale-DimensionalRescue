package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_magic_lib.api.animation.PlayerAnimations;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageSettlement;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.GroundFractureEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ShockShell;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ShockShells;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.Shockwave;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.Shockwaves;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.GroundFracture;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class RelicSalvo extends Spell {
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<Spell, Spell> SKILL = SPELLS.register("relic_salvo", RelicSalvo::new);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<State>> ACTIVE = ATTACHMENTS.register("relic_salvo_active", () -> AttachmentType.builder(State::new).build());
    private static final Supplier<AttachmentType<Long>> BRACED_UNTIL = ATTACHMENTS.register("relic_salvo_braced_until", () -> AttachmentType.builder(() -> 0L).sync(ByteBufCodecs.VAR_LONG).build());
    private static final ResourceLocation SLOW = DimensionalRescue.id("relic_salvo_braced");
    private static final Shockwave EARTH_WAVE = Shockwave.builder().outward(.35f,2.5f).duration(7).width(.23f)
            .color(0xEDC184,0x986842).alpha(.8f,0).pixel(12).build();
    private static final ShockShell EARTH_SHELL = ShockShell.builder().radii(0,2.5f).duration(10).thickness(.26f)
            .color(0xA96936,0xE9C67D).alpha(.78f,0).fade(Shockwave.Easing.EASE_OUT).build();
    private static final ThreadLocal<Boolean> IN_PULSE = new ThreadLocal<>();
    static final float SEARCH_RADIUS = 12;
    static final SpellVolume SPEAR_BOX = SpellVolume.box(8,8,8);
    private static final SpellVolume AXE_BOX = SpellVolume.box(6,6,6);
    private static final TargetRule SPEAR_RULE = TargetRule.NONE.withIndicators(SpellIndicator.volume(SpellIndicator.Anchor.TARGET, SPEAR_BOX, 0x905CA8FF));
    private static final TargetRule SWORD_RULE = TargetRule.NONE.withIndicators(SpellIndicator.sphere(SpellIndicator.Anchor.CASTER, SEARCH_RADIUS, 0x8865CFAC));
    private static final TargetRule AXE_RULE = TargetRule.NONE.withIndicators(SpellIndicator.volume(SpellIndicator.Anchor.TARGET, AXE_BOX, 0x907D6538));

    record Strike(Weapon weapon, double power, OffensiveSnapshot offense) {
        DamageSource source(ServerPlayer owner, Vec3 pos) {
            var type = switch (weapon) { case SPEAR -> ModDamageTypes.LIGHTNING; case SWORD -> ModDamageTypes.WIND; case AXE -> ModDamageTypes.EARTH; };
            var branch = switch (weapon) { case SPEAR -> DamageBranches.LIGHTNING; case SWORD -> DamageBranches.WIND; case AXE -> DamageBranches.EARTH; };
            return DamageHelper.source(owner.level(), type, branch.getKey(), owner, owner, pos, offense);
        }
        boolean hit(ServerPlayer owner, LivingEntity target, Vec3 pos, double scale) {
            return SpellDamage.hurt(target, source(owner,pos), AttributeMath.amount(power*scale));
        }
    }
    private static final class State {
        Level level;
        final List<RelicVolley> volleys = new ArrayList<>();
        Strike guard;
        long until, nextCounter;
    }
    private RelicSalvo() { super(SpellProperties.builder(CastMode.INSTANT).charges(3,50).cooldown(220).manaCost(45).noBook().build()); }
    @Override public boolean characterSkill() { return true; }
    @Override public TargetRule targetRule() { return TargetRule.NONE; }
    @Override public TargetRule targetRule(LivingEntity caster, int form) {
        if (!(caster instanceof Player player)) return TargetRule.NONE;
        return StariverPassives.sequenceWeapon(player).map(weapon -> switch (weapon) {
            case SPEAR -> SPEAR_RULE; case SWORD -> SWORD_RULE; case AXE -> AXE_RULE;
        }).orElse(TargetRule.NONE);
    }
    static Vec3 spearBase(LivingEntity caster) { return TargetSelector.aimPoint(caster, 24, BlackDragonSpells::enemy).add(0,-4,0); }
    private static Vec3 axeBase(Player player) { return player.position().add(0,-1,0); }
    @Override public SpellTarget previewTarget(LivingEntity caster, int level, int segment) {
        var rule = targetRule(caster, 0);
        if (rule == SPEAR_RULE) return new SpellTarget.PositionTarget(spearBase(caster));
        return rule == AXE_RULE ? new SpellTarget.PositionTarget(axeBase((Player)caster)) : SpellTarget.NONE;
    }
    public static void register(IEventBus bus) {
        SPELLS.register(bus); ATTACHMENTS.register(bus); bus.addListener(RelicFrames::register);
        ActionRestrictions.registerControlImmunity(entity -> entity instanceof Player player && braced(player));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> { if (event.getEntity() instanceof ServerPlayer player) tick(player); });
        NeoForge.EVENT_BUS.addListener(RelicSalvo::attacked);
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> { if (event.getEntity() instanceof ServerPlayer player) cancel(player); });
    }
    @Override public void onResolve(SpellCastContext context) {
        if (context.caster() instanceof ServerPlayer owner)
            StariverPassives.castInSequence(owner, weapon -> strike(context, owner, weapon));
    }

    private void strike(SpellCastContext context, ServerPlayer owner, Weapon weapon) {
        String element = switch (weapon) { case SPEAR -> "lightning"; case SWORD -> "wind"; case AXE -> "earth"; };
        var strike = new Strike(weapon, owner.getAttributeValue(Attributes.ATTACK_DAMAGE)*Math.sqrt(context.power()*context.elementPower(element)), OffensiveSnapshot.capture(owner));
        var state = owner.getData(ACTIVE);
        state.level = owner.level();
        long now = owner.level().getGameTime();
        if (weapon == Weapon.AXE) {
            if (state.guard == null || state.until <= now) state.nextCounter = now;
            state.guard = strike; state.until = now + 80;
            owner.setData(BRACED_UNTIL, state.until);
            ContentEffects.clearControls(owner);
            var speed = owner.getAttribute(Attributes.MOVEMENT_SPEED);
            speed.removeModifier(SLOW);
            speed.addTransientModifier(new AttributeModifier(SLOW,-.30,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            PlayerAnimations.play(owner,DimensionalRescue.id("threefold_cleave"));
            pulse(owner,strike);
        } else {
            var volley = new RelicVolley(owner,strike,now);
            if (!volley.empty()) state.volleys.add(volley);
            owner.level().playSound(null,owner.blockPosition(),weapon == Weapon.SPEAR ? SoundEvents.TRIDENT_THROW.value() : SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.PLAYERS,.9f,1.2f);
        }
    }
    public static void renew(ServerPlayer owner) {
        var state = owner.getExistingDataOrNull(ACTIVE);
        if (state == null || state.guard == null) return;
        state.nextCounter = 0;
        state.until = owner.level().getGameTime() + 80;
        owner.setData(BRACED_UNTIL, state.until);
    }

    private static void tick(ServerPlayer owner) {
        var state = owner.getExistingDataOrNull(ACTIVE);
        if (state == null) return;
        if (!owner.isAlive() || owner.level()!=state.level || !StariverPassives.isStariver(owner)) { cancel(owner); return; }
        long now = owner.level().getGameTime();
        state.volleys.removeIf(volley -> volley.tick(owner,now));
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(owner)) return;
        if (state.guard != null && now >= state.until) { state.guard = null; owner.removeData(BRACED_UNTIL);owner.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(SLOW); }
        if (state.guard == null && state.volleys.isEmpty()) owner.removeData(ACTIVE);
    }

    private static boolean braced(Player player) {
        var until = player.getExistingDataOrNull(BRACED_UNTIL);
        return until != null && player.level().getGameTime() < until;
    }
    public static void cancel(ServerPlayer owner) {
        if (!owner.hasData(ACTIVE)) return;
        owner.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(SLOW);
        owner.removeData(BRACED_UNTIL);
        owner.removeData(ACTIVE);
    }
    private static void attacked(LivingDamageEvent.Post event) {
        var victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || IN_PULSE.get()!=null || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || SpellRelations.isAlly(attacker,victim) || DamageSettlement.of(event).total() <= 0) return;
        long now = level.getGameTime();
        for (var owner : level.players()) {
            var state = owner.getExistingDataOrNull(ACTIVE);
            if (state == null || state.guard == null || now >= state.until || now < state.nextCounter || !owner.isAlive()
                    || SpellRelations.isAlly(owner,attacker) || !SpellRelations.isAlly(owner,victim) || !AXE_BOX.intersects(axeBase(owner),victim.getBoundingBox())) continue;
            state.nextCounter = now + 20;
            pulse(owner,state.guard);
        }
    }
    private static void pulse(ServerPlayer owner, Strike strike) {
        Vec3 base = axeBase(owner);
        var level = owner.serverLevel();
        IN_PULSE.set(true);
        try {
            for (var target : level.getEntitiesOfClass(LivingEntity.class, AXE_BOX.bounds(base), entity -> entity.isAlive() && !entity.isSpectator())) {
                if (SpellRelations.isAlly(owner,target)) Vitality.grantAbsorption(target,10,15);
                else if (BlackDragonSpells.enemy(owner,target)) strike.hit(owner,target,owner.position(),1.25);
            }
        } finally { IN_PULSE.remove(); }
        Shockwaves.spawn(level,owner.position().add(0,.12,0),EARTH_WAVE);
        ShockShells.spawn(level,owner.position().add(0,owner.getBbHeight()*.45,0),EARTH_SHELL);
        var fractures = new ArrayList<GroundFracture>();
        double offset = owner.getRandom().nextDouble() * Math.PI * 2;
        for (int index=0;index<8;index++) {
            double angle = offset + 2 * Math.PI * index / 8;
            var fracture = GroundFracture.trace(owner,new Vec3(Math.cos(angle),0,Math.sin(angle)),2.8,.64);
            if (fracture != null) fractures.add(fracture);
        }
        if (!fractures.isEmpty()) GroundFractureEffects.spawn(level,owner.position(),fractures,owner.getRandom().nextInt(),18);
        level.playSound(null,owner.blockPosition(),SoundEvents.IRON_GOLEM_ATTACK,SoundSource.PLAYERS,.85f,.65f);
    }
}
