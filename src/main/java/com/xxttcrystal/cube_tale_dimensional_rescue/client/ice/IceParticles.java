package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceFx;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Server sends one cue. Local particle settings and distance govern incidental fragments, never hit feedback. */
final class IceParticles {
    private static final double TAU = 2 * Math.PI;
    private static final int CUT_BURST = 30, CUT_HOLD = 6, CUT_TRAIL = 24;
    private static final ParticleOptions ICE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState());
    private static final ParticleOptions FROST = new DustParticleOptions(new Vector3f(.22f,.78f,1), .78f);
    private static final ParticleOptions GLINT = new DustParticleOptions(new Vector3f(1,.76f,.31f), .93f);
    private final ClientLevel world;
    private final Vec3 eye;
    private final RandomSource random;
    private int remaining;

    IceParticles(ClientLevel world, Minecraft mc) {
        this.world = world;
        random = world.random;
        eye = mc.gameRenderer.getMainCamera().getPosition();
        remaining = switch (mc.options.particles().get()) {
            case ALL -> 100;
            case DECREASED -> 48;
            case MINIMAL -> 10;
        };
    }

    private void spawn(ParticleOptions type, Vec3 p, Vec3 velocity) {
        if (remaining <= 0) return;
        double distance = p.distanceToSqr(eye);
        if (distance > 32 * 32 || distance < 2.25 || (distance > 18 * 18 && random.nextBoolean())) return;
        if ((type == ParticleTypes.END_ROD || type == ICE) && distance < 6.25) return;
        if (distance < 10 && p.add(velocity.scale(4)).distanceToSqr(eye) < 2.25) return;
        remaining--;
        world.addParticle(type,p.x,p.y,p.z,velocity.x,velocity.y,velocity.z);
    }

    private double roll() { return random.nextDouble(); }

    void storm(double power) {
        int count = (int) (remaining * .33 * power);
        for (int n = 0; n < count; n++) {
            Vec3 point = eye.add(roll()*22 - 13, roll()*7.5 - .88, roll()*22 - 12);
            Vec3 wind = new Vec3(.17 + .24*roll(), -.055 - .14*roll(), .055 + .097*roll());
            spawn(n%10 == 0 ? FROST : ParticleTypes.SNOWFLAKE, point, wind);
        }
    }

    private void enchant(Vec3 center, double radius, int count) {
        // EnchantProvider starts at position + offset and flies back towards position, falling 1.2 blocks.
        for (int i = 0; i < count && remaining > 0; i++) {
            Vec3 offset = radial(roll() * TAU).scale(radius * (.8 + roll() * .2));
            Vec3 out = center.add(offset).add(0,.12 + roll() * .31,0);
            var end = center.add(offset.scale(.2)).add(0, 1.63 + roll() * .53, 0);
            spawn(ParticleTypes.ENCHANT, end, out.subtract(end));
        }
    }

    private ParticleOptions flakes(int n) {
        return switch (n % 7) {
            case 0 -> ParticleTypes.END_ROD;
            case 2, 4 -> FROST;
            case 5 -> ParticleTypes.ELECTRIC_SPARK;
            default -> ParticleTypes.SNOWFLAKE;
        };
    }

    private void spray(Vec3 center, int count, double radius, double strength, boolean chip) {
        for (int i = 0; i < count && remaining > 0; i++) {
            var dir = radial(roll()*TAU);
            Vec3 p = center.add(dir.scale(roll()*radius)).add(0,roll()*.61,0);
            var speed = dir.scale((.04+roll())*strength).add(0,(roll()+.3)*strength,0);
            spawn(chip && i%5 == 1 ? ICE : flakes(i), p, speed);
        }
    }

    void emit(IceFx fx, int t, double q) {
        if (remaining <= 0) return;
        var actor = world.getEntity(fx.actor());
        var target = world.getEntity(fx.target());
        Vec3 at = actor == null ? fx.from() : actor.position();
        if (at.distanceToSqr(eye) > 96 * 96) return;
        double yaw = actor == null ? 0 : -Math.toRadians(actor.getYRot());
        switch (fx.kind()) {
            case SUMMON -> { if (t < 5) enchant(fx.to(),1.14,4); }
            case LINE -> { if (t <= 5) enchant(fx.from(),1.56,4); }
            case SEAL -> { if (t < 35 && t%2 == 0) enchant(fx.to(),1.52,3); }
            case CARVE -> { if (t < 24 && t%2 == 0) enchant(at,.89,3); }
            case OATH -> {
                enchant(at, 1.68, 2);
                enchant(target == null ? fx.to() : target.position(), 1.68, 2);
            }
            case PACT -> {
                if (t < 12) {
                    enchant(at, 1.44, 3);
                    if (target != null) enchant(target.position(), 1.44, 3);
                }
            }
            case REVIVE -> { if (t < 6) enchant(at,1.51,5); }
            case LINK, HOOK -> { if (t == 5) enchant(fx.to().add(0,-.74,0),1.13,8); }
            default -> {}
        }
        switch (fx.kind()) {
            case LINK, HOOK -> {
                Vec3 hand = at.add(radial(yaw+.59).scale(.61)).add(0,1.23,0);
                Vec3 point = hand.lerp(fx.from().lerp(fx.to(),ease((t-2.8)/2.5)),ease((t+1)/3.8));
                if (t < 10) for (int j = 0; j < 8; j++) {
                    Vec3 p = hand.lerp(point,.36 + roll()*.64).add(radial(roll()*TAU).scale(.15));
                    spawn(flakes(j),p,radial(roll()*TAU).scale(.039).add(0,.044,0));
                }
                if (t == 5 || fx.kind()==IceFx.Kind.HOOK && (t == 7 || t == 9))
                    spray(fx.to(),19,.41,.174,true);
            }
            case SLASH -> {
                if (t < 1 || t >= FrostCut.BLADE_END) return;
                boolean burst = t <= 4;
                boolean receding = FrostCut.remaining(t,0) < 1;
                int count = burst ? CUT_BURST : receding ? CUT_TRAIL : CUT_HOLD;
                double origin = Math.atan2(fx.to().x,fx.to().z);
                double hand = actor instanceof net.minecraft.world.entity.LivingEntity e
                        && e.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
                double sweep = FrostCut.bladeSweep(t);
                double r = fx.scale()*FrostCut.reach(t);
                for (int i = 0; i < count && remaining > 0; i++) {
                    boolean inner = i % (burst ? 3 : 4) == 0;
                    double part;
                    if (receding) part = FrostCut.sparkPosition(t,roll());
                    else if (burst) part = sweep * (t >= 3 ? .04+.76*roll()*roll() : .5+.48*roll());
                    else part = sweep * (.04+.91*roll());
                    if (part > 1 || FrostCut.remaining(t,part) <= 0) continue;
                    var dir = radial(origin + hand * (part-.5)*Math.PI);
                    double radius = r * (inner ? FrostCut.INNER : 1);
                    var edge = fx.from().add(dir.scale(radius*(.86+.21*roll())))
                            .add(0,FrostCut.y(part)+roll()*.31-.08,0);
                    // UP x radial is the tangent for increasing sweep progress. Mirror it with the hand.
                    var tangent = UP.cross(dir).scale(hand);
                    var drift = receding
                            ? tangent.scale(radius*(.017+.027*roll())).add(dir.scale(.10*roll()-.05))
                                    .add(0,.14*roll()-.045,0)
                            : dir.scale(.02+roll()*.04).add(tangent.scale(inner ? .055 : .14))
                                    .add(0,roll()*.13-.04,0);
                    // Limit long-lived snow to the opening stroke. Later motes follow the moving edge.
                    spawn(burst && i%4 == 0 ? ParticleTypes.SNOWFLAKE : ParticleTypes.ELECTRIC_SPARK,
                            edge, burst || receding ? drift : drift.scale(.54));
                }
            }
            case SUMMON, IMPACT -> {
                boolean entry = fx.kind()==IceFx.Kind.SUMMON;
                Vec3 center = entry ? fx.to() : fx.from();
                if (t < 7) spray(center, t < 2 ? 22 : 8, entry ? .94 : 2.25, entry ? .116 : .249, true);
                if (entry && fx.scale() == 3 && target != null)
                    spray(target.position().add(0,.6,0), 8, .66, .12, true);
            }
            case RUSH -> {
                if (actor == null) return;
                if (t <= 7) spray(fx.from(),4,.62,.089,false);
                if (t > 7 && t < 22) {
                    var side = fx.to().cross(UP);
                    for (int j = 0; j < 11; j++) {
                        Vec3 lane = at.add(side.scale(roll()*1.4-.7)).add(0, .11 + roll()*1.47, 0);
                        Vec3 vel = fx.to().scale(-.18-.13*roll()).add(0,roll()*.18,0);
                        spawn(j%5==1 ? ICE : flakes(j),lane,vel);
                    }
                }
            }
            case SEAL, CARVE, OATH -> {
                boolean item = fx.kind()==IceFx.Kind.CARVE;
                boolean oath = fx.kind()==IceFx.Kind.OATH;
                Vec3 cell = item ? at.add(radial(yaw).scale(.95)).add(0,.91,0) : fx.to();
                for (int i = 0; i < (oath ? 11 : item ? 4 : 7); i++) {
                    Vec3 source = oath && i%2==0 ? at : cell;
                    var dir = radial(i*2.4+t*.23);
                    double radius = item ? .91-.63*q : (1.38-.48*q)*(.71+.52*roll());
                    if (item && actor == Minecraft.getInstance().player) {
                        // Keep the face of the small idol readable, even when switching perspective mid-cast.
                        if (i > 1) break;
                        dir = radial(yaw + (i == 0 ? -1 : 1) * Math.PI / 2);
                        radius = .61 + .09 * Math.sin(t * .6);
                        Vec3 point = cell.add(dir.scale(radius)).add(0, -.22 + roll() * .76, 0);
                        spawn(i == 0 ? GLINT : FROST, point, dir.scale(.01).add(0,.043,0));
                        continue;
                    }
                    var point = source.add(dir.scale(radius)).add(0,roll()*(item?.64:2.75),0);
                    var flake = i % 4 == 0 ? GLINT : item && i == 1 ? FROST : flakes(i);
                    spawn(flake, point,
                            dir.scale(item ? -.079 : -.026).add(UP.cross(dir).scale(.079)).add(0,.068,0));
                }
            }
            case PACT -> {
                if (t < 4) {
                    spray(fx.from(),18,.83,.214,false);
                    spray(fx.to(),18,.83,.214,false);
                }
            }
            case BREAK, SHATTER, REVIVE, BITE -> {
                if (t < 5) spray(at.add(0,.81,0),t==0?32:12,.87,.23,true);
                if (t >= 2 && t <= 10 && fx.kind() == IceFx.Kind.BREAK) {
                    double r = 7 * ease(1.6 * q + .042);
                    for (int i=0; i<14; i++) {
                        var dir = radial((i + roll()) * TAU / 14);
                        spawn(flakes(i),fx.from().add(dir.scale(r)).add(0,.22,0),
                                dir.scale(.08).add(0,.08 + .14 * roll(),0));
                    }
                }
            }
            case HEAL, SHIELD, TOTEM, ECHO -> {
                if (t < 9) for (int j = 0; j<6; j++) {
                    var point = at.add(radial(j*TAU/6+q*TAU).scale(.76)).add(0,1.81*q+.17,0);
                    spawn(j%3 == 0 ? GLINT : flakes(j),point,new Vec3(0,.083,0));
                }
            }
            case FADE, EXPIRE -> { if (t == 0) spray(at,19,.84,.077,false); }
            case CANCEL -> {}
        }
    }
}
