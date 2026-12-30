package com.xxttcrystal.cube_tale_dimensional_rescue.medical;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang.MedicalScene;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record MedicalFx(Kind kind,int source,int target,Vec3 from,Vec3 to,int ticks) implements CustomPacketPayload {
    public enum Kind { DEFIB,AID,LINK,UNLINK,THROW,IMPACT,HEAL,WOUND,MELTDOWN,MARK,UNMARK,FLIGHT,RETURN,PROTECT,ROLL }
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> SAW = sound("saw");
    // Only drawing the saw uses this event.
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAPON_DRAW = sound("saw_switch");
    public static final DeferredHolder<SoundEvent, SoundEvent> INJECTOR_SHOT = sound("injector_shot");
    private static final DeferredHolder<SoundEvent, SoundEvent> AID = sound("aid");
    private static final DeferredHolder<SoundEvent, SoundEvent> SUPPORT = sound("support");
    private static final DeferredHolder<SoundEvent, SoundEvent> DENIAL = sound("denial");
    private static final DeferredHolder<SoundEvent, SoundEvent> DEFIBRILLATOR = sound("defibrillator");
    private static final DeferredHolder<SoundEvent, SoundEvent> REBIRTH = sound("rebirth");
    private static final DeferredHolder<SoundEvent, SoundEvent> REBIRTH_RETURN = sound("rebirth_return");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register("bingtang." + name, SoundEvent::createVariableRangeEvent);
    }

    private static final Type<MedicalFx> TYPE=new Type<>(DimensionalRescue.id("medical_effect"));
    private static final StreamCodec<FriendlyByteBuf,MedicalFx> CODEC=StreamCodec.of((b,v)->{
        b.writeEnum(v.kind);b.writeVarInt(v.source);b.writeVarInt(v.target);
        b.writeVec3(v.from);b.writeVec3(v.to);b.writeVarInt(v.ticks);
    },b->new MedicalFx(b.readEnum(Kind.class),b.readVarInt(),b.readVarInt(),b.readVec3(),b.readVec3(),b.readVarInt()));
    @Override public Type<MedicalFx> type() { return TYPE; }

    public enum Exit implements CustomPacketPayload {
        RELEASE, END;
        private static final Type<Exit> TYPE=new Type<>(DimensionalRescue.id("end_rebirth"));
        @Override public Type<Exit> type() { return TYPE; }
    }
    static void register(RegisterPayloadHandlersEvent event) {
        var channel=event.registrar("1");
        channel.playToClient(TYPE,CODEC,(msg,ctx)->ctx.enqueueWork(()-> MedicalScene.receive(msg)));
        channel.playToServer(Exit.TYPE,ByteStream.CODEC,(msg,ctx)->ctx.enqueueWork(()->{
            if(ctx.player() instanceof ServerPlayer p) Rebirth.exitKey(p,msg);
        }));
    }
    private static final class ByteStream {
        private static final StreamCodec<FriendlyByteBuf,Exit> CODEC=StreamCodec.of((b,v)->b.writeEnum(v),b->b.readEnum(Exit.class));
    }
    public static void defib(ServerPlayer p) { pair(Kind.DEFIB,p,p,76); }
    static void pair(Kind kind,ServerPlayer p,Entity q,int ticks) {
        var msg=new MedicalFx(kind,p.getId(),q.getId(),p.getEyePosition(),q.getBoundingBox().getCenter(),ticks);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p,msg);
        if(q!=p && q instanceof ServerPlayer other && p.distanceToSqr(other)>4096)
            PacketDistributor.sendToPlayer(other,msg);
        // Only completed actions make a sound. Rebuilding marks and ongoing link ticks stay silent.
        SoundEvent sound = switch (kind) {
            case AID -> AID.get();
            case LINK -> SUPPORT.get();
            case DEFIB -> DEFIBRILLATOR.get();
            case MELTDOWN -> SoundEvents.ENDER_DRAGON_GROWL;
            case FLIGHT -> REBIRTH.get();
            default -> null;
        };
        if (sound != null) {
            float volume = kind == Kind.MELTDOWN ? 1f : .85f;
            p.serverLevel().playSound(null, p, sound, SoundSource.PLAYERS, volume, 1f);
            if (q instanceof ServerPlayer ally && p.distanceToSqr(ally) > Math.pow(sound.getRange(volume), 2))
                ally.playNotifySound(sound, SoundSource.PLAYERS, volume * .65f, 1f);
        }
    }
    static void at(Kind kind,ServerPlayer p,Vec3 at,int ticks) {
        PacketDistributor.sendToPlayersNear(p.serverLevel(),null,at.x,at.y,at.z,96,new MedicalFx(kind,p.getId(),-1,at,at,ticks));
        if (kind == Kind.IMPACT) {
            // A single positional burst per projectile, independent of the number of targets.
            var sound = DENIAL.get();
            p.serverLevel().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, .9f, 1f);
            if (p.distanceToSqr(at) > Math.pow(sound.getRange(.9f), 2))
                p.playNotifySound(sound, SoundSource.PLAYERS, .28f, 1f);
        } else if (kind == Kind.RETURN) {
            p.serverLevel().playSound(null, at.x, at.y, at.z, REBIRTH_RETURN.get(), SoundSource.PLAYERS, .8f, 1f);
        }
    }
    static void roll(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p,new MedicalFx(Kind.ROLL,p.getId(),p.getId(),p.position(),p.position(),0));
    }
}
