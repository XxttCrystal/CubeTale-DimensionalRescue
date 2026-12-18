package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class IceStatue extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> SOUL =
            SynchedEntityData.defineId(IceStatue.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Long> UNTIL =
            SynchedEntityData.defineId(IceStatue.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Optional<UUID>> CREATOR =
            SynchedEntityData.defineId(IceStatue.class, EntityDataSerializers.OPTIONAL_UUID);
    private boolean broken;

    public IceStatue(EntityType<? extends IceStatue> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setPersistenceRequired();
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 200)
                .add(Attributes.ARMOR, 20).add(Attributes.ARMOR_TOUGHNESS, 12)
                .add(ModAttributes.get("physical_damage_resistance"), 2)
                .add(ModAttributes.get("water_damage_resistance"), 3);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SOUL, Optional.empty());
        builder.define(UNTIL, 0L);
        builder.define(CREATOR, Optional.empty());
    }

    @Nullable public UUID soul() { return entityData.get(SOUL).orElse(null); }
    public long remaining() { return Math.max(0, entityData.get(UNTIL) - level().getGameTime()); }

    void seal(ServerPlayer caster, ServerPlayer target, Vec3 at) {
        entityData.set(CREATOR, Optional.of(caster.getUUID()));
        entityData.set(SOUL, Optional.of(target.getUUID()));
        moveTo(at.x, at.y, at.z, caster.getYRot() + 180, 0);
        setYBodyRot(getYRot());
        setHealth(getMaxHealth());
        setCustomName(Component.translatable("ice.cube_tale_dimensional_rescue.statue", target.getDisplayName()));
        setCustomNameVisible(true);
        entityData.set(UNTIL, level().getGameTime() + 600);
    }

    @Nullable private ServerPlayer occupant() {
        var creator = entityData.get(CREATOR).orElse(null);
        if (!(level() instanceof ServerLevel world) || creator == null || soul() == null) return null;
        var players = world.getServer().getPlayerList();
        var caster = players.getPlayer(creator);
        var target = players.getPlayer(soul());
        return target != null && caster != null && caster.isAlive() && caster.level() == world
                && IceSkills.owner(caster) && IceEntities.waiting(target) && IceEntities.state(target).sealed == this
                ? target : null;
    }

    boolean canShatter(@Nullable Entity attacker) {
        if (!isAlive() || broken || remaining() == 0) return false;
        if (attacker instanceof OwnableEntity pet) attacker = pet.getOwner();
        if (!(attacker instanceof Player member) || !member.isAlive() || member.isSpectator()) return false;
        var caster = entityData.get(CREATOR).map(level()::getPlayerByUUID).orElse(null);
        return caster != null && SpellRelations.isAlly(member, caster);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        return occupant() != null && canShatter(source.getEntity()) && super.hurt(source, amount);
    }

    @Override public void die(DamageSource source) {
        super.die(source);
        if (dead && !level().isClientSide) broken = true;
    }

    @Override public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (!(level() instanceof ServerLevel world)) {
            if (tickCount % 4 == 0) {
                double angle = tickCount * .117;
                level().addParticle(ParticleTypes.ENCHANT, getX(), getY() + 2.19, getZ(),
                        Math.cos(angle) * 1.08, -2.04, Math.sin(angle) * 1.08);
            }
            return;
        }
        var player = occupant();
        if (player == null || (!broken && remaining() == 0)) {
            IceFx.at(this, IceFx.Kind.FADE);
            discard();
        } else if (broken) {
            // Detach before vanilla clone/dimension events. A living spectator must keep their
            // player instance and inventory, while a dead player needs the normal respawn transaction.
            IceEntities.unseal(player, this);
            var at = position();
            boolean revived = revive(player, world, at);
            IceFx.at(this, revived ? IceFx.Kind.REVIVE : IceFx.Kind.FADE);
            discard();
        }
    }

    private static boolean revive(ServerPlayer player, ServerLevel world, Vec3 at) {
        if (player.isDeadOrDying()) {
            var connection = player.connection;
            connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            if (connection.player == player) return false;
            player = connection.player;
        }
        if (!player.isAlive() || player.hasDisconnected() || player.getTags().contains("spec")) return false;
        player.teleportTo(world, at.x, at.y, at.z, player.getYRot(), 0);
        if (player.level() != world) return false;
        if (player.isSpectator() && !player.setGameMode(IceEntities.returnMode(player))) return false;
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.fallDistance = 0;
        player.setHealth(player.getMaxHealth() * .5f);
        return true;
    }

    @Override public void onRemovedFromLevel() {
        if (level() instanceof ServerLevel world && soul() != null) {
            var player = world.getServer().getPlayerList().getPlayer(soul());
            if (player != null) IceEntities.unseal(player, this);
        }
        super.onRemovedFromLevel();
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return true; }
    @Override public void knockback(double strength, double x, double z) {}
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public boolean canFreeze() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
}
