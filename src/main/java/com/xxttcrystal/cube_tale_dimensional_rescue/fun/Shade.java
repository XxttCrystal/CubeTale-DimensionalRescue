package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

/** Stationary combat actors share a renderer, but only the body and extracted soul are targets. */
public final class Shade extends PathfinderMob {
    public static final int BODY=0, SOUL=1, MIRROR=2;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Shade.class,EntityDataSerializers.INT);
    // The client needs only the linked entity ID to predict the five-unit passenger cap.
    private static final EntityDataAccessor<Integer> LINKED = SynchedEntityData.defineId(Shade.class,EntityDataSerializers.INT);
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE,DimensionalRescue.MOD_ID);
    public static final DeferredHolder<EntityType<?>,EntityType<Shade>> TYPE = TYPES.register("reaper_shade", () ->
            EntityType.Builder.of(Shade::new,MobCategory.MISC).sized(.6f,1.8f).clientTrackingRange(10).updateInterval(1)
                    .noSave().noSummon().build(DimensionalRescue.id("reaper_shade").toString()));
    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(TYPE.get(),Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,350).add(Attributes.KNOCKBACK_RESISTANCE,1).build()));
    }
    private ServerPlayer creator;
    ServerPlayer creator() { return creator; }

    private Shade(EntityType<? extends Shade> type, Level level) {
        super(type,level);
        setNoAi(true);
        setNoGravity(true);
        setSilent(true);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(KIND,BODY); b.define(LINKED,-1); }
    void link(LivingEntity target) { entityData.set(LINKED,target.getId()); }
    boolean linkedTo(LivingEntity target) { return kind()==SOUL && entityData.get(LINKED)==target.getId(); }
    public int kind() { return entityData.get(KIND); }
    static Shade spawn(ServerPlayer p,int kind,Vec3 at,double hp) {
        var shade = new Shade(TYPE.get(),p.level());
        shade.creator=p;
        shade.entityData.set(KIND,kind);
        shade.refreshDimensions();
        float facing = p.getYRot() + (kind==BODY ? 0 : 180);
        shade.moveTo(at.x,at.y,at.z,facing,0);
        shade.setYBodyRot(facing);
        shade.setYHeadRot(facing);
        shade.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        shade.setHealth(shade.getMaxHealth());
        if (kind==SOUL) {
            for (String damage : new String[]{"physical","magic","light"})
                shade.getAttribute(ModAttributes.get(damage+"_damage_resistance")).setBaseValue(damage.equals("light") ? -.5 : .8);
        }
        shade.setInvulnerable(kind==MIRROR);
        p.serverLevel().addFreshEntity(shade);
        return shade;
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return kind()==SOUL ? EntityDimensions.scalable(.6f,2.55f) : super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(KIND)) refreshDimensions();
    }
    @Override public boolean isAttackable() { return kind()!=MIRROR; }
    @Override public boolean isPickable() { return kind()!=MIRROR && super.isPickable(); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(DamageSource source,float amount) {
        return kind()!=MIRROR && !source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) && super.hurt(source,amount);
    }
    @Override public void tick() {
        noPhysics = true;
        setDeltaMovement(Vec3.ZERO);
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (!level().isClientSide && tickCount>710) discard();
    }
}
