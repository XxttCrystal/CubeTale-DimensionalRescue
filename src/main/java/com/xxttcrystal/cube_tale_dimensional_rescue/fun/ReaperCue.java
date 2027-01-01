package com.xxttcrystal.cube_tale_dimensional_rescue.fun;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ReaperScene;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One bounded snapshot per gesture. The client owns the geometry and particle simulation. */
public record ReaperCue(ResourceLocation world, int owner, Kind kind, Vec3 from, Vec3 to, int subject)
        implements CustomPacketPayload {
    public enum Kind {
        SAVE, RELEASE, GHOST, RECALL, IMPACT, EXTRACT, SOUL, BREAK, CHANT, CROSS, BACK,
        MIRROR, SWAP, REAP, EXECUTE, OPEN, FIELD, LOCK, SLASH, LAST, MELEE, SHATTER, FADE, HIT
    }
    private static final Type<ReaperCue> TYPE = new Type<>(DimensionalRescue.id("reaper_scene"));
    private static final StreamCodec<FriendlyByteBuf,ReaperCue> CODEC = StreamCodec.of((b,m) -> {
        b.writeResourceLocation(m.world);
        b.writeVarInt(m.owner);
        b.writeEnum(m.kind);
        b.writeVec3(m.from);
        b.writeVec3(m.to);
        b.writeVarInt(m.subject);
    }, b -> new ReaperCue(b.readResourceLocation(),b.readVarInt(),b.readEnum(Kind.class),
            b.readVec3(),b.readVec3(),b.readVarInt()));

    @Override public Type<ReaperCue> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,CODEC,(cue,ctx) -> ctx.enqueueWork(() -> ReaperScene.accept(cue)));
    }
    // The attacker has already animated the input. Forward an accepted attack only to its observers.
    static void melee(net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !p.isSpectator() &&
                p.getMainHandItem().is(com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems.ECLIPSE_SCYTHE)) {
            PacketDistributor.sendToPlayersTrackingEntity(p, new ReaperCue(p.level().dimension().location(),
                    p.getId(),Kind.MELEE,p.position(),p.position(),0));
        }
    }
    static void at(ServerPlayer p,Kind kind,Vec3 at) { send(p,kind,at,at,0); }
    static void send(ServerPlayer p,Kind kind,Vec3 a,Vec3 b,int subject) {
        var center=a.lerp(b,.5);
        var level=p.serverLevel();
        PacketDistributor.sendToPlayersNear(level,null,center.x,center.y,center.z,
                64 + Math.min(48,center.distanceTo(a)),new ReaperCue(level.dimension().location(),p.getId(),kind,a,b,subject));
    }
}
