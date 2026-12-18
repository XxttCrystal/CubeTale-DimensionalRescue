package com.xxttcrystal.cube_tale_dimensional_rescue.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceScenes;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Short-lived world-space cues; collision, actors and timeouts belong to the server. */
public record IceFx(Kind kind, int actor, int target, Vec3 from, Vec3 to, float scale) implements CustomPacketPayload {
    public enum Kind {
        LINK, HOOK, SHIELD, BREAK, SLASH, SUMMON, LINE, IMPACT, SHATTER,
        SEAL, CARVE, TOTEM, TRIGGER, REVIVE, FADE, OATH, PACT, ECHO, HEAL, EXPIRE, BITE, CANCEL, RUSH
    }

    static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> TOTEM_GLITTER =
            PARTICLES.register("frost_totem", () -> new SimpleParticleType(false));
    static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, DimensionalRescue.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> SLASH_SOUND =
            SOUNDS.register("rending_frost", SoundEvent::createVariableRangeEvent);
    private static final Type<IceFx> TYPE = new Type<>(DimensionalRescue.id("ice_fx"));
    private static final StreamCodec<FriendlyByteBuf, IceFx> CODEC = StreamCodec.of((buf, fx) -> {
        buf.writeEnum(fx.kind);
        buf.writeVarInt(fx.actor);
        buf.writeVarInt(fx.target);
        buf.writeVec3(fx.from);
        buf.writeVec3(fx.to);
        buf.writeFloat(fx.scale);
    }, buf -> new IceFx(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarInt(),
            buf.readVec3(), buf.readVec3(), buf.readFloat()));

    @Override public Type<IceFx> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (fx, ctx) -> ctx.enqueueWork(() -> IceScenes.add(fx)));
    }

    public static void at(Entity actor, Kind kind) {
        send(actor, kind, actor.position(), actor.position(), null, 1);
    }

    public static void send(Entity actor, Kind kind, Vec3 from, Vec3 to, @Nullable Entity target, float scale) {
        if (!(actor.level() instanceof ServerLevel level)) return;
        var fx = new IceFx(kind, actor.getId(), target == null ? -1 : target.getId(), from, to, scale);
        if (kind == Kind.TRIGGER) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(actor, fx);
            return;
        }
        // The initial weather cue must also reach observers too far away to track either party member.
        if (kind == Kind.PACT) PacketDistributor.sendToPlayersInDimension(level, fx);
        else PacketDistributor.sendToPlayersNear(level, null, actor.getX(), actor.getY(), actor.getZ(), 96, fx);
        var sound = switch (kind) {
            case LINK, HOOK -> SoundEvents.CHAIN_PLACE;
            case SLASH -> SLASH_SOUND.get();
            case BREAK, SHATTER, IMPACT -> SoundEvents.GLASS_BREAK;
            case SUMMON, CARVE, SEAL, OATH -> SoundEvents.AMETHYST_BLOCK_RESONATE;
            case LINE -> SoundEvents.TRIDENT_RIPTIDE_1.value();
            case PACT, REVIVE -> SoundEvents.BEACON_ACTIVATE;
            case SHIELD, TOTEM, HEAL, ECHO -> SoundEvents.AMETHYST_BLOCK_CHIME;
            default -> null;
        };
        if (sound != null) level.playSound(null, actor.getX(), actor.getY(), actor.getZ(), sound,
                SoundSource.PLAYERS, kind == Kind.SHIELD ? .4f : .82f, kind == Kind.HOOK ? .78f : kind == Kind.SLASH ? 1f : 1.15f);
    }
}
