package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.AttributeMath;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.ProjectileCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Server swept contacts with a single launch snapshot per note. The renderer never selects targets. */
public final class MusicNote extends Projectile {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<MusicNote>> TYPE = TYPES.register("music_note",
            () -> EntityType.Builder.<MusicNote>of(MusicNote::new, MobCategory.MISC).sized(.24f, .24f)
                    .clientTrackingRange(6).updateInterval(1).noSave().noSummon()
                    .build(DimensionalRescue.id("music_note").toString()));
    private static final EntityDataAccessor<Byte> STYLE = SynchedEntityData.defineId(MusicNote.class, EntityDataSerializers.BYTE);

    public enum Pattern {
        PLUCK(.92, .17, 28), FAN(.78, .15, 20), GIANT(.52, .86, 32), SEEK(.66, .17, 24);
        final double speed, radius;
        final int range;
        Pattern(double speed, double radius, int range) { this.speed = speed; this.radius = radius; this.range = range; }
    }
    private record Contact(LivingEntity target, Vec3 point) {}
    private final Map<UUID, Integer> contacts = new HashMap<>();
    private Pattern pattern;
    private double scale, factor, base, healing, remaining;
    private UUID lock;
    private OffensiveSnapshot secondary;
    private boolean settled;
    private final Vec3[] trail = new Vec3[7];

    static void register(IEventBus bus) { TYPES.register(bus); }

