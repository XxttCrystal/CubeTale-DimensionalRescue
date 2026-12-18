package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceFx;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Each stroke has an in-world scale. Gold travels inward for aid, blue travels outward for control. */
final class IcePatterns {
    private static final double TAU = Math.PI * 2;

    private IcePatterns() {}

    static void draw(IceMesh m, IceFx fx, @Nullable Entity actor, Vec3 at, Vec3 target, double t, double q) {
        double opacity = 1 - ease((q - .48) / .52);
        Vec3 feet = at.add(0, .05, 0);
        switch (fx.kind()) {
            case LINK, HOOK -> {
                double facing = actor == null ? 0 : -Math.toRadians(actor.getYRot());
                Vec3 hand = at.add(radial(facing + .59).scale(.61)).add(0, 1.23, 0);
                Vec3 caught = fx.from().lerp(fx.to(), ease((t - 2.8) / 2.5));
                Vec3 tip = hand.lerp(caught, ease((t + 1) / 3.8) * (1 - ease((t - 10) / 4)));
                boolean rescue = fx.kind() == IceFx.Kind.LINK;
                m.crystal(tip, tip.subtract(hand).normalize().scale(.26), .126, fade(rescue ? GOLD : BLUE, opacity));
                if (!rescue) {
                    for (int i = 0; i < 3; i++) {
                        double hit = (t - 5 - i * 2) / 3;
                        if (hit < 0 || hit > 1) continue;
                        var p = fx.to().add(0, (i - 1) * .35, 0);
                        m.ring(p, .42 + hit * .65, .094, 8, i, TAU, fade(WHITE, 1 - hit));
                        sparks(m, p, hit, .97, 7, CYAN);
                    }
                } else if (t > 4.7) {
                    double rise = ease((t - 4.7) / 7);
                    var p = fx.to().add(0, rise * 1.3 - .58, 0);
                    m.ring(p, .55, .067, 12, t * .22, TAU, fade(GOLD, opacity));
                    m.ring(p.add(0,.08,0), .51, .039, 12, -t * .22, TAU, fade(WHITE, opacity));
                }
            }
            case SLASH -> FrostCut.edge(m, fx.from(), fx.to(), fx.scale(), t,
                    actor instanceof net.minecraft.world.entity.LivingEntity e && e.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT);
            case SUMMON -> {
                Vec3 cell = fx.to().add(0, .052, 0);
                m.ring(cell, .91, .094, 4, Math.PI / 4, TAU, fade(CYAN, opacity));
                m.ring(cell, .68, .032, 4, Math.PI / 4, TAU, fade(WHITE, opacity));
                for (int i = 0; i < 8; i++) {
                    Vec3 d = radial(i * TAU / 8);
                    Vec3 base = cell.add(d.scale(.58));
                    double h = .36 + 1.92 * ease(q * 1.65);
                    m.ribbon(base, base.add(d.scale(.103)), base.add(d.scale(.103)).add(0,h,0),
                            base.add(0,h,0), fade(BLUE, opacity * .73), fade(CYAN,0));
                }
                crown(m, cell.add(0, 2.2 * ease(q * 2), 0), .37, q * 2, false, opacity);
            }
            case RUSH -> {
                if (actor == null || t < 7) return;
                var side = fx.to().cross(UP);
                var start = fx.from().add(0,.057,0);
                double front = at.subtract(fx.from()).dot(fx.to());
                for (int j = 1; j <= 5 && j * 2.3 <= front; j++) {
                    Vec3 point = start.add(fx.to().scale(j * 2.3));
                    for (int s = -1; s <= 1; s += 2)
                        m.rod(point, point.subtract(fx.to().scale(.47)).add(side.scale(s * .27)), .048,
                                fade(CYAN, .78 * opacity));
                }
            }
            case IMPACT -> impact(m, fx.from(), fx.to(), (int) fx.scale(), q, opacity);
            case SEAL, CARVE -> {
                boolean item = fx.kind() == IceFx.Kind.CARVE;
                double facing = actor == null ? 0 : -Math.toRadians(actor.getYRot());
                Vec3 center = item ? at.add(radial(facing).scale(.86)).add(0, .84, 0) : fx.to().add(0, .057, 0);
                double size = item ? .82 - .64 * ease(q) : .93;
                for (int i = 0; i < 8; i++) {
                    Vec3 dir = radial(TAU * i / 8 + (item ? t * .147 : Math.PI/8));
                    double rise = ease((q * 1.7 - i * .067));
                    var p = center.add(dir.scale(size * .76)).add(0, (item ? .22 : 1.13) * rise, 0);
                    m.crystal(p, UP.scale((item ? .118 : 1.22) * rise + .013),
                            (item ? .062 : .166) * rise, fade(i % 2 == 1 ? PALE : BLUE, item ? .93 : .53));
                }
            }
            case OATH, PACT -> {
                boolean cast = fx.kind() == IceFx.Kind.OATH;
                Vec3 other = target.add(0,.05,0);
                double height = cast ? 1.05 + ease(q) * 1.84 : 2.89 - .73 * ease(t / 11);
                Vec3 a = feet.add(0, height, 0), b = other.add(0, height, 0);
                double size = cast ? .42 * ease(q * 2) : .39;
                if (!m.nearEye(a)) crown(m, a, size, t * .113, true, cast ? 1 : opacity);
                if (!m.nearEye(b)) crown(m, b, size, -t * .113, false, cast ? 1 : opacity);
                double join = cast ? ease((q - .43) * 2) : 1;
                Vec3 mid = a.lerp(b, .5);
                double light = cast ? .67 : 1 - ease(q * 1.89);
                m.rod(a, a.lerp(mid, join), .048, fade(GOLD, light));
                m.rod(b, b.lerp(mid, join), .048, fade(CYAN, light));
                if (!cast) {
                    sparks(m, feet.add(0,1.44,0), q, .89, 9, GOLD);
                    sparks(m, other.add(0,1.44,0), q, .89, 9, CYAN);
                }
            }
            case BREAK, REVIVE -> {
                boolean revive = fx.kind() == IceFx.Kind.REVIVE;
                Vec3 base = fx.from().add(0, .081, 0);
                double radius = (revive ? 2.1 : 7) * ease(q * 1.54);
                int tint = fx.kind() == IceFx.Kind.BREAK ? PALE : GOLD;
                m.ring(base, radius, .123, 40, q, TAU, fade(tint, opacity));
                m.ring(base, radius * .92, .052, 40, q, TAU, fade(CYAN, opacity));
                sparks(m, base.add(0,1,0), q, 2.47, 18, CYAN);
                if (m.nearEye(base.add(0,1.48,0))) return;
                for (int i = 0; i < 10; i++) {
                    Vec3 p = base.add(radial(TAU * i / 10 + q).scale(.63));
                    Vec3 end = p.add(0, revive ? 5.17 : 2.27, 0);
                    m.ribbon(p, p.add(.13,0,.13), end.add(.13,0,.13), end, fade(tint,.82 * opacity), fade(PALE,0));
                }
            }
            case SHATTER, EXPIRE, FADE -> sparks(m, fx.from().add(0,1.17,0),
                    fx.kind() == IceFx.Kind.FADE ? 1 - q : q, 1.46, 13, PALE);
            case ECHO -> {
                Vec3 top = feet.add(0, 2.17, 0);
                m.ring(top,.394,.053,12,-q*4,TAU,fade(CYAN,opacity));
                m.rod(top,top.add(radial(-q * TAU).scale(.29)),.051,fade(WHITE,opacity));
            }
            case SHIELD, HEAL, TOTEM -> {
                if (m.nearEye(feet.add(0,1.44,0))) return;
                boolean ward = fx.kind() == IceFx.Kind.SHIELD;
                for (int i = 0; i < 3; i++) {
                    var point = feet.add(radial(t * .24 + i * TAU / 3).scale(.72 - .37 * q)).add(0, .27 + 1.62 * q, 0);
                    m.crystal(point, UP.scale(.27), .153, fade(ward ? CYAN : GOLD, opacity));
                }
                m.ring(feet.add(0,q * 1.18,0),.76,.054,12,q * 2,TAU,fade(WHITE,opacity));
            }
            case BITE -> {
                for (int i = 0; i < 6; i++) {
                    Vec3 p = feet.add(radial(i * TAU / 6 + .21).scale(.63 - q * .32));
                    m.crystal(p.add(0, .94 + (i % 2 == 1 ? -.18 : .18), 0), UP.scale(.382), .127, fade(DARK, opacity));
                    m.crystal(p.add(0,.91,0), UP.scale(.23), .062, fade(CYAN, opacity));
                }
            }
            case CANCEL -> {}
        }
    }

