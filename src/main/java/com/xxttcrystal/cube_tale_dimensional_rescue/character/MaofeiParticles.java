package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// One packet per ring or segment. All dots are ordinary vanilla particles.
record MaofeiParticles(Kind kind, Vec3 at, float value, float dx, float dz) implements CustomPacketPayload {
    enum Kind { VIGIL, IMPACT, STEP, FALL, SPLASH, TO_WICK, TO_EMBERS }
    private static final Type<MaofeiParticles> TYPE = new Type<>(DimensionalRescue.id("maofei_particles"));
    private static final StreamCodec<FriendlyByteBuf, MaofeiParticles> CODEC = StreamCodec.of((b, v) -> {
        b.writeEnum(v.kind); b.writeVec3(v.at); b.writeFloat(v.value); b.writeFloat(v.dx); b.writeFloat(v.dz);
    }, b -> new MaofeiParticles(b.readEnum(Kind.class), b.readVec3(), b.readFloat(), b.readFloat(), b.readFloat()));
    @Override public Type<MaofeiParticles> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playToClient(TYPE, CODEC, (msg, ctx) -> ctx.enqueueWork(() -> Client.emit(msg)));
    }

    static void send(ServerPlayer p, Vec3 at, Kind kind, double value) {
        send(p, at, kind, value, 0, 0);
    }

    static void fall(ServerPlayer p, Vec3 tip, Vec3 back) {
        send(p, tip, Kind.FALL, back.y, (float)back.x, (float)back.z);
    }

    private static void send(ServerPlayer p, Vec3 at, Kind kind, double value, float dx, float dz) {
        PacketDistributor.sendToPlayersNear(p.serverLevel(), null, at.x, at.y, at.z, 32,
                new MaofeiParticles(kind, at, (float)value, dx, dz));
    }

    @EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
    static final class Client {
        private static final List<Dot> STEPS = new ArrayList<>();
        private static final int GROW = 8, HOLD = 12;
        private static final int SPLASH_TICKS = 5;
        // Vanilla flame velocity decays by 0.96 each tick. Keep the same final radius.
        private static final double SPLASH_TRAVEL = (1 - Math.pow(.96, SPLASH_TICKS)) / (1 - .96);

        private static final class Dot {
            final Particle particle;
            final Vec3 start, end;
            int age;

            Dot(Particle particle, Vec3 start, Vec3 end) {
                this.particle = particle;
                this.start = start;
                this.end = end;
            }

            boolean advance() {
                if (!particle.isAlive() || age >= GROW + HOLD) return true;
                double t = Math.min(1, ++age / (double)GROW);
                var delta = start.lerp(end, t * (2 - t)).subtract(particle.getPos());
                // Cancel the END_ROD particle's slight gravity while it holds its final radius.
                particle.setParticleSpeed(delta.x, delta.y + .0005, delta.z);
                particle.setColor(1, 1, 1);
                return false;
            }
        }

        @SubscribeEvent
        public static void tick(ClientTickEvent.Pre event) {
            var mc = Minecraft.getInstance();
            if (mc.level == null) STEPS.clear();
            else if (!mc.isPaused()) STEPS.removeIf(Dot::advance);
        }

        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel().isClientSide()) {
                STEPS.clear();
                MaofeiFormEffects.clear();
            }
        }

        @SubscribeEvent
        public static void afterParticles(ClientTickEvent.Post event) {
            var mc = Minecraft.getInstance();
            if (mc.level != null && !mc.isPaused()) MaofeiFormEffects.tick();
        }

        private static void ring(MaofeiParticles fx) {
            var engine = Minecraft.getInstance().particleEngine;
            boolean white = fx.kind == Kind.STEP;
            int count = white ? 22 : 24;
            Vec3 center = fx.at.add(0, .09, 0);
            if (!white) {
                var flash = engine.createParticle(ParticleTypes.EXPLOSION, center.x, center.y + .12, center.z, .88, 0, 0);
                if (flash != null) {
                    flash.scale(.64f);
                    flash.setLifetime(4);
                }
            }
            for (int i = 0; i < count; i++) {
                double angle = i * 2 * Math.PI / count;
                Vec3 ray = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                Vec3 start = center.add(ray.scale(.14));
                var dot = engine.createParticle(white ? ParticleTypes.END_ROD : ParticleTypes.FLAME,
                        start.x, start.y, start.z, 0, 0, 0);
                if (dot == null) continue;
                dot.setPos(start.x, start.y, start.z);
                dot.scale(white ? .62f : .76f);
                if (white) {
                    dot.setLifetime(GROW + HOLD);
                    STEPS.add(new Dot(dot, start, center.add(ray.scale(fx.value))));
                } else {
                    double speed = (fx.value - .14) / SPLASH_TRAVEL;
                    dot.setParticleSpeed(ray.x * speed, 0, ray.z * speed);
                    dot.setLifetime(SPLASH_TICKS);
                }
            }
        }

        static void emit(MaofeiParticles fx) {
            var mc = Minecraft.getInstance();
            var level = mc.level;
            if (level == null) return;
            Vec3 p = fx.at;
            if (fx.kind == Kind.TO_WICK || fx.kind == Kind.TO_EMBERS) {
                MaofeiFormEffects.start(p, fx.kind == Kind.TO_EMBERS, (long)fx.value);
                return;
            }
            if (fx.kind == Kind.FALL) {
                var back = new Vec3(fx.dx, fx.value, fx.dz);
                // Sample the slanted path at the original spacing, excluding the previous tip.
                int count = Math.max(1, (int)Math.round(back.length() / .95));
                for (int i = 0; i < count; i++) {
                    var point = p.add(back.scale(i / (double)count));
                    level.addParticle(ParticleTypes.FLAME, point.x, point.y, point.z, 0, -.012, 0);
                }
                return;
            }
            if (fx.kind == Kind.STEP || fx.kind == Kind.SPLASH) {
                ring(fx);
                return;
            }
            boolean impact = fx.kind == Kind.IMPACT;
            if (impact) level.addParticle(ParticleTypes.EXPLOSION, p.x, p.y + .22, p.z, .68, 0, 0);
            int count = impact ? 20 : 48;
            for (int i = 0; i < count; i++) {
                double angle = i * 2 * Math.PI / count;
                double x = Math.cos(angle), z = Math.sin(angle);
                level.addParticle(impact ? ParticleTypes.FLAME : ParticleTypes.END_ROD,
                        p.x + x * fx.value, p.y + .09, p.z + z * fx.value,
                        .009 * x, .005 + level.random.nextDouble() * .014, .009 * z);
            }
        }
    }
}
