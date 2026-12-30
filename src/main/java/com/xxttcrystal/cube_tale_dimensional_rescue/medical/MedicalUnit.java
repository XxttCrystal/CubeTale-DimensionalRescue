package com.xxttcrystal.cube_tale_dimensional_rescue.medical;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.registry.DamageBranches;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.UUID;
import java.util.function.Supplier;

/** The unit is the direct source. It isn't a vanilla projectile: the formula already includes projectile power. */
public final class MedicalUnit extends Entity {
    private static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(Registries.ENTITY_TYPE,DimensionalRescue.MOD_ID);
    public static final Supplier<EntityType<MedicalUnit>> TYPE=TYPES.register("medical_unit",() ->
            EntityType.Builder.<MedicalUnit>of(MedicalUnit::new,MobCategory.MISC).sized(.28f,.28f)
                    .clientTrackingRange(10).updateInterval(1).noSave().noSummon().build(DimensionalRescue.id("medical_unit").toString()));
    static void register(IEventBus bus) { TYPES.register(bus); }
    private UUID owner;
    private double attack, heal;
    private OffensiveSnapshot snapshot;

    public MedicalUnit(EntityType<?> type,Level world) { super(type,world); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    static void launch(ServerPlayer p) {
        var unit=new MedicalUnit(TYPE.get(),p.level());
        unit.owner=p.getUUID();
        unit.snapshot=OffensiveSnapshot.capture(p);
        unit.attack=26*ModAttributes.value(p,"spell_power")*ModAttributes.value(p,"projectile_damage_bonus");
        unit.heal=8*Strategies.healing(p);
        unit.setPos(p.getEyePosition().add(0,-.12,0));
        unit.setDeltaMovement(p.getLookAngle().scale(1.5));
        p.level().addFreshEntity(unit);
        MedicalFx.pair(MedicalFx.Kind.THROW,p,unit,100);
    }

    @Override public void tick() {
        super.tick();
        var v=getDeltaMovement();
        if(level().isClientSide) {
            setPos(position().add(v));
        } else {
            if(owner==null || !(level().getPlayerByUUID(owner) instanceof ServerPlayer p)) { discard(); return; }
            Vec3 start=position(),end=start.add(v);
            var wall=level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            var hit=ProjectileUtil.getEntityHitResult(level(),this,start,wall.getLocation(),
                    getBoundingBox().expandTowards(v).inflate(.5),e->IceCombat.damageTarget(p,e));
            Vec3 point=hit==null?wall.getLocation():hit.getLocation();
            setPos(point);
            if(hit!=null || wall.getType()!=HitResult.Type.MISS || tickCount>=100) {
                explode(p,point.subtract(v.normalize().scale(.001)));
                discard();
                return;
            }
        }
        setDeltaMovement(v.add(0,-.05,0));
    }

    private void explode(ServerPlayer p,Vec3 center) {
        MedicalFx.at(MedicalFx.Kind.IMPACT,p,center,22);
        for(var q:level().getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(4))) {
            AABB b=q.getBoundingBox();
            Vec3 near=new Vec3(Math.clamp(center.x,b.minX,b.maxX),Math.clamp(center.y,b.minY,b.maxY),Math.clamp(center.z,b.minZ,b.maxZ));
            if(center.distanceToSqr(near)>16 || level().clip(new ClipContext(center,b.getCenter(),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) continue;
            if(q instanceof ServerPlayer ally && (q==p || IceCombat.ally(p,q)) && !q.isSpectator()) {
                Medicine.direct(p,ally,heal);
                Medicine.shield(ally,4);
                MedicalFx.pair(MedicalFx.Kind.HEAL,p,ally,17);
            } else if(IceCombat.damageTarget(p,q)) {
                var damage=DamageHelper.source(level(),ModDamageTypes.TRUE,DamageBranches.TRUE.getKey(),this,p,center,snapshot);
                double before=Medicine.life(q);
                boolean hurt=SpellDamage.hurt(q,damage,(float)attack,SpellDamage.Invulnerability.IGNORE_AND_GRANT);
                if(Medicine.life(q)<before || !q.isAlive() || hurt && q instanceof com.xxttcrystal.cube_magic_content.dummy.TrainingDummy) {
                    if(q.isAlive() && !com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions.controlImmune(q))
                        q.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,100,4),p);
                    MedicalFx.pair(MedicalFx.Kind.WOUND,p,q,17);
                }
            }
        }
    }
}