    static void mark(IceMesh m, Vec3 at, double height, double time) {
        double pulse = .5 + .5 * Math.sin(time * .23);
        Vec3 top = at.add(0,height + .56 + pulse * .11,0);
        m.ring(at.add(0,.071,0), .62 + .12 * pulse, .06, 16, time * .05, TAU, fade(CYAN,.8));
        m.box(top, .37,.104,.099, CYAN);
        m.box(top, .099,.104,.37, CYAN);
        m.box(top, .115,.37,.115, WHITE);
    }

    static void satellites(IceMesh m, Vec3 feet, int layers, double time) {
        for (int i = 0; i < Math.min(layers, 3); i++) {
            double phase = time * .037 + i * TAU / layers;
            Vec3 p = feet.add(radial(phase).scale(.58)).add(0, 1.02 + .09 * Math.sin(3 * phase), 0);
            m.crystal(p, UP.scale(.236), .12, fade(BLUE,.67));
            m.crystal(p.add(radial(phase).scale(.073)), UP.scale(.171), .066, PALE);
        }
    }

    static void crown(IceMesh m, Vec3 at, double size, double phase, boolean edge, double opacity) {
        int tint = edge ? GOLD : PALE;
        m.ring(at, size, size * .2, 8, phase, TAU, fade(tint, opacity));
        for (int i = 0; i < (edge ? 6 : 4); i++) {
            var dir = radial(phase + i * TAU / (edge ? 6 : 4));
            var base = at.add(dir.scale(size * .84));
            double h = size * (i % 2 == 0 ? .5 : .29);
            m.crystal(base.add(0, h * .62, 0), dir.scale(size * .133).add(0,h,0), size * .207,
                    fade(i % 2 == 1 ? tint : edge ? WHITE : BLUE, opacity));
        }
    }



