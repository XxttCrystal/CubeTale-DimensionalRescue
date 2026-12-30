package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao.*;

/** One transient ensemble per player. No global target state and no copyable server entity for the echo. */
final class Performance {
    private record Replay(long due, MusicNote.Pattern pattern, Vec3 direction, UUID lock, double damage, double healing) {}
    private record Pair(long light, long dark, long ready) {}
    private final ArrayDeque<Replay> delayed = new ArrayDeque<>();
    private final Set<MusicNote> notes = new HashSet<>();
    private final Map<UUID, Pair> hits = new HashMap<>();
    private long lastChordSound = Long.MIN_VALUE;
    private long nextEchoCue;

    static Vec3 behind(Player p) {
        return p.position().add(0, p.getBbHeight() * .86, 0).subtract(IceCombat.facing(p).scale(1.1));
    }

    void play(ServerPlayer p, MusicNote.Pattern pattern, Vec3 direction, LivingEntity lock, double damage, double healing) {
        var shot = new Replay(now(p) + 8, pattern, direction, lock == null ? null : lock.getUUID(), damage, healing);
        launch(p, shot, false);
        if (echoTicks(p) > 0) delayed.addLast(shot);
    }

    private void launch(ServerPlayer p, Replay shot, boolean echo) {
        var from = echo ? behind(p) : p.getEyePosition().add(0, -.15, 0);
        var note = new MusicNote(p, from, shot.pattern, shot.direction, shot.lock, shot.damage, shot.healing, echo);
        if (p.serverLevel().addFreshEntity(note)) notes.add(note);
    }

    void track(ServerPlayer p) {
        var targets = nearby(p, 10).stream().filter(t -> TargetSelector.canLock(p, t)).toList();
        var sorted = new ArrayList<LivingEntity>(10);
        targets.stream().filter(t -> IceCombat.enemy(p, t))
                .sorted(Comparator.comparingDouble(p::distanceToSqr)).limit(8).forEach(sorted::add);
        targets.stream().filter(t -> IceCombat.ally(p, t))
                .sorted(Comparator.comparingDouble(t -> Vitality.getLogicalHealth(t) / Math.max(1, t.getMaxHealth())))
                .limit(2).forEach(sorted::add);
        for (int i = 0; i < sorted.size(); i++) {
            var target = sorted.get(i);
            double angle = 2 * Math.PI * i / sorted.size();
            Vec3 ray = target.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize()
                    .add(.38 * Math.sin(angle), .65, .38 * Math.cos(angle)).normalize();
            play(p, MusicNote.Pattern.SEEK, ray, target, 10, 4);
        }
    }

    void echo(ServerPlayer p, long until) {
        p.setData(ECHO, until);
        nextEchoCue = 0;
        ScoreCue.cast(p, ScoreCue.Kind.ECHO);
        ScoreSound.play(p, "ascend", .54f, .88f);
    }

    void hit(ServerPlayer p, LivingEntity target, boolean dark, boolean ally) {
        if (echoTicks(p) == 0 || !target.isAlive()) return;
        long tick = now(p);
        Pair old = hits.getOrDefault(target.getUUID(), new Pair(-100, -100, 0));
        boolean matched = tick >= old.ready && tick - (dark ? old.light : old.dark) <= 20;
        hits.put(target.getUUID(), new Pair(dark ? old.light : tick, dark ? tick : old.dark, matched ? tick + 40 : old.ready));
        if (!matched) return;
        if (ally) ScoreEffects.boon(p, target, false, dark);
        else ScoreEffects.chord(p, target);
        ScoreCue.at(p, ScoreCue.Kind.CHORD, target.getBoundingBox().getCenter(), dark, 0);
        if (lastChordSound != tick) {
            ScoreSound.play(p, "chord", .53f, 1);
            lastChordSound = tick;
        }
        if (left(p, REFUND) == 0) {
            p.setData(REFUND, tick + 20);
            adjust(p, 50);
        }
    }

    void start(ServerPlayer p) {
        p.setData(USES, uses(p) + 1);
        p.setData(BATTLE, now(p) + 300);
        p.setData(FINALE, now(p) + 1200);
        ScoreCue.cast(p, ScoreCue.Kind.FINALE);
        ScoreSound.play(p, "chord", .7f, 1);
    }

