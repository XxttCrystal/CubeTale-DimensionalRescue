package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.WhiteScenes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Discrete VFX anchors only. No visual effect can create a second projectile or damage event. */
public record WhiteFx(Kind kind, int actor, Vec3 at, Vec3 direction, boolean full) implements CustomPacketPayload {
    public enum Kind { LEAP, SLIP, RECALL, NIGHT, VANISH, SIP, REVEAL, BLOOM, LAUNCH, PIERCE, WALL, SEAL, CUT, FALL }
    private static final Type<WhiteFx> TYPE = new Type<>(DimensionalRescue.id("white_fx"));
    private static final StreamCodec<FriendlyByteBuf, WhiteFx> CODEC = StreamCodec.of((b, f) -> {
        b.writeEnum(f.kind);
        b.writeVarInt(f.actor);
        b.writeVec3(f.at);
        b.writeVec3(f.direction);
        b.writeBoolean(f.full);
    }, b -> new WhiteFx(b.readEnum(Kind.class), b.readVarInt(), b.readVec3(), b.readVec3(), b.readBoolean()));

    @Override public Type<WhiteFx> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent e) {
        e.registrar("1").playToClient(TYPE, CODEC, (f, ctx) -> ctx.enqueueWork(() -> WhiteScenes.add(f)));
    }

    private static void send(Entity actor, Kind kind, Vec3 point, Vec3 direction, boolean full) {
        if (!(actor.level() instanceof ServerLevel world)) return;
        var message = new WhiteFx(kind, actor.getId(), point, direction, full);
        if (kind == Kind.SIP && actor instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, message);
        else PacketDistributor.sendToPlayersNear(world, null, point.x, point.y, point.z,
                kind == Kind.WALL || kind == Kind.LAUNCH ? 96 : 48, message);
    }

    static void cue(Entity actor, Kind kind) {
        send(actor, kind, actor.position(), actor.getLookAngle(), false);
    }

    private static void sound(Entity at, SoundEvent cue, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), cue, SoundSource.PLAYERS, volume, pitch);
    }

    static void stand(ServerPlayer player) {
        sound(player, SoundEvents.TOTEM_USE, .46f, 1.45f);
        VeilParticles.from(player,()->player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY(.55),
                player.getZ(), 13, .28, .5, .28, .09));
    }

    static void leap(ServerPlayer player, boolean low) {
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, .45f, low ? 1.4f : 1.05f);
        cue(player, low ? Kind.SLIP : Kind.LEAP);
    }

    static void throwing(ServerPlayer p, int row) {
        if ((row & 1) == 0) sound(p, SoundEvents.TRIDENT_THROW.value(), .20f, 1.42f + .11f * row);
    }

    static void petals(ServerPlayer p) {
        sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, .27f, 1.54f);
    }

    static void recall(ServerPlayer p) {
        sound(p, SoundEvents.TRIDENT_RETURN, .53f, 1.34f);
        cue(p, Kind.RECALL);
    }

    static void night(ServerPlayer p) {
        sound(p, SoundEvents.AMETHYST_BLOCK_RESONATE, .43f, .65f);
        cue(p, Kind.NIGHT);
    }

    static void vanish(ServerPlayer p) {
        sound(p, SoundEvents.ENDERMAN_TELEPORT, .2f, 1.75f);
        cue(p, Kind.VANISH);
    }

    static void draw(ServerPlayer p, int tick) {
        if (tick == 0) sound(p, SoundEvents.CROSSBOW_LOADING_START.value(), .5f, .82f);
        if (tick == 50) sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, .68f, 1.28f);
    }

    static void shoot(ServerPlayer p, Vec3 direction, boolean full) {
        send(p, Kind.LAUNCH, p.getEyePosition(), direction.normalize(), full);
        sound(p, SoundEvents.CROSSBOW_SHOOT, 1.15f, .68f);
        sound(p, SoundEvents.WARDEN_SONIC_BOOM, full ? 1.18f : .72f, full ? .78f : 1.08f);
        if (full) sound(p, SoundEvents.TRIDENT_THROW.value(), .84f, .62f);
    }

    // Keep positional sound for anyone in range. Beyond its audible radius only
    // the shooter receives a quiet confirmation, never a second nearby slam.
    private static void contact(WhiteBlade blade, Vec3 at, SoundEvent sound, float volume, float pitch) {
        blade.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
        if (blade.getOwner() instanceof ServerPlayer archer && archer.level()==blade.level()
                && archer.distanceToSqr(at)>Math.pow(sound.getRange(volume),2))
            archer.playNotifySound(sound, SoundSource.PLAYERS, volume*.24f, pitch);
    }

    static void wall(WhiteBlade blade, Vec3 at, boolean full) {
        send(blade, Kind.WALL, at, blade.getDeltaMovement().normalize(), full);
        contact(blade, at, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.35f, .72f);
        contact(blade, at, SoundEvents.TRIDENT_HIT_GROUND, 1.15f, .62f);
    }

    static void seal(Entity target) {
        sound(target, SoundEvents.BEACON_ACTIVATE, .49f, 1.6f);
        cue(target, Kind.SEAL);
    }

    static void rain(ServerLevel level, Vec3 pos) {
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ARMOR_EQUIP_IRON.value(),
                SoundSource.PLAYERS, .23f, 1.1f + level.random.nextFloat() * .45f);
    }

    static void impact(WhiteBlade blade, Vec3 at, boolean full, boolean fall) {
        if (blade.phase() == WhiteBlade.Phase.ARROW) {
            send(blade, Kind.PIERCE, at, blade.getDeltaMovement().normalize(), full);
            contact(blade, at, SoundEvents.TRIDENT_HIT, .9f, .62f);
        } else send(blade, fall ? Kind.FALL : Kind.CUT, at, blade.getDeltaMovement().normalize(), false);
    }
}
