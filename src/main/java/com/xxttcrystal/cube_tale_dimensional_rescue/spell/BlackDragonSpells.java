package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellArea;
import com.mojang.serialization.Codec;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.attachment.AttachmentType;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshotSource;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.ClassifiedDamageSource;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageBranch;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellChain;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.domain.SpellDomainBehavior;
import com.xxttcrystal.cube_tale_magic_lib.registry.DomainBehaviors;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BlackDragonSpells {
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellChain> CHAINS = DeferredRegister.create(Spells.CHAIN_REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<SpellDomainBehavior> DOMAINS = DeferredRegister.create(DomainBehaviors.REGISTRY_KEY, DimensionalRescue.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, DimensionalRescue.MOD_ID);

    public static final DeferredHolder<Spell, Spell> DRAGON_SCION = SPELLS.register("dragon_scion", DragonScionSpell::new);
    public static final DeferredHolder<SpellChain, SpellChain> DRAGON_SCION_CHAIN = CHAINS.register("dragon_scion", () ->
            SpellChain.builder().head(DRAGON_SCION)
                    .thenManual(DRAGON_SCION, DragonScionSpell.WINDOW)
                    .thenManual(DRAGON_SCION, DragonScionSpell.WINDOW)
                    .thenManual(DRAGON_SCION, DragonScionSpell.WINDOW)
                    .cooldown(DragonScionSpell.COOLDOWN).build());
    public static final DeferredHolder<Spell, Spell> FINAL_VORTEX = SPELLS.register("final_vortex", FinalVortexSpell::new);
    static final DeferredHolder<SpellDomainBehavior, FinalVortexSpell.Vortex> VORTEX =
            DOMAINS.register("final_vortex", FinalVortexSpell.Vortex::new);
    public static final DeferredHolder<EntityType<?>, EntityType<DragonScionFireball>> DRAGON_SCION_FIREBALL =
            ENTITIES.register("dragon_scion_fireball", () -> EntityType.Builder.<DragonScionFireball>of(DragonScionFireball::new, MobCategory.MISC)
                    .sized(0.8f, 0.8f).fireImmune().clientTrackingRange(8).updateInterval(1)
                    .build(DimensionalRescue.id("dragon_scion_fireball").toString()));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> SCION_FLIGHT = ATTACHMENTS.register("scion_flight", () ->
            AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());

    static void beginScionFlight(ServerPlayer player) { player.setData(SCION_FLIGHT, true); }

    static void repel(ServerPlayer player) {
        Vec3 centre = player.position();
        for (var entity : SpellArea.inSphere(player.serverLevel(), centre, 3, target -> enemy(player, target))) {
            var target = (LivingEntity) entity;
            if (ActionRestrictions.controlImmune(target)) continue;
            Vec3 away = target.position().subtract(centre);
            if (away.horizontalDistanceSqr() < 1e-6) away = Vec3.directionFromRotation(0, player.getYRot());
            target.knockback(0.8, -away.x, -away.z);
            target.hurtMarked = true;
        }
    }

    private BlackDragonSpells() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player) || !Boolean.TRUE.equals(player.getExistingDataOrNull(SCION_FLIGHT))) return;
            if (!player.isAlive() || !BlackDragonBoss.isBlackDragon(player)
                    || !player.hasEffect(ContentEffects.AIRBORNE)) player.removeData(SCION_FLIGHT);
            else if (player.getAbilities().flying && player.tickCount % 8 == 0) repel(player);
        });
        SPELLS.register(bus);
        CHAINS.register(bus);
        DOMAINS.register(bus);
        ENTITIES.register(bus);
    }

    public static void endScionChain(ServerPlayer player) {
        SpellPipeline.cancelCharacterChain(player, DRAGON_SCION_CHAIN, CastEndReason.REPLACED);
    }

    public static void endVortexChant(ServerPlayer player) {
        SpellCaster.activeCast(player).filter(context -> context.spell() == FINAL_VORTEX.get())
                .ifPresent(context -> SpellPipeline.end(context, CastEndReason.REPLACED));
    }

    static boolean harmable(Entity entity) {
        return entity instanceof LivingEntity target && target.isAlive() && target.isAttackable()
                && !target.isSpectator() && !target.isInvulnerable() && !(target instanceof ArmorStand)
                && !(target instanceof Player player && (player.isCreative() || CharacterSelection.locked(player)));
    }

    static boolean enemy(Entity caster, Entity entity) {
        return harmable(entity) && !SpellRelations.isAlly(caster, entity) && SpellRelations.canDamage(caster, entity);
    }

    static float damage(double attack, double scale) {
        return (float) Math.clamp(attack * scale, 0, Float.MAX_VALUE);
    }

    static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, ResourceKey<DamageBranch> branch,
                               @Nullable Entity direct, @Nullable Entity owner, Vec3 position, OffensiveSnapshot offense) {
        return new SkillDamage(level, type, branch, direct, owner, position, offense);
    }

    public static boolean preservesDamageType(DamageSource source) { return source instanceof SkillDamage; }

    private static final class SkillDamage extends ClassifiedDamageSource implements OffensiveSnapshotSource {
        private final OffensiveSnapshot offense;

        private SkillDamage(ServerLevel level, ResourceKey<DamageType> type, ResourceKey<DamageBranch> branch,
                            @Nullable Entity direct, @Nullable Entity owner, Vec3 position, OffensiveSnapshot offense) {
            super(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), direct, owner, position, branch);
            this.offense = offense;
        }

        @Override public OffensiveSnapshot offensiveSnapshot() { return offense; }
    }
}
