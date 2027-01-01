package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.ProjectileCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.registries.*;

/** Main-hand Eclipse projectile. Sample the equipped attack on launch, before any weapon swap. */
public final class ScytheWave extends Projectile {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE,DimensionalRescue.MOD_ID);
    public static final DeferredHolder<EntityType<?>,EntityType<ScytheWave>> TYPE = TYPES.register("scythe_wave", () ->
            EntityType.Builder.<ScytheWave>of(ScytheWave::new,MobCategory.MISC).sized(.25f,.25f)
                    .clientTrackingRange(8).updateInterval(1).noSave().noSummon().build(DimensionalRescue.id("scythe_wave").toString()));
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(ScytheWave.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(ScytheWave.class,EntityDataSerializers.BYTE);
    private final Set<UUID> touched = new HashSet<>();
    private double remaining, damage;
    private ScytheWave(EntityType<? extends ScytheWave> type,Level world) {
        super(type,world);
        noPhysics=true;
    }
    static void register(IEventBus bus) { TYPES.register(bus); }
    public float radius() { return entityData.get(RADIUS); }
    public boolean spectral() { return entityData.get(MODE)==2; }
    public boolean strong() { return entityData.get(MODE)==1; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(RADIUS,.5f); b.define(MODE,(byte)0); }
    @Override public boolean isNoGravity() { return true; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(radius()+1); }
    // The 0.25-block carrier would otherwise vanish at 16 blocks at default view scale.
    // Match the render distance of a vanilla projectile of the same size.
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance<64*64; }

    public static boolean fire(ServerPlayer p,double speed,double range,float radius,float wideRadius) {
        var stack = p.getMainHandItem();
        if (!stack.is(RescueItems.ECLIPSE_SCYTHE) || !Fun10156.owner(p) || !p.isAlive() || p.isSpectator() || CharacterSelection.locked(p)
                || ActionRestrictions.stunned(p) || p.getCooldowns().isOnCooldown(stack.getItem())
                || !(speed>0 && range>0 && radius>0 && wideRadius>radius) || !Double.isFinite(speed+range+wideRadius)) return false;
        boolean ghost = Fun10156.ghost(p), strong = !ghost && p.isShiftKeyDown();
        if (ghost && Fun10156.energy(p)<60 || strong && !Fun10156.canPay(p,10)) return false;
        var wave = new ScytheWave(TYPE.get(),p.level());
        wave.setOwner(p);
        wave.setPos(p.getEyePosition().add(0,-.26,0));
        wave.setDeltaMovement(p.getLookAngle().scale(speed));
        wave.remaining=range;
        wave.damage=ReaperFx.attack(p)*(ghost?.70:strong?1.55:.50);
        wave.entityData.set(RADIUS,strong?wideRadius:radius);
        wave.entityData.set(MODE,(byte)(ghost?2:strong?1:0));
        ProjectileCombat.launch(wave);
        double mana=Mana.get(p);
        if (!ghost && !Mana.consume(p,strong?30:10)) return false;
        if (!p.serverLevel().addFreshEntity(wave)) {
            if (!ghost) Mana.setWithOverflow(p,mana);
            return false;
        }
        if (ghost) Fun10156.spendWave(p);
        if (strong) Fun10156.spendSpirit(p,10);
        p.getCooldowns().addCooldown(stack.getItem(),ghost ? 4 : Math.max(1,(int)Math.ceil(p.getCurrentItemAttackStrengthDelay())));
        ReaperFx.sound(p,p.position(),SoundEvents.PLAYER_ATTACK_SWEEP,strong?.55f:.9f);
        return true;
    }
    // Only the server terminates a wave. Use its contact point and direction so a delayed removal
    // or a different client simulation rate cannot produce a second impact or sparks behind a wall.
    private void finish(ServerPlayer owner, Vec3 at, boolean wall) {
        var dir = getDeltaMovement().normalize();
        var point = wall ? at.subtract(dir.scale(.07)) : at;
        var kind = wall ? ReaperCue.Kind.SHATTER : ReaperCue.Kind.FADE;
        ReaperCue.send(owner,kind,point,point.subtract(dir),entityData.get(MODE));
        float pitch = spectral() ? 1.34f : strong() ? .74f : 1.05f;
        level().playSound(null,point.x,point.y,point.z,
                wall ? SoundEvents.AMETHYST_BLOCK_BREAK : SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS,wall ? 1.6f : 1.55f,pitch);
        discard();
    }

    private final Fun10156.Rewards rewards=new Fun10156.Rewards();
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) { setPos(position().add(getDeltaMovement())); return; }
        if (!(getOwner() instanceof ServerPlayer p) || p.level()!=level() || !p.isAlive() || !Fun10156.owner(p)) {
            discard();
            return;
        }
        Fun10156.action(p,rewards,() -> advance(p));
    }
    private void advance(ServerPlayer p) {
        if (tickCount>200 || remaining<=0) { finish(p,position(),false); return; }
        ProjectileCombat.enforceVelocityLimit(this);
        Vec3 from=position(), velocity=getDeltaMovement();
        Vec3 to=from.add(velocity.normalize().scale(Math.min(remaining,velocity.length())));
        var block=level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        boolean blocked=block.getType()!=HitResult.Type.MISS && !EventHooks.onProjectileImpact(this,block);
        if (blocked) to=block.getLocation();
        record Contact(LivingEntity mob,Vec3 point) {}
        var hits=new ArrayList<Contact>();
        for (var e:level().getEntitiesOfClass(LivingEntity.class,new AABB(from,to).inflate(radius()),
                e -> !touched.contains(e.getUUID()) && ReaperFx.damageTarget(p,e))) {
            var box=e.getBoundingBox().inflate(radius());
            Vec3 contact=box.contains(from)?from:box.clip(from,to).orElse(null);
            if (contact!=null && level().clip(new ClipContext(from,e.getBoundingBox().getCenter(),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS)
                hits.add(new Contact(e,contact));
        }
        hits.sort(Comparator.comparingDouble(hit -> hit.point.distanceToSqr(from)));
        for (var hit:hits) {
            var mob=hit.mob;
            if (!touched.add(mob.getUUID()) || EventHooks.onProjectileImpact(this,new EntityHitResult(mob,hit.point))) continue;
            var source=DamageHelper.source(level(),spectral()?ModDamageTypes.DARK:DamageTypes.INDIRECT_MAGIC,
                    null,this,p,null,ProjectileCombat.snapshot(this));
            if (SpellDamage.hurt(mob,source,AttributeMath.amount(damage),SpellDamage.Invulnerability.IGNORE_AND_GRANT)) {
                ReaperCue.send(p,ReaperCue.Kind.IMPACT,hit.point,mob.getBoundingBox().getCenter(),entityData.get(MODE));
                ReaperFx.contact(p,mob,1);
                if (!strong() && !spectral()) Fun10156.reward(p,false);
            }
            if (!strong()) {
                // Contact has its own flash. Give a blocked hit audible feedback as well.
                ReaperFx.sound(p,hit.point,SoundEvents.AMETHYST_BLOCK_HIT,spectral()?1.45f:1.1f);
                discard();
                return;
            }
        }
        setPos(to);
        remaining-=from.distanceTo(to);
        if (blocked || remaining<1.e-5) finish(p,to,blocked);
    }
}