    private static void impact(IceMesh m, Vec3 p, Vec3 forward, int move, double q, double opacity) {
        double r = .58 + 3.92 * ease(q * 1.6);
        Vec3 base = p.add(0,.07,0);
        if (move == 2 || move == 3) {
            m.ring(base.add(0, move == 2 ? .84 : 0, 0),r,.127,36,q,TAU,fade(PALE,opacity));
            if (move == 3) {
                for (int i = 0; i < 12; i++) {
                    Vec3 dir = radial(i * TAU / 12);
                    m.crystal(base.add(dir.scale(r * .82)), dir.scale(.38).add(0,.93,0), .222, fade(CYAN,opacity));
                }
            }
        } else {
            var side = forward.cross(UP);
            for (int i = 0; i < 8; i++) {
                Vec3 stem = base.add(forward.scale(.48 + i * .481));
                double h = (move == 0 ? 1 - i / 11.0 : .34 + i / 9.0) * opacity;
                Vec3 dir = move == 0 ? UP : side.scale(.44).add(0,1,0);
                m.crystal(stem, dir.scale(h), .112, fade(WHITE,opacity));
                m.crystal(stem.add(side.scale(.105)), dir.scale(h * .7), .153, fade(BLUE,opacity));
            }
        }
        sparks(m,base.add(0,.61,0),q,2.4,13,CYAN);
    }

    private static void sparks(IceMesh m, Vec3 center, double q, double distance, int count, int color) {
        for (int i = 0; i < count; i++) {
            Vec3 d = radial(i * 2.4);
            Vec3 pt = center.add(d.scale(distance * q * (.44 + (i * 7 % 11) * .056)))
                    .add(0,(2.06 + (i % 5) * .45) * q - 3.05 * q * q, 0);
            if (!m.nearEye(pt))
                m.crystal(pt, d.scale(.095).add(0, .162 - .23 * q, 0), .059, fade(i % 3 == 0 ? WHITE : color, 1 - q * q));
        }
    }
}
