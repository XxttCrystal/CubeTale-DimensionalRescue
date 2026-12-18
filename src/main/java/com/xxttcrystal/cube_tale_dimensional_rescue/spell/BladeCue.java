package com.xxttcrystal.cube_tale_dimensional_rescue.spell;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record BladeCue(int caster,int target,long start,Kind kind,int stage,Vec3 from,Vec3 to) implements CustomPacketPayload {
    public enum Kind { START, BLINK, DEAD, FINAL, CANCEL }
    public static final Type<BladeCue> TYPE=new Type<>(DimensionalRescue.id("blade_cue"));
    private static final StreamCodec<FriendlyByteBuf,BladeCue> CODEC=StreamCodec.of((buf,cue)->{
        buf.writeVarInt(cue.caster);buf.writeVarInt(cue.target);buf.writeLong(cue.start);buf.writeEnum(cue.kind);buf.writeByte(cue.stage);buf.writeVec3(cue.from);buf.writeVec3(cue.to);
    },buf->new BladeCue(buf.readVarInt(),buf.readVarInt(),buf.readLong(),buf.readEnum(Kind.class),buf.readByte(),buf.readVec3(),buf.readVec3()));
    @Override public Type<BladeCue> type(){return TYPE;}
    static void register(RegisterPayloadHandlersEvent event){event.registrar("1").playToClient(TYPE,CODEC,(cue,ctx)->ctx.enqueueWork(()->com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene.receive(cue)));}
    private static void send(ServerPlayer player,LivingEntity target,long start,Kind kind,int stage,Vec3 from,Vec3 to){
        var cue=new BladeCue(player.getId(),target==null?-1:target.getId(),start,kind,stage,from,to);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,cue);
    }
    static void track(ServerPlayer viewer,ServerPlayer caster,int stage,long start,LivingEntity target,boolean dead,Vec3 point){
        int id=target==null?-1:target.getId();PacketDistributor.sendToPlayer(viewer,new BladeCue(caster.getId(),id,start,Kind.START,stage,caster.position(),point));
        if(dead && target!=null) PacketDistributor.sendToPlayer(viewer,new BladeCue(caster.getId(),id,start,Kind.DEAD,stage,target.position(),point));
    }
    static void start(ServerPlayer p,int stage,LivingEntity t,long start){send(p,t,start,Kind.START,stage,p.position(),t==null?p.position():t.getBoundingBox().getCenter());}
    static void blink(ServerPlayer p,long start,LivingEntity t,Vec3 from,Vec3 to){send(p,t,start,Kind.BLINK,0,from,to);}
    static void dead(ServerPlayer p,long start,LivingEntity t,Vec3 point){send(p,t,start,Kind.DEAD,0,t.position(),point);}
    static void finalCut(ServerPlayer p,long start,LivingEntity t,Vec3 point){send(p,t,start,Kind.FINAL,0,point,point);}
    static void end(ServerPlayer p,long start,LivingEntity t,Vec3 point){send(p,t,start,Kind.CANCEL,0,p.position(),point);}
}
