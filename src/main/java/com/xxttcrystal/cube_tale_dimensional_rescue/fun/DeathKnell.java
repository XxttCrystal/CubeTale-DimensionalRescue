package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import static com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156.*;

public final class DeathKnell {
    private record Loss(long tick, double hp) {}
    private static final Supplier<AttachmentType<Deque<Loss>>> HISTORY = TYPES.register("fun_loss", () ->
            AttachmentType.<Deque<Loss>>builder(() -> new ArrayDeque<>()).build());
    private static final Supplier<AttachmentType<Integer>> USED = TYPES.register("fun_battles", () ->
            AttachmentType.builder(() -> 0).serialize(Codec.intRange(0,2)).copyOnDeath()
                    .sync((h,v) -> h == v, ByteBufCodecs.VAR_INT).build());
    // Static centre is sent once per activation. A projectile advances its entire physics step every fifth tick.
    private static final Supplier<AttachmentType<net.minecraft.nbt.CompoundTag>> AREA = TYPES.register("fun_silence", () ->
            AttachmentType.builder(() -> new net.minecraft.nbt.CompoundTag()).sync(ByteBufCodecs.COMPOUND_TAG).build());
    private static final Supplier<AttachmentType<Long>> DUE = TYPES.register("fun_last_debt", () ->
            AttachmentType.builder(() -> 0L).serialize(Codec.LONG).build());
    private static final Supplier<AttachmentType<Double>> ECHO = TYPES.register("fun_echo", () ->
            AttachmentType.builder(() -> -1d).sync((h,v) -> h == v,ByteBufCodecs.DOUBLE).build());
    public static double echo(Player p) { return Objects.requireNonNullElse(p.getExistingDataOrNull(ECHO), -1d); }
    private static final ThreadLocal<Boolean> PLAYING = ThreadLocal.withInitial(() -> false);

    private final Vec3 center;
    private final long started;
    private final List<LivingEntity> locked = new ArrayList<>(4);
    private final double[] echoes = new double[6];
    private int strikes, lastPulse;
    public static int used(Player p) { return Objects.requireNonNullElse(p.getExistingDataOrNull(USED),0); }