    private MusicNote(EntityType<? extends MusicNote> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    MusicNote(ServerPlayer p, Vec3 origin, Pattern pattern, Vec3 direction, UUID lock, double damage, double healing, boolean echo) {
        this(TYPE.get(), p.level());
        setOwner(p);
        setPos(origin);
        this.pattern = pattern;
        this.lock = lock;
        this.remaining = pattern.range;
        this.base = damage;
        this.healing = healing;
        boolean red = Lanmao.finaleTicks(p) > 0;
        boolean dark = Lanmao.dark(p) ^ echo;
        this.factor = Lanmao.factor(p, dark);
        this.scale = (echo ? .6 : 1) * (Lanmao.burst(p) ? 1.3 : 1);
        entityData.set(STYLE, (byte)((dark ? 1 : 0) | (red ? 2 : 0) | (echo ? 4 : 0) | (pattern == Pattern.GIANT ? 8 : 0)));
        setDeltaMovement(direction.normalize().scale(pattern.speed * (red ? 1.5 : 1)));
        ProjectileCombat.launch(this);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) { data.define(STYLE, (byte)0); }
    @Override public boolean isNoGravity() { return true; }
    @Override public boolean isOnFire() { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(giant() ? 3 : 1); }
    public boolean dark() { return (entityData.get(STYLE) & 1) != 0; }
    public boolean finale() { return (entityData.get(STYLE) & 2) != 0; }
    public boolean echo() { return (entityData.get(STYLE) & 4) != 0; }
    public boolean giant() { return (entityData.get(STYLE) & 8) != 0; }
    public Vec3 trail(int i) { return trail[i]; }
    void settled() { settled = true; }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            System.arraycopy(trail, 0, trail, 1, trail.length - 1);
            trail[0] = position();
            setPos(position().add(getDeltaMovement()));
            return;
        }
        if (!(getOwner() instanceof ServerPlayer p) || p.isRemoved() || !p.isAlive() || p.level() != level()
                || !Lanmao.owner(p) || pattern == null || tickCount > 120) {
            discard();
            return;
        }
        if (lock != null) {
            if (!(p.serverLevel().getEntity(lock) instanceof LivingEntity target) || !target.isAlive()
                    || !TargetSelector.canLock(p, target) || !eligible(p, target)) {
                lock = null;
            } else {
                Vec3 aim = target.getBoundingBox().getCenter().subtract(position());
                Vec3 velocity = getDeltaMovement();
                double amount = tickCount <= 2 ? .24 : aim.lengthSqr() < 4 ? 1 : .55;
                setDeltaMovement(velocity.normalize().lerp(aim.normalize(), amount).normalize().scale(velocity.length()));
                hasImpulse = true;
            }
        }
        ProjectileCombat.enforceVelocityLimit(this);
        Vec3 from = position(), velocity = getDeltaMovement();
        Vec3 to = from.add(velocity.length() > remaining ? velocity.normalize().scale(remaining) : velocity);
        var hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        boolean blocked = hit.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hit);
        if (blocked) to = hit.getLocation();
        if (sweep(p, from, to)) return;
        setPos(to);
        remaining -= from.distanceTo(to);
        if (blocked || remaining <= .00001) {
            if (blocked) ScoreCue.at(p, ScoreCue.Kind.IMPACT, to, dark(), finale() ? 1 : 0);
            discard();
        }
    }

    private boolean eligible(ServerPlayer p, LivingEntity t) {
        return t != p && (IceCombat.ally(p, t) || IceCombat.enemy(p, t));
    }

    private boolean sweep(ServerPlayer p, Vec3 from, Vec3 to) {
        var list = new ArrayList<Contact>();
        var swept = new AABB(from, to).inflate(pattern.radius);
        for (var t : level().getEntitiesOfClass(LivingEntity.class, swept, t -> eligible(p, t))) {
            // A guided voice belongs to its chosen recipient until that impact. In the finale it then keeps flying.
            if (lock != null && !lock.equals(t.getUUID()) && !finale()) continue;
            var bounds = t.getBoundingBox().inflate(pattern.radius);
            Vec3 point = bounds.contains(from) ? from : bounds.clip(from, to).orElse(null);
            if (point != null) list.add(new Contact(t, point));
        }
        list.sort(Comparator.comparingDouble(c -> from.distanceToSqr(c.point)));
        for (var hit : list) {
            var target = hit.target;
            if (!eligible(p, target)) continue;
            Integer previous = contacts.get(target.getUUID());
            if (previous != null && (!finale() || tickCount - previous < 2)) continue;
            if (EventHooks.onProjectileImpact(this, new EntityHitResult(target, hit.point))) continue;
            contacts.put(target.getUUID(), tickCount);
            if (target.getUUID().equals(lock)) lock = null;
            boolean ally = IceCombat.ally(p, target);
            if (previous == null) {
                boolean landed = ally || damage(p, target, from, base, false);
                if (ally) ScoreEffects.heal(p, target, healing * scale, dark());
                if (landed) {
                    if (!ally && dark()) ScoreEffects.stasis(p, target, 1);
                    if (pattern == Pattern.PLUCK && !echo()) Lanmao.adjust(p, 30);
                    p.getData(Lanmao.LIVE).hit(p, target, dark(), ally);
                    ScoreCue.at(p, ScoreCue.Kind.IMPACT, hit.point, dark(), finale() ? 1 : 0);
                }
            }
            if (finale() && target.isAlive()) {
                if (ally) ScoreEffects.heal(p, target, .5 * scale, dark());
                else damage(p, target, from, 1, true);
            }
            if (!finale() && pattern != Pattern.GIANT) {
                setPos(hit.point);
                discard();
                return true;
            }
        }
        return false;
    }

    private boolean damage(ServerPlayer p, LivingEntity target, Vec3 from, double amount, boolean contact) {
        var type = dark() ? ModDamageTypes.DARK : ModDamageTypes.LIGHT;
        if (contact && secondary == null) secondary = ScoreEffects.secondary(ProjectileCombat.snapshot(this));
        var source = contact ? DamageHelper.source(level(), type, null, this, p, from, secondary)
                : DamageHelper.source(level(), type, null, this, p, from);
        settled = false;
        SpellDamage.hurt(target, source, AttributeMath.amount(amount * scale * factor));
        return settled;
    }
}
