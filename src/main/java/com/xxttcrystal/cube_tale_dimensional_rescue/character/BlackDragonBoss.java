package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xxttcrystal.cube_tale_magic_lib.effect.BleedingEffect;
import com.xxttcrystal.cube_magic_content.network.DragonRoarPayload;
import com.xxttcrystal.cube_magic_content.spell.DragonRoarSpell;
import com.xxttcrystal.cube_magic_content.spell.DragonPowerSpell;
import com.xxttcrystal.cube_magic_content.effect.AirborneEffect;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.BlackDragonSpells;
import com.xxttcrystal.cube_tale_magic_lib.api.animation.PlayerAnimations;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers.Entry;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshotSource;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageSettlement;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageTransformEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.LivingDeathConfirmedEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.SnapshotDamageSource;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.Shockwave;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.Shockwaves;
import com.xxttcrystal.cube_tale_magic_lib.api.form.FormDefinition;
import com.xxttcrystal.cube_tale_magic_lib.api.form.FormPassive;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.PlayerHealthChangeEvent;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class BlackDragonBoss {
    public static final ResourceLocation ID = DimensionalRescue.id("black_dragon_boss");
    public static final ResourceLocation ROAR = DimensionalRescue.id("dragon_roar");
    private static final int LOCK_TICKS = 40;
    private static final Codec<State> SAVE = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, LOCK_TICKS).fieldOf("lock_ticks").forGetter(state -> state.ticks),
            Codec.BOOL.fieldOf("automatic_roar").forGetter(state -> state.automaticRoar)
    ).apply(instance, State::new));
    private static final DeferredRegister<FormDefinition> FORMS = DeferredRegister.create(PlayerForms.KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    // Presence means the phase transition has already been used on this life, even after leaving the profession.
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<State>> STATE = ATTACHMENTS.register("black_dragon_phase", () ->
            AttachmentType.builder(() -> new State(0, false)).serialize(SAVE).build());
    // Synced to all tracking clients so nearby players also see the Dragon Roar form's sustained aura.
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> ROAR_AURA = ATTACHMENTS.register("dragon_roar_aura", () ->
            AttachmentType.builder(() -> false).sync(ByteBufCodecs.BOOL).build());

    private static final Shockwave AWAKEN_GATHER = Shockwave.builder().inward(3.4f, 0.45f).duration(10)
            .width(0.32f).color(0xFFD678, 0xD27BFF).alpha(0.75f, 0.95f).pixel(8).additive().build();
    private static final Shockwave AWAKEN_BURST = Shockwave.builder().outward(0.45f, 4.6f).duration(14)
            .width(0.42f).color(0xFBE8FF, 0x8F2ED6).alpha(0.95f, 0).pixel(8).additive().build();
    private static final Shockwave AWAKEN_SHADOW = Shockwave.builder().outward(0.6f, 5.1f).duration(18)
            .width(0.60f).color(0x5A1B91, 0x1A062E).alpha(0.84f, 0).pixel(8).build();
    private static final Shockwave LOCK_PULSE = Shockwave.builder().outward(0.5f, 2.8f).duration(10)
            .width(0.28f).color(0xF5D0FF, 0x7A25BD).alpha(0.72f, 0).pixel(8).additive().build();
    private static final Shockwave AIRBORNE_EXTEND_PULSE = Shockwave.builder().outward(0.35f, 1.95f).duration(9)
            .width(0.26f).color(0xFBE8FF, 0x9B6CFF).alpha(0.76f, 0).pixel(8).additive().build();

    private static final ResourceLocation RAGE_BONUS = DimensionalRescue.id("burning_rage");
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Rage>> RAGE = ATTACHMENTS.register("burning_rage", () ->
            AttachmentType.builder(Rage::new).build());

    private static final class Rage {
        double points;
        long lastCombat;
        boolean draining;
    }

    private static void updateRage(ServerPlayer player, Rage rage, double points) {
        rage.points = Math.clamp(points, 0, 100);
        var attribute = player.getAttribute(ModAttributes.get("final_damage_multiplier"));
        attribute.removeModifier(RAGE_BONUS);
        if (rage.points > 0) attribute.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                RAGE_BONUS, rage.points * 0.005, Operation.ADD_MULTIPLIED_TOTAL));
        else player.removeData(RAGE);
        if (rage.points == 100) com.xxttcrystal.cube_magic_content.registry.ContentEffects.clearControls(player);
    }

    public static void refill(ServerPlayer player) {
        if (!isBlackDragon(player)) return;
        var rage = player.getData(RAGE);
        rage.lastCombat = player.server.getTickCount();
        rage.draining = false;
        updateRage(player, rage, 100);
    }

    private static void combat(ServerPlayer player, double received) {
        if (!isBlackDragon(player)) return;
        var rage = player.getExistingDataOrNull(RAGE);
        if (rage == null && received <= 0) return;
        if (rage == null) rage = player.getData(RAGE);
        long now = player.server.getTickCount();
        if (rage.points > 0 && now - rage.lastCombat > 40) rage.draining = true;
        if (rage.draining) return;
        rage.lastCombat = now;
        if (received > 0 && rage.points < 100) updateRage(player, rage, rage.points + received);
    }

    private static void clearRage(ServerPlayer player) {
        player.removeData(RAGE);
        player.getAttribute(ModAttributes.get("final_damage_multiplier")).removeModifier(RAGE_BONUS);
    }

    private BlackDragonBoss() {}

    public static boolean hasRoarAura(Player player) {
        return Boolean.TRUE.equals(player.getExistingDataOrNull(ROAR_AURA));
    }

    public static void register(IEventBus bus) {
        FORMS.register(ROAR.getPath(), () -> new FormDefinition(
                Component.translatable("form.cube_tale_dimensional_rescue.dragon_roar.name"),
                Component.translatable("form.cube_tale_dimensional_rescue.dragon_roar.description"),
                DimensionalRescue.id("form/dragon_roar"), List.of(new FormPassive() {
                    @Override
                    public void onActivate(ServerPlayer player, Activation reason) {
                        player.setData(ROAR_AURA, true);
                        if (reason == Activation.ENTER) triggerRoarAwakening(player);
                    }

                    @Override
                    public void onRemove(ServerPlayer player, Removal reason) {
                        if (player.hasData(ROAR_AURA)) player.removeData(ROAR_AURA);
                        if (reason != Removal.CHANGE && reason != Removal.CLEAR) return;
                        BlackDragonSpells.endScionChain(player);
                        State state = player.getExistingDataOrNull(STATE);
                        if (state != null) state.automaticRoar = false;
                    }
                }), List.of(
                        new Entry(Attributes.ATTACK_DAMAGE, 0.25, Operation.ADD_MULTIPLIED_TOTAL),
                        new Entry(Attributes.MOVEMENT_SPEED, 0.25, Operation.ADD_MULTIPLIED_TOTAL),
                        new Entry(Attributes.ATTACK_SPEED, 0.25, Operation.ADD_MULTIPLIED_TOTAL),
                        new Entry(ModAttributes.get("cooldown_multiplier"), -0.25, Operation.ADD_MULTIPLIED_TOTAL)
                ), List.of()));
        FORMS.register(bus);
        ATTACHMENTS.register(bus);
        com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions.registerControlImmunity(entity -> {
            var attribute = entity.getAttribute(ModAttributes.get("final_damage_multiplier"));
            var modifier = attribute == null ? null : attribute.getModifier(RAGE_BONUS);
            return modifier != null && modifier.amount() >= 0.5;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) combat(player, 0);
        });
        NeoForge.EVENT_BUS.addListener(BlackDragonBoss::healthChange);
        NeoForge.EVENT_BUS.addListener(BlackDragonBoss::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BlackDragonBoss::darkenDamage);
        NeoForge.EVENT_BUS.addListener(BlackDragonBoss::hit);
        NeoForge.EVENT_BUS.addListener(BlackDragonBoss::death);
        NeoForge.EVENT_BUS.addListener((SpellEvent.Started event) -> {
            if (event.context().caster() instanceof ServerPlayer player && isBlackDragon(player)
                    && AirborneEffect.extend(player, 20)) {
                ServerLevel level = player.serverLevel();
                Vec3 pos = player.position();
                Shockwaves.spawn(level, pos.add(0, 0.12, 0), AIRBORNE_EXTEND_PULSE);
                level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.35, pos.z, 6, 0.32, 0.18, 0.32, 0.04);
                level.sendParticles(ParticleTypes.DRAGON_BREATH, pos.x, pos.y + 0.25, pos.z, 8, 0.38, 0.12, 0.38, 0.03);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENDER_DRAGON_FLAP,
                        SoundSource.PLAYERS, 0.55f, 1.35f);
            }
        });
    }

    public static boolean isBlackDragon(Player player) {
        return Characters.selectedId(player).filter(ID::equals).isPresent();
    }

    public static boolean hasRoar(Player player) {
        return PlayerForms.currentId(player).filter(ROAR::equals).isPresent();
    }

    private static void healthChange(PlayerHealthChangeEvent event) {
        ServerPlayer player = event.player();
        if (!isBlackDragon(player) || !player.isAlive()) return;
        State state = player.getExistingDataOrNull(STATE);
        float health = player.getHealth();
        if (state != null) {
            if (state.ticks > 0 && health > 0) event.replaceWith(health);
            return;
        }
        float half = player.getMaxHealth() * 0.5F;
        if (health > 0 && event.proposedHealth() < health && event.proposedHealth() <= half) {
            activate(player);
            event.replaceWith(Math.min(health, half));
        }
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || !isBlackDragon(player)) return;
        if (com.xxttcrystal.cube_tale_dimensional_rescue.medical.Rebirth.sealed(player)) return;
        Rage rage = player.getExistingDataOrNull(RAGE);
        if (rage != null && (rage.draining || player.server.getTickCount() - rage.lastCombat > 40)) {
            rage.draining = true;
            updateRage(player, rage, rage.points - 1);
        }
        State state = player.getExistingDataOrNull(STATE);
        if (state == null) {
            if (player.getHealth() > 0 && player.getHealth() <= player.getMaxHealth() * 0.5F) activate(player);
        } else if (state.ticks > 0 && state.lastTick != player.server.getTickCount()) {
            state.ticks--;
            state.lastTick = player.server.getTickCount();
            if (state.ticks % 3 == 0) {
                ServerLevel level = player.serverLevel();
                Vec3 pos = player.position();
                level.sendParticles(ParticleTypes.DRAGON_BREATH, pos.x, pos.y + 0.9, pos.z, 5, 0.45, 0.55, 0.45, 0.04);
                level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.0, pos.z, 2, 0.35, 0.55, 0.35, 0.03);
            }
            if (state.ticks == 20) {
                Shockwaves.spawn(player.serverLevel(), player.position().add(0, 0.2, 0), LOCK_PULSE);
            }
        }
    }

    private static void triggerRoarAwakening(ServerPlayer player) {
        PlayerAnimations.play(player, DragonRoarSpell.CAST_ANIMATION);
        ServerLevel level = player.serverLevel();
        Vec3 origin = player.position();
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Shockwaves.spawn(level, origin.add(0, 0.25, 0), AWAKEN_GATHER);
        Shockwaves.spawn(level, origin.add(0, 0.18, 0), AWAKEN_BURST);
        Shockwaves.spawn(level, origin.add(0, 0.08, 0), AWAKEN_SHADOW);
        PacketDistributor.sendToPlayersNear(level, null, origin.x, origin.y, origin.z, 72.0,
                new DragonRoarPayload(origin, forward, level.getRandom().nextInt(), 1.15f));
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ENDER_DRAGON_GROWL,
                SoundSource.PLAYERS, 1.3f, 0.72f);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.PLAYERS, 0.82f, 0.68f);
    }

    private static void activate(ServerPlayer player) {
        State state = new State(LOCK_TICKS, false);
        state.lastTick = player.server.getTickCount();
        player.setData(STATE, state);
        if (!hasRoar(player)) state.automaticRoar = PlayerForms.set(player, ROAR);
    }

    static void leave(ServerPlayer player) {
        clearRage(player);
        DragonPowerSpell.clear(player);
        BlackDragonSpells.endVortexChant(player);
        com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline.cancelCharacterChain(player,
                com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason.REPLACED);
        com.xxttcrystal.cube_magic_content.spell.DragonMomentumSpell.clear(player);
        State state = player.getExistingDataOrNull(STATE);
        if (state == null) return;
        state.ticks = 0;
        if (state.automaticRoar && hasRoar(player)) PlayerForms.clear(player);
        state.automaticRoar = false;
    }

    private static void death(LivingDeathConfirmedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearRage(player);
            player.removeData(STATE);
        }
    }

    private static void darkenDamage(DamageTransformEvent event) {
        DamageSource source = event.getSource();
        if (BleedingEffect.isBleedingDamage(source) || com.xxttcrystal.cube_magic_content.spell.DragonMomentumSpell.isSlash(source)
                || DragonPowerSpell.preservesDamageType(source)
                || BlackDragonSpells.preservesDamageType(source)
                || source.getDirectEntity() instanceof com.xxttcrystal.cube_magic_content.entity.DragonClaw) return;
        float amount = event.getAmount();
        if (!(event.getEntity().level() instanceof ServerLevel level) || !Float.isFinite(amount) || amount <= 0
                || DamageBranches.DARK.getKey().equals(DamageClassification.branch(source))) return;
        if (source.getEntity() instanceof ServerPlayer player) {
            if (!isBlackDragon(player)) return;
        } else if (!(source instanceof OffensiveSnapshotSource)
                && !(source.getDirectEntity() instanceof OffensiveSnapshotSource)
                && !(source.getDirectEntity() instanceof Projectile)) {
            return;
        }
        OffensiveSnapshot snapshot = OffensiveSnapshot.fromSource(source);
        ServerPlayer attacker = attacker(level, source, snapshot);
        if (attacker == null || !isBlackDragon(attacker)) return;
        event.setDamage(new SnapshotDamageSource(source.typeHolder(), source.getDirectEntity(), source.getEntity(),
                source.sourcePositionRaw(), DamageBranches.DARK.getKey(), snapshot), amount);
    }

    @Nullable
    private static ServerPlayer attacker(ServerLevel level, DamageSource source, OffensiveSnapshot snapshot) {
        return source.getEntity() instanceof ServerPlayer player ? player
                : snapshot.owner() == null ? null : level.getServer().getPlayerList().getPlayer(snapshot.owner());
    }

    private static void hit(LivingDamageEvent.Post event) {
        var target = event.getEntity();
        var source = event.getSource();
        double settled = DamageSettlement.of(event).total();
        if (target instanceof ServerPlayer defender && defender.isAlive() && settled > 0) combat(defender, settled);
        if (!(target.level() instanceof ServerLevel level) || BleedingEffect.isBleedingDamage(source) || settled <= 0) return;
        OffensiveSnapshot snapshot = OffensiveSnapshot.fromSource(source);
        ServerPlayer attacker = attacker(level, source, snapshot);
        if (attacker == null || !isBlackDragon(attacker) || SpellRelations.isAlly(attacker, target)) return;
        combat(attacker, 0);
        if (!target.isAlive()) return;
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 300), attacker);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 300), attacker);
        if (hasRoar(attacker)) BleedingEffect.apply(target, attacker, snapshot, 19_980);
    }

    private static final class State {
        private int ticks;
        private boolean automaticRoar;
        private int lastTick = -1;

        private State(int ticks, boolean automaticRoar) {
            this.ticks = ticks;
            this.automaticRoar = automaticRoar;
        }
    }
}
