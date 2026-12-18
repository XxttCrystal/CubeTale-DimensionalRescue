package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_tale_magic_lib.api.combat.ProjectileCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellArea;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.projectile.SpellProjectile;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.projectile.SpellTrail;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.List;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class DragonScionFireball extends SpellProjectile {
    static final double RADIUS = 3;
    static final double RANGE = 32;
    static final double FIRE_SCALE = 1.3;
    static final double MAGIC_SCALE = 1.2;
    private static final List<SpellTrail> TRAILS = List.of(SpellTrail.glow(0.40f, 10, 0xD9E0A0FF, 0x00401880));
    private double attack;

    public DragonScionFireball(EntityType<? extends DragonScionFireball> type, Level level) { super(type, level); }

    static boolean fire(ServerLevel level, ServerPlayer player, Vec3 direction) {
        DragonScionFireball shot = BlackDragonSpells.DRAGON_SCION_FIREBALL.get().create(level);
        if (shot == null) return false;
        Vec3 from = player.getEyePosition();
        shot.attack = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        shot.maxDistance(RANGE);
        shot.launch(player, from, from.add(direction), 1);
        return level.addFreshEntity(shot);
    }

    @Override public List<SpellTrail> trails() { return TRAILS; }

    @Override protected void impact(ServerLevel level, Vec3 point, HitResult hit) {
        if (hit.getType() == HitResult.Type.MISS) return;
        Vec3 origin = point;
        if (hit instanceof BlockHitResult block) {
            Vec3i normal = block.getDirection().getNormal();
            origin = point.add(Vec3.atLowerCornerOf(normal).scale(0.02));
        }
        var owner = getOwner();
        var offense = ProjectileCombat.snapshot(this);
        var fire = BlackDragonSpells.source(level, ModDamageTypes.FIRE, DamageBranches.FIRE.getKey(), this, owner, origin, offense);
        var magic = BlackDragonSpells.source(level, ModDamageTypes.MAGIC, DamageBranches.MAGIC.getKey(), this, owner, origin, offense);
        for (var candidate : SpellArea.inSphere(level, point, RADIUS,
                target -> BlackDragonSpells.harmable(target) && (owner == null || !SpellRelations.isAlly(owner, target)) && canDamage(target))) {
            Vec3 centre = candidate.getBoundingBox().getCenter();
            if (level.clip(new ClipContext(origin, centre, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                    .getType() == HitResult.Type.MISS) {
                SpellDamage.hurt((LivingEntity) candidate, fire, BlackDragonSpells.damage(attack, FIRE_SCALE),
                        magic, BlackDragonSpells.damage(attack, MAGIC_SCALE));
            }
        }
        level.sendParticles(ParticleTypes.FLAME, point.x, point.y, point.z, 24, 0.65, 0.45, 0.65, 0.1);
        level.sendParticles(ParticleTypes.DRAGON_BREATH, point.x, point.y, point.z, 30, 0.8, 0.55, 0.8, 0.08);
        level.playSound(null, point.x, point.y, point.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1, 1.27f);
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("ScionAttack", attack);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        double saved = tag.getDouble("ScionAttack");
        attack = Double.isFinite(saved) ? Math.max(0, saved) : 0;
    }
}
