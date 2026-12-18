package com.xxttcrystal.cube_tale_rescue_smoke;

import static com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade.Phase.*;
import static com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.PETALS;
import static com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.RECALL;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.dummy;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.move;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import com.xxttcrystal.cube_tale_magic_lib.effect.ControlImmunity;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellNetwork.ChainView;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellNetwork.StatePayload;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Real casts with controlled sweeps across two targets. No direct calls into damage or falloff code. */
final class KnifeReview {
    private final BiConsumer<Boolean, String> check;
    private volatile int age;
    private int highHits, picture;
    private Mob front, rear;
    private WhiteBlade seeking, returning;

    KnifeReview(BiConsumer<Boolean, String> check) { this.check = check; }

    private void verify(boolean value, String label) { check.accept(value, label); }

    private void cast(ServerPlayer p, Holder<SpellChain> chain) {
        var result = SpellCaster.castChain(p, chain, CastSource.PLAYER);
        verify(result.succeeded(), chain.value().id().getPath() + " @" + age
                + (result.succeeded() ? "" : " " + result.failure()));
    }

    private static List<WhiteBlade> blades(ServerPlayer p, WhiteBlade.Phase phase) {
        return p.level().getEntitiesOfClass(WhiteBlade.class, p.getBoundingBox().inflate(48),
                b -> !b.isRemoved() && b.phase() == phase && b.getOwner() == p);
    }

    private void sweep(WhiteBlade blade, Mob target, double expected, String label) {
        double health = Vitality.getLogicalHealth(target) + target.getAbsorptionAmount();
        // Both hitboxes intersect a single step. Suspended knives compute their own 55-degree velocity.
        if (blade.phase() == SUSPEND) {
            // ServerLevel normally increments this before calling tick, including on launch tick six.
            blade.tickCount++;
            blade.setPos(target.position().add(0, 1.3, -.66));
        } else {
            blade.setPos(target.position().add(0, .7, -.7));
            blade.setDeltaMovement(new Vec3(0, 0, 2.5));
        }
        blade.tick();
        double loss = health - Vitality.getLogicalHealth(target) - target.getAbsorptionAmount();
        verify(blade.isRemoved() && Math.abs(loss - expected) < .0002,
                label + " consumed=" + blade.isRemoved() + " damage=" + loss + " expected=" + expected);
    }

    private int stun() {
        var status = front.getEffect(ContentEffects.STUN);
        return status == null ? 0 : status.getDuration();
    }

    private void low(ServerPlayer p) {
        var knives = blades(p, SUSPEND);
        verify(knives.size() == 20 && knives.stream().allMatch(k -> k.tickCount == 5)
                && front.isBlocking(), "20 low blades suspended for five ticks and shield ready");
        sweep(knives.get(0), front, 0, "shield");
        front.stopUsingItem();
        front.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(1);
        sweep(knives.get(1), front, 0, "dodge");
        front.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(0);
        verify(stun() == 0, "no stun on shield or dodge");
        front.setAbsorptionAmount(8);
        float health = front.getHealth();
        sweep(knives.get(2), front, 6.6, "low first after shield and dodge");
        verify(stun() == 10 && front.getHealth() == health, "10 ticks on absorption only");
        front.setAbsorptionAmount(0);
        front.removeEffect(ContentEffects.STUN);
        front.getAttribute(ModAttributes.get("effect_resistance")).setBaseValue(.5);
        sweep(knives.get(3), front, 6.6 * .96, "low second after absorption");
        verify(stun() == 5, "half resistance gives five ticks");
        front.removeEffect(ContentEffects.STUN);
        front.getAttribute(ModAttributes.get("effect_resistance")).setBaseValue(0);
        ControlImmunity.grant(front, 30);
        for (int i = 2; i < 15; i++)
            sweep(knives.get(2 + i), front, 6.6 * Math.max(.50, 1 - i * .04), "low #" + (i + 1));
        verify(stun() == 0 && rear.getHealth() == 500, "immunity prevents stun and rear untouched");
        rear.setPos(rear.position().add(3, 0, 0));
        sweep(knives.get(17), rear, 6.6, "other target starts at full damage");
        verify(rear.hasEffect(ContentEffects.STUN), "other target stunned");
        rear.removeEffect(ContentEffects.STUN);
        rear.getAttribute(ModAttributes.get("critical_health")).setBaseValue(20);
        rear.setHealth(0);
        sweep(knives.get(18), rear, 6.6 * .96, "critical reserve only");
        verify(Vitality.isCritical(rear) && rear.hasEffect(ContentEffects.STUN), "stun on critical reserve");
        sweep(knives.get(19), rear, 6.6 * .92, "critical reserve advances falloff");
        rear.setHealth(500);
    }

