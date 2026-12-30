package com.xxttcrystal.cube_tale_dimensional_rescue.medical;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.LivingDeathConfirmedEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.player.PlayerGameplayPayloadEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.event.SpellEvent;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import java.util.*;

/** Stage 1/2 belong to the skill chain. Each participant owns a persistent return ticket from stage 3 onward. */
public final class Rebirth {
    private static final String KEY="cube_tale_dimensional_rescue.rebirth";
    private static final String ROUND=KEY+".round";
    private static final String MARKS=KEY+".marks";
    private static final String[] SLOTS={"first","second"};
    static final TargetRule RULE=TargetRule.of(TargetingSpec.entity(64).filtered((p,q) ->
            q instanceof Player other && !other.isCreative() && IceCombat.ally(p,other)).optional(),
            SpellIndicator.tether(0xBBFFEC85),SpellIndicator.ring(SpellIndicator.Anchor.TARGET,.7f,0xB6B8FF48));

    private static CompoundTag data(ServerPlayer p) { return p.getPersistentData().getCompound(KEY); }
    private static boolean pending(ServerPlayer p) { return p.getPersistentData().contains(KEY); }
    public static boolean busy(ServerPlayer p) { return pending(p) && !data(p).getBoolean("released"); }
    public static boolean sealed(ServerPlayer p) { return busy(p) && data(p).getBoolean("guest"); }
    private static CompoundTag round(ServerPlayer p) {
        var root=p.getPersistentData();
        if(!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        var keep=root.getCompound(Player.PERSISTED_NBT_TAG);
        if(!keep.contains(ROUND)) keep.put(ROUND,new CompoundTag());
        return keep.getCompound(ROUND);
    }
    public static int remaining(ServerPlayer p) { return Math.max(0,2-round(p).getInt("used")); }
    public static int nextBattle(ServerPlayer p) {
        if(busy(p)) return 0;
        round(p).putInt("used",0);
        round(p).putUUID("battle",UUID.randomUUID());
        p.displayClientMessage(Component.translatable("medical.rescue.reset"),true);
        return 1;
    }

    private static boolean valid(ServerPlayer p,ServerPlayer q) {
        return q!=null && !pending(q) && !q.isCreative() && IceCombat.ally(p,q) && !q.hasDisconnected();
    }

    static void unmark(ServerPlayer p) {
        if(p.getPersistentData().contains(MARKS)) {
            p.getPersistentData().remove(MARKS);
            MedicalFx.pair(MedicalFx.Kind.UNMARK,p,p,0);
        }
    }

    private static List<ServerPlayer> marked(ServerPlayer p) {
        List<ServerPlayer> found=new ArrayList<>(2);
        var tag=p.getPersistentData().getCompound(MARKS);
        for(String slot:SLOTS) if(tag.hasUUID(slot)) {
            var q=p.server.getPlayerList().getPlayer(tag.getUUID(slot));
            if(valid(p,q) && !found.contains(q)) found.add(q);
        }
        return found;
    }

    static boolean ready(ServerPlayer p) { return marked(p).size()==2; }
    static boolean prepare(ServerPlayer p,SpellCastContext ctx) {
        if(ctx.chain()==null || pending(p) || remaining(p)==0) {
            p.displayClientMessage(Component.translatable("medical.rescue.exhausted"),true);
            return false;
        }
        var marks=marked(p);
        if(marks.size()==2) {
            ctx.data().putBoolean("collect",true);
            return true;
        }
        return ctx.targetEntity() instanceof ServerPlayer q && valid(p,q) && !marks.contains(q);
    }

    private static void showMarks(ServerPlayer p,List<ServerPlayer> list,long until) {
        unmark(p);
        var tag=new CompoundTag();
        tag.putLong("until",until);
        for(int i=0;i<list.size();i++) {
            var q=list.get(i);
            tag.putUUID(SLOTS[i],q.getUUID());
            MedicalFx.pair(MedicalFx.Kind.MARK,p,q,(int)Math.max(1,until-p.level().getGameTime()));
        }
        p.getPersistentData().put(MARKS,tag);
    }

    static void resolve(ServerPlayer p,SpellCastContext ctx) {
        var marks=marked(p);
        long now=p.level().getGameTime();
        if(!ctx.data().getBoolean("collect")) {
            marks.add((ServerPlayer)ctx.targetEntity());
            showMarks(p,marks,now+600);
            p.displayClientMessage(Component.translatable("medical.rescue.marks",marks.size(),remaining(p)),true);
            return;
        }
        ctx.finishChainOnCompletion();
        UUID cast=ctx.sessionId();
        if(!round(p).hasUUID("battle")) round(p).putUUID("battle",UUID.randomUUID());
        round(p).putInt("used",round(p).getInt("used")+1);
        for(var member:List.of(p,marks.get(0),marks.get(1))) {
            var ticket=new CompoundTag();
            ticket.putUUID("cast",cast);
            ticket.putUUID("battle",round(p).getUUID("battle"));
            ticket.putUUID("owner",p.getUUID());
            ticket.putBoolean("guest",member!=p);
            ticket.putLong("until",now+160);
            ticket.putInt("mode",member.gameMode.getGameModeForPlayer().getId());
            ticket.putFloat("speed",member.getAbilities().getFlyingSpeed());
            ticket.putBoolean("flying",member.getAbilities().flying);
            ticket.putString("dimension",member.level().dimension().location().toString());
            put(ticket,"origin",safe(member,member.position(),0,member.position(),List.of()));
            for(int i=0;i<2;i++) ticket.putUUID(SLOTS[i],marks.get(i).getUUID());
            member.getPersistentData().put(KEY,ticket);
        }
        for(var member:List.of(p,marks.get(0),marks.get(1))) {
            member.closeContainer();
            member.stopRiding();
            member.stopUsingItem();
            if(member!=p) SpellPipeline.cancel(member,CastEndReason.INTERRUPTED_CONDITION);
            member.setGameMode(GameType.SPECTATOR);
            member.getAbilities().setFlyingSpeed(.05f);
            member.onUpdateAbilities();
            if(member!=p) member.setCamera(p);
        }
        MedicalFx.pair(MedicalFx.Kind.FLIGHT,p,p,160);
        visit(p);
    }

    private static void visit(ServerPlayer p) {
        var ticket=data(p);
        for(ServerPlayer q:p.serverLevel().players()) {
            if(!IceCombat.ally(p,q) || busy(q) || p.distanceToSqr(q)>36) continue;
            String key="seen."+q.getUUID();
            if(ticket.getBoolean(key)) continue;
            ticket.putBoolean(key,true);
            basic(q);
            MedicalFx.pair(MedicalFx.Kind.HEAL,p,q,22);
        }
    }

    static void basic(ServerPlayer p) {
        if(PlayerRescue.downed(p)) PlayerRescue.assist(p,1);
        Medicine.clean(p,false);
        Medicine.full(p);
        Medicine.shield(p,20);
    }

    private static void put(CompoundTag tag,String prefix,Vec3 pos) {
        tag.putDouble(prefix+"X",pos.x);tag.putDouble(prefix+"Y",pos.y);tag.putDouble(prefix+"Z",pos.z);
    }
    private static Vec3 pos(CompoundTag tag,String prefix) {
        return new Vec3(tag.getDouble(prefix+"X"),tag.getDouble(prefix+"Y"),tag.getDouble(prefix+"Z"));
    }
    private static boolean safeAt(ServerPlayer p,Vec3 loc,List<Vec3> taken) {
        ServerLevel level=p.serverLevel();
        BlockPos foot=BlockPos.containing(loc);
        if(!level.isInWorldBounds(foot) || !level.hasChunkAt(foot) || !level.getWorldBorder().isWithinBounds(foot)) return false;
        if(!level.getFluidState(foot).isEmpty() || !level.getFluidState(foot.above()).isEmpty()
                || level.getBlockState(foot).is(Blocks.FIRE) || level.getBlockState(foot.below()).is(Blocks.MAGMA_BLOCK)
                || level.getBlockState(foot.below()).is(Blocks.CAMPFIRE)) return false;
        var box=new AABB(loc.x-.3,loc.y,loc.z-.3,loc.x+.3,loc.y+1.8,loc.z+.3);
        return level.noCollision(p,box) && !level.noCollision(p,box.move(0,-.15,0))
                && taken.stream().noneMatch(v -> v.distanceToSqr(loc)<.95);
    }

    private static Vec3 safe(ServerPlayer p,Vec3 center,int side,Vec3 fallback,List<Vec3> taken) {
        if(side==0 && safeAt(p,center,taken)) return center;
        for(int radius=side==0?0:1;radius<=5;radius++) {
            for(int n=0;n<25;n++) {
                int dy=n%2==0?n/2:-(n+1)/2;
                for(int k=0;k<(radius==0?1:12);k++) {
                    double a=(k+(side<0?6:0))*Math.PI/6;
                    var point=center.add(radius*Math.cos(a),dy,radius*Math.sin(a));
                    var candidate=new Vec3(point.x,Math.floor(point.y),point.z);
                    if(safeAt(p,candidate,taken)) return candidate;
                }
            }
        }
        return fallback;
    }

    public static void exitKey(ServerPlayer p,MedicalFx.Exit key) {
        if(!busy(p) || !p.isSpectator()) return;
        var tag=data(p);
        if(tag.getBoolean("guest") || tag.getBoolean("ending")) return;
        if(key==MedicalFx.Exit.RELEASE) tag.putBoolean("armed",true);
        else if(tag.getBoolean("armed")) finish(p);
    }

    public static void finish(ServerPlayer p) {
        if(!busy(p)) return;
        var ticket=data(p);
        if(ticket.getBoolean("guest") || ticket.getBoolean("ending")) return;
        ticket.putBoolean("ending",true);
        Vec3 center=safe(p,p.position(),0,pos(ticket,"origin"),List.of());
        var used=new ArrayList<Vec3>();
        used.add(center);
        put(ticket,"end",center);
        for(int i=0;i<2;i++) {
            var q=p.server.getPlayerList().getPlayer(ticket.getUUID(SLOTS[i]));
            if(q==null || !same(q,ticket)) continue;
            var child=data(q);
            var point=safe(q,center,i==0?1:-1,pos(child,"origin"),used);
            used.add(point);
            put(child,"end",point);
            child.putBoolean("ending",true);
            release(q,child);
        }
        release(p,ticket);
        MedicalFx.at(MedicalFx.Kind.RETURN,p,center,52);
    }

    private static boolean same(ServerPlayer q,CompoundTag ticket) {
        return busy(q) && data(q).getUUID("cast").equals(ticket.getUUID("cast"));
    }

    private static void release(ServerPlayer p,CompoundTag tag) {
        if(!tag.getBoolean("released")) {
            tag.putBoolean("released",true);
            p.setCamera(p);
            p.setGameMode(GameType.byId(tag.getInt("mode")));
            p.getAbilities().setFlyingSpeed(tag.getFloat("speed"));
            p.getAbilities().flying=p.getAbilities().mayfly && tag.getBoolean("flying");
            p.onUpdateAbilities();
            var fallback=pos(tag,"origin");
            Vec3 point=safe(p,tag.contains("endX")?pos(tag,"end"):fallback,0,fallback,List.of());
            p.connection.teleport(point.x,point.y,point.z,p.getYRot(),p.getXRot());
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance=0;
        }
        if(tag.getBoolean("guest")) {
            if(!HighestRefresh.apply(p,tag)) return;
        } else {
            basic(p);
            SpellCaster.setChainCooldown(p,Strategies.RESCUE,(int)Math.ceil(6500*SpellPipeline.multiplier(p,"cooldown_multiplier")));
        }
        p.getPersistentData().remove(KEY);
    }

    private static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer p)) return;
        long now=p.level().getGameTime();
        if(p.getPersistentData().contains(MARKS)) {
            var marks=p.getPersistentData().getCompound(MARKS);
            if(!p.isAlive() || p.isSpectator() || PlayerRescue.downed(p) || now>marks.getLong("until")) {
                unmark(p);
                SpellPipeline.cancelCharacterChain(p,Strategies.RESCUE,CastEndReason.INTERRUPTED_CONDITION);
            } else {
                var list=marked(p);
                int count=(marks.hasUUID("first")?1:0)+(marks.hasUUID("second")?1:0);
                if(list.size()!=count) showMarks(p,list,marks.getLong("until"));
            }
        }
        if(!pending(p)) return;
        var t=data(p);
        if(t.getBoolean("ending")) {
            if(!t.getBoolean("released") || now%20==0) release(p,t);
            return;
        }
        var owner=p.server.getPlayerList().getPlayer(t.getUUID("owner"));
        if(owner==null || !same(owner,t)) {
            t.putBoolean("ending",true);
            release(p,t);
        } else if(now>=t.getLong("until") || !p.isSpectator() || p.level()!=owner.level()) finish(owner);
        else if(p==owner) {
            if(p.getAbilities().getFlyingSpeed()!=.05f) { p.getAbilities().setFlyingSpeed(.05f);p.onUpdateAbilities(); }
            visit(p);
        } else {
            if(p.getCamera()!=owner) p.setCamera(owner);
            p.setYRot(owner.getYRot());p.setXRot(owner.getXRot());
        }
    }

    static void register(IEventBus bus) {
        var events=NeoForge.EVENT_BUS;
        events.addListener(EventPriority.HIGHEST,Rebirth::tick);
        events.addListener(EventPriority.HIGHEST,(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p && sealed(p)
                    && !com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageClassification.usesForcedDamageRules(e.getSource()))
                e.setCanceled(true);
        });
        events.addListener((SpellEvent.PreCast e)->{
            if(e.context().caster() instanceof ServerPlayer p && busy(p)) e.setCanceled(true);
        });
        events.addListener((PlayerGameplayPayloadEvent e)->{if(busy(e.player())) e.setCanceled(true);});
        events.addListener((EntityTravelToDimensionEvent e)->{if(e.getEntity() instanceof ServerPlayer p && busy(p)) e.setCanceled(true);});
        events.addListener((LivingDeathConfirmedEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p) {
                unmark(p);
                if(!busy(p)) return;
                var owner=p.server.getPlayerList().getPlayer(data(p).getUUID("owner"));
                if(owner!=null && same(owner,data(p))) finish(owner);
            }
        });
        events.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p) {
                unmark(p);
                if(busy(p)) {
                    if(sealed(p)) { p.setCamera(p); data(p).putBoolean("ending",true); }
                    else finish(p);
                }
            }
        });
        events.addListener((PlayerEvent.PlayerLoggedInEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p) {
                unmark(p);
                if(busy(p)) data(p).putBoolean("ending",true);
            }
        });
        events.addListener((ServerStoppingEvent e)->{
            for(var p:List.copyOf(e.getServer().getPlayerList().getPlayers())) if(busy(p)) finish(p);
        });
        HighestRefresh.register();
    }
}