    void release(ServerPlayer p) {
        p.removeData(FINALE);
        p.setData(BURST, now(p) + 200);
        p.removeData(SHOT);
        adjust(p, 0);
        SpellCaster.refresh(p, List.of(LanmaoSkills.CREATE.get(), LanmaoSkills.GATHER.get(), LanmaoSkills.ASCENT.get()));
        echo(p, at(p, BURST));
        ScoreCue.cast(p, ScoreCue.Kind.BURST);
    }

    private static List<LivingEntity> nearby(ServerPlayer p, double distance) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(distance),
                t -> t != p && t.isAlive() && !t.isSpectator() && t.distanceToSqr(p) <= distance * distance);
    }

    private void perform(ServerPlayer p, boolean duet) {
        boolean dark = dark(p);
        for (var t : nearby(p, 16)) {
            if ((!dark || duet) && IceCombat.ally(p, t)) ScoreEffects.boon(p, t, true, false);
            else if ((dark || duet) && IceCombat.enemy(p, t)) ScoreEffects.nocturne(p, t);
        }
        ScoreCue.at(p, ScoreCue.Kind.PULSE, p.position(), dark, duet ? 2 : 1);
        ScoreSound.play(p, duet ? "chord" : dark ? "descend" : "ascend", .48f, 1);
    }

    private void finish(ServerPlayer p) {
        for (var note : notes) {
            if (note.isRemoved() || note.level() != p.level()) continue;
            ScoreCue.at(p, ScoreCue.Kind.RETURN, note.position(), note.dark(), 0);
            note.discard();
        }
        notes.clear();
        delayed.clear();
        for (var t : nearby(p, 16)) {
            if (IceCombat.enemy(p, t)) {
                ScoreEffects.strike(p, t, false, 40);
                ScoreEffects.strike(p, t, true, 40);
            } else if (IceCombat.ally(p, t)) {
                ScoreEffects.heal(p, t, 20, dark(p));
                ScoreEffects.concert(p, t, 3, 600);
            }
        }
        ScoreCue.cast(p, ScoreCue.Kind.END);
        ScoreSound.play(p, "chord", .84f, .75f);
        p.removeData(BURST);
        p.removeData(ECHO);
        p.setData(REST, now(p) + 200);
        adjust(p, 0);
    }

    void tick(ServerPlayer p) {
        long tick = now(p);
        notes.removeIf(MusicNote::isRemoved);
        boolean playing = echoTicks(p) > 0 && active(p);
        if (!playing) hits.clear();
        // A phrase started before ordinary Polyphony expires is still owed its eight-tick answer.
        // The final recall, by contrast, collects the entire ensemble and closes the queue.
        if (playing || !delayed.isEmpty() && active(p) && at(p, BURST) == 0) {
            if (playing && nextEchoCue <= tick) {
                ScoreCue.at(p, ScoreCue.Kind.FOLLOW, behind(p), !dark(p), echoTicks(p));
                nextEchoCue = tick + 10;
            }
            boolean sounded = false;
            while (!delayed.isEmpty() && delayed.getFirst().due <= tick) {
                Replay copy = delayed.removeFirst();
                launch(p, copy, true);
                if (!sounded) {
                    ScoreSound.play(p, dark(p) ? "light" : "dark", .30f, 1);
                    sounded = true;
                }
            }
            hits.values().removeIf(pair -> tick >= pair.ready && tick - Math.max(pair.dark, pair.light) > 20);
        } else {
            delayed.clear();
        }
        long burstEnd = at(p, BURST), normalEnd = at(p, FINALE);
        boolean releasing = burstEnd > 0;
        long end = releasing ? burstEnd : normalEnd;
        if (end == 0) return;
        long remaining = end - tick;
        int interval = releasing ? 40 : 100;
        if (remaining >= 0 && remaining < (releasing ? 200 : 1200) && remaining % interval == 0 && active(p))
            perform(p, at(p, ECHO) >= tick && at(p, ECHO) > 0);
        if (remaining > 0) return;
        if (!releasing) p.removeData(FINALE);
        else if (remaining == 0 && active(p)) finish(p);
        else {
            // No delayed detonation on relog, death or dimension transfer.
            p.removeData(BURST);
            p.removeData(ECHO);
            p.setData(REST, end + 200);
            adjust(p, -1000);
        }
    }

    void clear(ServerPlayer p) {
        for (var note : notes) if (!note.isRemoved()) note.discard();
        delayed.clear();
        hits.clear();
        notes.clear();
    }
}