    DeathKnell(ServerPlayer p) {
        var life = p.getData(LIVE);
        if (life.field!=null) life.field.clearField(p);
        center = p.position();
        started = now(p);
        var area = new net.minecraft.nbt.CompoundTag();
        area.putDouble("x",center.x);
        area.putDouble("y",center.y);
        area.putDouble("z",center.z);
        p.setData(AREA,area);
        p.setData(USED,used(p)+1);
        if (used(p)==2) p.setData(DUE,started+400);
        ReaperCue.at(p,ReaperCue.Kind.OPEN,center);
        ReaperFx.sound(p,center,SoundEvents.BELL_RESONATE,.6f);
    }
    static void register() {
        NeoForge.EVENT_BUS.addListener(DeathKnell::slow);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("dimensionalrescue").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("resetknell").then(Commands.argument("players",EntityArgument.players()).executes(ctx -> {
                            int count=0;
                            for (var player : EntityArgument.getPlayers(ctx,"players")) {
                                var life = player.getExistingDataOrNull(LIVE);
                                if (life!=null && life.bell!=null || player.hasData(DUE)) continue;
                                player.setData(USED,0);
                                count++;
                            }
                            int updated = count;
                            ctx.getSource().sendSuccess(() -> Component.translatable("fun.knell.reset",updated),true);
                            return count;
                        })))));
    }

    private static boolean hostile(Player p,Projectile shot) {
        var owner = shot.getOwner();
        return owner != null && owner!=p && !SpellRelations.isAlly(p,owner) && SpellRelations.canDamage(owner,p);
    }
    private static void slow(EntityTickEvent.Pre e) {
        if (!(e.getEntity() instanceof Projectile shot) || shot.level().getGameTime()%5==0) return;
        for (Player p : shot.level().players()) {
            var area = p.getExistingDataOrNull(AREA);
            if (area != null && shot.distanceToSqr(area.getDouble("x"),area.getDouble("y"),area.getDouble("z"))<=144
                    && hostile(p,shot)) {
                e.setCanceled(true);
                return;
            }
        }
    }

    public static void track(LivingEntity victim, double lost) {
        if (PLAYING.get() || victim instanceof Shade || !(victim.level() instanceof ServerLevel level)
                || level.players().stream().noneMatch(Fun10156::owner)) return;
        var losses = victim.getData(HISTORY);
        long tick=level.getGameTime();
        prune(losses,tick);
        if (!losses.isEmpty() && losses.peekLast().tick()==tick) lost+=losses.removeLast().hp();
        losses.addLast(new Loss(tick,lost));
    }
    private static void prune(Deque<Loss> losses,long tick) {
        while (!losses.isEmpty() && tick-losses.peekFirst().tick()>=40) losses.removeFirst();
    }
    private double recent(LivingEntity e) {
        var losses = e.getExistingDataOrNull(HISTORY);
        if (losses==null) return 0;
        prune(losses,e.level().getGameTime());
        return losses.stream().mapToDouble(Loss::hp).sum();
    }
    private static void strike(ServerPlayer p,LivingEntity e,double amount,boolean exact) {
        boolean old = PLAYING.get();
        PLAYING.set(true);
        try { ReaperFx.hit(p,e,amount,exact); }
        finally { PLAYING.set(old); }
    }
    private boolean inside(ServerPlayer p,LivingEntity e) {
        return e.level()==p.level() && ReaperFx.enemy(p,e) && e.distanceToSqr(center)<=144;
    }
    void tick(ServerPlayer p) {
        long age = now(p)-started;
        if (age%7==0) ReaperCue.at(p,ReaperCue.Kind.FIELD,center);
        if (age/10>lastPulse) {
            lastPulse = (int)(age/10);
            locked.removeIf(e -> !inside(p,e));
            if (locked.size()<4) {
                p.level().getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(12),e -> inside(p,e))
                        .stream().filter(e -> !locked.contains(e)).sorted(Comparator.comparingDouble(e -> e.distanceToSqr(center)))
                        .limit(4-locked.size()).forEach(locked::add);
            }
            for (var target : List.copyOf(locked)) {
                ReaperCue.send(p,ReaperCue.Kind.LOCK,target.position(),center,target.getId());
                strike(p,target,.3*ReaperFx.attack(p)*ReaperFx.power(p),false);
            }
        }
        if (age>=400) {
            if (p.getData(LIVE).bell==this) {
                SpellPipeline.cancelCharacterChain(p,ReaperSkills.TOLLS,CastEndReason.INTERRUPTED_CONDITION);
                end(p);
            } else clearField(p);
        }
    }
    void slash(ServerPlayer p,Vec3 aim) {
        if (strikes>=echoes.length) return;
        Vec3 from = p.getEyePosition(), end = from.add(aim.normalize().scale(8));
        var line = new AABB(from,end).inflate(2.5);
        var mobs = new ArrayList<LivingEntity>();
        for (var e : p.level().getEntities(p,line)) {
            if (!swept(from,aim,e)) continue;
            if (e instanceof Projectile shot && hostile(p,shot)) shot.discard();
            else if (e instanceof LivingEntity mob && ReaperFx.damageTarget(p,mob)) mobs.add(mob);
        }
        double attack = ReaperFx.attack(p);
        double recorded = Math.min(8*attack,.6*mobs.stream().mapToDouble(this::recent).max().orElse(0));
        echoes[strikes++] = recorded;
        ReaperFx.arc(p,ReaperCue.Kind.SLASH,from,end,strikes);
        ReaperFx.sound(p,from,SoundEvents.BELL_BLOCK, .65f+.09f*strikes);
        double damage = (3*attack+recorded)*ReaperFx.power(p);
        for (var e : mobs) strike(p,e,damage,false);
        p.setData(ECHO,recorded);
    }
    private static boolean swept(Vec3 start,Vec3 forward,Entity e) {
        var box=e.getBoundingBox();
        var dir = forward.normalize();
        double r = Math.max(box.getXsize(),box.getZsize())*.5;
        double depth=box.getCenter().subtract(start).dot(dir);
        if (depth < -r || depth > 8+r) return false;
        var near = start.add(dir.scale(Math.clamp(depth,0,8)));
        return box.distanceToSqr(near)<=6.25;
    }
    void last(ServerPlayer p,Vec3 point) {
        double sum = Arrays.stream(echoes).sum()+Arrays.stream(echoes).max().orElse(0);
        ReaperFx.sound(p,point,SoundEvents.BELL_RESONATE,.55f);
        ReaperFx.bloom(p,ReaperCue.Kind.LAST,point);
        for (var e : p.level().getEntitiesOfClass(LivingEntity.class,new AABB(point,point).inflate(16),
                mob -> mob.distanceToSqr(point)<=256 && ReaperFx.damageTarget(p,mob))) strike(p,e,sum,true);
        if (used(p)==2) p.setData(DUE,now(p));
    }
    void clearField(ServerPlayer p) {
        p.removeData(AREA);
        var life = p.getExistingDataOrNull(LIVE);
        if (life!=null && life.field==this) life.field=null;
    }
    void end(ServerPlayer p) {
        var life = p.getExistingDataOrNull(LIVE);
        if (life==null || life.bell!=this) return;
        life.bell=null;
        p.removeData(ECHO);
        // The seventh toll ends the chain. The first field still lives for its full twenty seconds.
        if (used(p)==1 && now(p)-started<400) life.field=this;
        else clearField(p);
        settle(p);
    }

    // Breaking the chain, leaving the world or changing roles cannot shorten or erase the countdown.
    static void settle(ServerPlayer p) {
        Long due = p.getExistingDataOrNull(DUE);
        if (due == null || now(p)<due) return;
        p.removeData(DUE);
        if (p.isAlive()) ReaperFx.execute(p,p);
    }
}