    private void recall(ServerPlayer p) {
        var survivors = blades(p, STUCK);
        verify(survivors.size() >= 17, "missed knives available " + survivors.size());
        cast(p, RECALL);
        var knives = blades(p, RETURN);
        verify(knives.size() == survivors.size(), "only surviving knives recalled " + knives.size());
        for (int i = 0; i < 14; i++)
            sweep(knives.get(i), front, 2.2 * Math.max(.4, 1 - i * .05), "return #" + (i + 1));
        verify(stun() == 0 && rear.getHealth() == 500, "return neither stuns nor pierces");
        // Move the owner away so crossing the frozen point really enters the steering branch.
        var origin = p.getBoundingBox().getCenter();
        move(p, 0, -5, 0, 20);
        for (int i = 14; i <= 15; i++) {
            var b = knives.get(i);
            b.setPos(origin.add(0, 0, -.2));
            b.setDeltaMovement(new Vec3(0, 0, .8));
            b.tick();
            verify(b.phase() == SEEK && !b.isRemoved(), "crossed fixed point " + i);
        }
        sweep(knives.get(14), front, .88, "steering uses same target counter");
        seeking = knives.get(15);
        returning = knives.get(16);
        verify(rear.getHealth() == 500, "steering stops at first target");
    }

    private void timingPacket(ServerPlayer p) {
        var ready = new ChainView(RECALL.getId(), 1, 1, 140, false, false, 0);
        var locked = new ChainView(PETALS.getId(), 1, 3, 100, false, false, 4);
        var packet = new StatePayload(List.of(), Optional.of(ready), List.of(), List.of(), Optional.of(locked));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), p.registryAccess());
        try {
            StatePayload.CODEC.encode(buffer, packet);
            verify(StatePayload.CODEC.decode(buffer).equals(packet) && !buffer.isReadable(), "two windows codec");
        } finally { buffer.release(); }
        var step = new SpellChain.Node(RECALL.get().head().spell(), SpellChain.Advance.MANUAL, 140, 20, SpellChain.END);
        verify(ready.earliest(200, step) == 200, "refresh does not lock a ready step again");
        step = new SpellChain.Node(PETALS.get().head().spell(), SpellChain.Advance.MANUAL, 100, 20, SpellChain.END);
        verify(locked.earliest(200, step) == 204, "unexpired minimum retained");
    }

    void tick(ServerPlayer p) {
        age++;
        switch (age) {
            case 1 -> {
                timingPacket(p);
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
                p.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
                Mana.setWithOverflow(p, 500);
                SpellCaster.refresh(p, CharacterSkills.available(p));
                move(p, 0, 0, 0, 32);
                front = dummy(p, 10, 5);
                rear = dummy(p, 10, 5.74);
                front.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(10);
                verify(!SpellCaster.refreshManualWindow(p, PETALS), "no unopened window");
                cast(p, RECALL);
            }
            case 9, 11, 13 -> {
                for (var blade : blades(p, STORM)) {
                    int index = highHits++;
                    sweep(blade, front, 4.4 * Math.max(.5, 1 - index * .04), "high #" + (index + 1));
                }
            }
            case 35 -> {
                verify(highHits == 15 && stun() == 0 && rear.getHealth() == 500, "three high waves stop at front");
                Mana.set(p, 0);
                verify(!SpellCaster.castChain(p, PETALS, CastSource.PLAYER).succeeded(), "failed interleave");
                verify(SpellCaster.chainStatus(p).orElseThrow().remainingTicks() == 106, "failure does not refresh");
                Mana.set(p, 435);
            }
            case 61 -> {
                verify(SpellCaster.chainStatus(p).orElseThrow().remainingTicks() == 80, "three seconds elapsed");
                cast(p, PETALS);
            }
            case 81 -> {
                var shots = blades(p, PETAL);
                verify(shots.size() == 5, "five petals released");
                if (!shots.isEmpty()) sweep(shots.getFirst(), front, 3.3, "petal");
                verify(rear.getHealth() == 500 && stun() == 0, "petal stops at front without stun");
            }
            case 101 -> cast(p, PETALS);
            case 155 -> {
                recall(p);
                verify(SpellCaster.chainStatus(p).filter(s -> s.chain().is(PETALS.getKey())
                        && s.segments() == 2 && s.remainingTicks() == 100).isPresent(), "recall refills petals");
                verify(!SpellCaster.refreshManualWindow(p, RECALL) && SpellCaster.chainCooldown(p, RECALL) > 0,
                        "completed recall stays closed");
            }
            case 220 -> {
                cast(p, PETALS);
                verify(Math.abs(Mana.get(p) - 315) < .001, "only two heads paid");
                verify(SpellCaster.chainCooldown(p, RECALL) > 0, "petals cannot restart completed recall");
            }
            case 221 -> {
                SpellCaster.clearCooldowns(p);
                move(p, 0, 0, 0, 18);
                front.setItemInHand(InteractionHand.OFF_HAND, Items.SHIELD.getDefaultInstance());
                front.startUsingItem(InteractionHand.OFF_HAND);
            }
            case 230 -> {
                p.setShiftKeyDown(true);
                cast(p, RECALL);
                p.setShiftKeyDown(false);
            }
            case 235 -> low(p);
            case 250, 265, 312 -> cast(p, PETALS);
            case 255 -> verify(seeking != null && !seeking.isRemoved(), "still steering at tick 100");
            case 256 -> verify(seeking != null && seeking.isRemoved(), "steering expires before tick 101");
            case 313 -> {
                verify(SpellCaster.chainStatus(p).filter(s -> s.chain().is(RECALL.getKey())
                        && s.segments() == 1 && s.remainingTicks() == 139).isPresent(), "sixth petals refreshed recall");
                verify(!SpellCaster.refreshManualWindow(p, PETALS) && SpellCaster.chainCooldown(p, PETALS) > 0,
                        "sixth closes petals");
            }
            case 354 -> verify(returning != null && !returning.isRemoved(), "still returning at 199");
            case 355 -> verify(returning != null && returning.isRemoved(), "whole return capped at 200");
            case 410 -> {
                cast(p, RECALL);
                verify(SpellCaster.chainStatus(p).isEmpty() && SpellCaster.chainCooldown(p, PETALS) > 0,
                        "recall after penultimate deadline, no reopened petals");
            }
            case 420 -> {
                SpellCaster.clearCooldowns(p);
                cast(p, PETALS);
            }
            case 522 -> {
                verify(!SpellCaster.refreshManualWindow(p, PETALS), "expired window stays closed");
                cast(p, RECALL);
                verify(SpellCaster.chainCooldown(p, PETALS) > 0, "timeout cooldown preserved");
            }
        }
        // Keep one blade away from the caster and another short of its waypoint for the full deadlines.
        if (age >= 155 && age < 355) {
            var away = p.position().add(-9, 4, 4);
            if (seeking != null && !seeking.isRemoved()) seeking.setPos(away);
            if (returning != null && !returning.isRemoved()) {
                returning.setPos(away);
                returning.setDeltaMovement(new Vec3(.1, 0, 0));
            }
        }
    }

    private void window(Holder<SpellChain> chain, int next, int remaining) {
        var id = chain.value().id();
        var view = ClientSpellState.chainFor(id).filter(v -> v.id().equals(id));
        int stage = view.map(v -> v.segments() + 1).orElse(0);
        long left = view.map(v -> v.remaining() + ClientSpellState.chainReceivedAt()
                - net.minecraft.client.Minecraft.getInstance().level.getGameTime()).orElse(0L);
        verify(stage == next && Math.abs(remaining - left) <= 6,
                id.getPath() + " next=" + stage + " client=" + left + " expected=" + remaining);
    }

    String capture() {
        int now = age;
        if (picture == 0 && now >= 49) {
            window(RECALL, 2, 141 - now);
            picture++;
            return "knife-01-before";
        }
        if (picture == 1 && now >= 69) {
            window(RECALL, 2, 201 - now);
            window(PETALS, 2, 161 - now);
            picture++;
            return "knife-02-refresh";
        }
        if (picture == 2 && now >= 166) {
            window(RECALL, 0, 0);
            window(PETALS, 3, 255 - now);
            picture++;
            return "knife-03-recall";
        }
        if (picture == 3 && now >= 242) {
            window(RECALL, 2, 370 - now);
            window(PETALS, 4, 330 - now);
            picture++;
            return "knife-04-reverse";
        }
        if (picture == 4 && now >= 323) {
            window(RECALL, 2, 452 - now);
            window(PETALS, 0, 0);
            picture++;
            return "knife-05-sixth";
        }
        return null;
    }

    boolean done() { return age > 530; }
}
