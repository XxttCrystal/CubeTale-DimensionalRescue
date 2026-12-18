package com.xxttcrystal.cube_tale_rescue_smoke;

import static com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.dummy;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.move;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.EmpressBow;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.*;
import com.xxttcrystal.cube_tale_magic_lib.api.combat.OffensiveSnapshot;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageSettlement;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import team.creative.playerrevive.PlayerRevive;
import team.creative.playerrevive.packet.GiveUpPacket;
import team.creative.playerrevive.server.PlayerReviveServer;

/** Mechanical contract checks in one flat world. No tuning or DPS targets. */
final class WhiteChecks {
    private final BiConsumer<Boolean, String> check;
    private final Map<Integer, Integer> volleys = new TreeMap<>();
    private final List<WhiteBlade> weapons = new ArrayList<>();
    private final List<Mob> targets = new ArrayList<>();
    private final Set<UUID> arrowHits = new HashSet<>();
    private final List<Double> bonus = new ArrayList<>();
    private final Set<UUID> blockedSwords = new HashSet<>();
    private final Set<UUID> shieldBonuses = new HashSet<>();
    private int shieldLeaks, dodgeBegin, dodgeHealthHits, dodgeBonuses;
    private final List<Float> swordAmounts = new ArrayList<>();
    private final List<Float> arrowAmounts = new ArrayList<>();
    private boolean singleBonus = true;
    private double beforeSeal;
    private int swords, stray, arrows, landed, launches;
    private WhiteBlade arrow;
    private Mob first, second, focus, grazing, outside;
    private IceActiveSmoke.Peer other, withoutTotem;
    private Boolean revive;
    private Vec3 fixed;
    private long start;
    private int returned;
    private boolean fullArrow;
    volatile int age = -1;
    volatile boolean done;

    WhiteChecks(BiConsumer<Boolean,String> check) { this.check = check; }
    private void verify(boolean condition, String label) { check.accept(condition, label); }
    private void close(double result, double expected, String label) {
        verify(Math.abs(result - expected) < .0002, label + " " + result + " expected " + expected);
    }

    private void role(ServerPlayer p, net.minecraft.resources.ResourceLocation id) {
        try { CharacterSelection.setCharacter(p, id, true); }
        catch (Exception ex) { throw new AssertionError(ex); }
    }

    private static double value(ServerPlayer p, String id) { return ModAttributes.value(p, id); }

    private void multipliers(ServerPlayer p) {
        var damage = ModAttributes.get("projectile_damage_bonus");
        var crit = ModAttributes.get("crit_damage_multiplier");
        var shooter = dummy(p,20,20);
        var target = dummy(p,22,20);
        try {
            close(shooter.getAttributeValue(crit),1.5,"default critical multiplier");
            shooter.getAttribute(damage).setBaseValue(1.25);
            shooter.getAttribute(ModAttributes.get("crit_chance")).setBaseValue(1);
            var shot = new net.minecraft.world.entity.projectile.Arrow(p.serverLevel(), shooter, new ItemStack(Items.ARROW), null);
            var launch = com.xxttcrystal.cube_tale_magic_lib.api.combat.ProjectileCombat.capture(shot);
            shooter.getAttribute(damage).setBaseValue(3);
            target.hurt(p.damageSources().arrow(shot, shooter), 8);
            close(500-target.getHealth(),15,"8 x launch 1.25 x critical 1.5");
            var legacy = launch.save();
            legacy.remove("ProjectileMultiplier");
            legacy.getCompound("Attributes").putDouble("projectile_damage_bonus", .25);
            var migrated = OffensiveSnapshot.load(legacy);
            close(OffensiveSnapshot.load(migrated.save()).value("projectile_damage_bonus"),1.25,"upgrade snapshot once");
            shooter.getAttribute(damage).setBaseValue(0);
            shooter.getAttribute(crit).setBaseValue(1);
            var data = shooter.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            var restored = net.minecraft.world.entity.EntityType.COW.create(p.serverLevel());
            restored.load(data.copy());
            close(restored.getAttributeValue(damage),0,"preserve explicit zero multiplier");
            close(restored.getAttributeValue(crit),1,"preserve explicit critical multiplier");
            data.remove("CubeMagicMultiplierDefaults");
            restored.load(data);
            close(restored.getAttributeValue(damage),1,"upgrade old projectile default");
            close(restored.getAttributeValue(crit),1.5,"upgrade old critical default");
        } finally {
            target.discard();
            shooter.discard();
        }
    }

    void starter(ServerPlayer p) {
        multipliers(p);
        verify(CharacterSkills.available(p).equals(ORDER.stream().map(Holder::value).toList()), "5 fixed class slots in order");
        verify(ORDER.stream().allMatch(skill -> skill.get().properties().primaryElementKey().isEmpty()), "no main element");
        close(Mana.max(p), 100, "unmodified maximum mana");
        close(value(p,"projectile_damage_bonus") + value(p,"projectile_velocity_multiplier")
                + value(p,"dodge_chance") - 1, 1.1, "base power");
        close(value(p,"crit_damage_multiplier"), 1.6, "white critical damage with passive");
        close(value(p,"projectile_damage_bonus"), 1, "default projectile multiplier");
        close(value(p,"charge_speed"), 1.2, "base charge speed");
        verify(!SpellCaster.castChain(p, PETALS, CastSource.PLAYER).succeeded(), "100 mana cannot start petals");
        int index = p.getInventory().findSlotMatchingItem(RescueItems.EMPRESS_STYX.toStack());
        verify(index >= 0, "starter bow granted");
        if (index != 0) {
            var previous = p.getInventory().getItem(0);
            p.getInventory().setItem(0, p.getInventory().getItem(index));
            p.getInventory().setItem(index, previous);
        }
        p.getInventory().selected = 0;
        verify(p.getMainHandItem().getMaxDamage() == 384 && p.getMainHandItem().getItem() instanceof EmpressBow,
                "standalone Styx with vanilla durability");
        p.getInventory().add(new ItemStack(Items.ARROW, 16));
        move(p, 0, 0, 0, 12);
        p.serverLevel().setDayTime(1000);
        revive = PlayerRevive.CONFIG.bleedInSingleplayer;
        PlayerRevive.CONFIG.bleedInSingleplayer = true;
    }

    private void ready(ServerPlayer p) {
        for (var chain : List.of(RECALL, PETALS))
            com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline.cancelCharacterChain(p,chain,CastEndReason.INTERRUPTED_CONDITION);
        SpellCaster.refresh(p, CharacterSkills.available(p));
        Mana.set(p, Mana.max(p));
    }

    private void cast(ServerPlayer p, Holder<Spell> skill) {
        var result = SpellCaster.cast(p, skill, CastSource.PLAYER);
        verify(result.succeeded(), skill.value().id().getPath() + " @" + age + " " + result.failure());
    }

    private void chain(ServerPlayer p, Holder<SpellChain> skill) {
        var result = SpellCaster.castChain(p, skill, CastSource.PLAYER);
        verify(result.succeeded(), skill.value().id().getPath() + " @" + age + " " + result.failure());
    }

    private Mob cow(ServerPlayer p, double x, double z) {
        var m = dummy(p, x, z);
        targets.add(m);
        return m;
    }

    private void clear() {
        targets.forEach(Mob::discard);
        targets.clear();
        weapons.forEach(WhiteBlade::discard);
        weapons.clear();
    }

    private long count(WhiteBlade.Phase phase) {
        return weapons.stream().filter(w -> !w.isRemoved() && w.phase() == phase).count();
    }

    void spawn(WhiteBlade b) {
        weapons.add(b);
        switch (b.phase()) {
            case ARROW -> { arrow = b; arrows++; }
            case STORM -> volleys.merge((int)(b.level().getGameTime()-start), 1, Integer::sum);
            case SWORD -> {
                swords++;
                Vec3 direct = focus.getBoundingBox().getCenter().subtract(b.position()).normalize();
                if (b.getDeltaMovement().normalize().dot(direct) < 1 - 1e-10) stray++;
            }
            case HOVER -> launches++;
            default -> {}
        }
    }

    void castHit(SpellDamage.InvulnerabilityEvent e) {
        if (!(e.source().getDirectEntity() instanceof WhiteBlade blade)) return;
        singleBonus &= OffensiveSnapshot.fromSource(e.source()).value("projectile_damage_bonus") == 1;
        if (blade.phase() == WhiteBlade.Phase.SWORD && e.target() == focus) {
            swordAmounts.add(e.amount());
            if (age >= 510 && age < 525 && focus.isDamageSourceBlocked(e.source()))
                blockedSwords.add(blade.getUUID());
        }
        if (blade.phase() == WhiteBlade.Phase.ARROW && age >= 309 && age < 321) arrowAmounts.add(e.amount());
    }

    void hit(LivingDamageEvent.Post e) {
        if (!(e.getSource().getDirectEntity() instanceof WhiteBlade b)) return;
        double amount = DamageSettlement.of(e).total();
        if (amount <= 0) return;
        if (e.getSource().is(ModDamageTypes.TRUE)) {
            bonus.add(amount);
            if (blockedSwords.contains(b.getUUID())) shieldBonuses.add(b.getUUID());
        }
        else switch (b.phase()) {
            case ARROW -> { arrowHits.add(e.getEntity().getUUID()); fullArrow = WhiteBlade.piercesGuard(e.getSource()); }
            case SWORD -> {
                landed++;
                if (blockedSwords.contains(b.getUUID())) shieldLeaks++;
            }
            case RETURN, SEEK -> returned++;
            default -> {}
        }
    }

    private void plane(ServerPlayer p, int z, int left, int right, boolean solid) {
        for (int x = left; x <= right; x++) for (int y = -60; y <= -57; y++)
            p.serverLevel().setBlockAndUpdate(new BlockPos(x,y,z), (solid ? Blocks.STONE : Blocks.AIR).defaultBlockState());
    }

    private void ceiling(ServerPlayer p, boolean solid) {
        plane(p, -1, -2, 2, solid);
        for (int x = -2; x <= 2; x++) for (int z = -3; z <= 1; z++)
            p.serverLevel().setBlockAndUpdate(new BlockPos(x,-57,z), (solid ? Blocks.STONE : Blocks.AIR).defaultBlockState());
    }

    private void revive(ServerPlayer p) {
        p.invulnerableTime = 0;
        p.setAbsorptionAmount(0);
        p.hurt(p.damageSources().generic(), 1000);
        verify(PlayerRescue.downed(p) && !p.hasEffect(Echo.LAST_STAND), "lethal hit downs first " + p.getScoreboardName());
        new GiveUpPacket().executeServer(p);
        verify(p.isAlive() && !PlayerRescue.downed(p) && p.hasEffect(Echo.LAST_STAND), "real GiveUp packet activates passive");
        close(p.getHealth(), p.getMaxHealth() * .8, "last stand restores 80 percent");
    }

    void roll(ServerPlayer p) {
        var fx = new net.combat_roll.client.RollEffect.Visuals("combat_roll:roll",
                net.combat_roll.client.RollEffect.Particles.PUFF);
        net.combat_roll.network.ServerNetwork.handleRollPublish(
                new net.combat_roll.network.Packets.RollPublish(p.getId(),fx,new Vec3(0,0,.6)),p.server,p);
    }

    void tick(ServerPlayer p) {
        if (age < 0) start = p.level().getGameTime();
        age = (int)(p.level().getGameTime() - start);
        // The in-memory test connection has no network tick to drive the player's normal effect and spawn timers.
        if (other != null && other.player().isAlive()) other.player().doTick();
        if (withoutTotem != null && withoutTotem.player().isAlive()) withoutTotem.player().doTick();
        switch (age) {
            case 0 -> {
                close(value(p,"projectile_damage_bonus"), 1.5, "trace projectile bonus");
                close(value(p,"projectile_velocity_multiplier"), 1.5, "trace speed");
                close(value(p,"crit_chance"), ModAttributes.get("crit_chance").value().getDefaultValue() + .55, "trace critical chance");
                close(value(p,"armor_penetration"), 4, "major flat penetration");
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
                ready(p);
                move(p, 0, 0, 0, 12);
            }
            case 33 -> verify(p.isUsingItem(), "vanilla bow draws");
            case 53 -> {
                verify(p.getMainHandItem().getDamageValue() == 1, "vanilla durability spent");
                verify(p.level().getEntitiesOfClass(AbstractArrow.class,p.getBoundingBox().inflate(40))
                        .stream().anyMatch(EmpressBow::isStyxArrow), "server marks shots");
            }
            case 55 -> move(p, 0, 0, 0, 33);
            case 60 -> {
                ready(p);
                chain(p, RECALL);
                close(Mana.get(p), 435, "storm upfront payment");
                close(value(p,"charge_speed"), 1.7, "pierce stacks additively");
                verify(!p.hasEffect(Echo.SPEED) && p.hasEffect(Echo.FALL), "standing jump not a roll");
            }
            case 69,70,71,73,74,75 -> verify(Math.abs(p.getY()+56)<.7,"suspension " + age + " " + p.position());
            case 72 -> {
                verify(Math.abs(p.getY()+56) < .65 && Math.abs(p.getZ()+1.5) < .85,
                        "back 2 up 4 hover " + p.position());
            }
            case 81 -> {
                verify(volleys.equals(Map.of(68,5,70,5,72,5,74,5,76,5)), "five timed waves " + volleys);
                verify(count(WhiteBlade.Phase.STUCK) >= 15, "grounded knives " + count(WhiteBlade.Phase.STUCK));
            }
            case 83 -> {
                chain(p, PETALS);
                verify(count(WhiteBlade.Phase.HOVER) == 5, "petals coexist with tempest");
            }
            case 86 -> {
                chain(p, RECALL);
                verify(count(WhiteBlade.Phase.RETURN) == 30, "all 30 existing knives recalled before auto-fire");
                close(weapons.getFirst().getDeltaMovement().length(),1.2,"scaled recall launch");
                verify(SpellCaster.chainCooldown(p, RECALL) > 0, "completed chain cooldown");
                fixed = p.getBoundingBox().getCenter();
                move(p, 5, 0, 0, 8);
            }
            case 90 -> verify(weapons.stream().anyMatch(b -> b.phase() == WhiteBlade.Phase.RETURN &&
                    b.getDeltaMovement().normalize().dot(fixed.subtract(b.position()).normalize()) > .999), "recall aims at frozen origin");
            case 102 -> verify(weapons.stream().anyMatch(b -> b.phase() == WhiteBlade.Phase.SEEK), "curved pursuit after crossing");
            case 114 -> {
                clear();
                move(p,0,0,0,10);
                ready(p);
            }
            case 121 -> {
                p.setShiftKeyDown(true);
                chain(p, RECALL);
                p.setShiftKeyDown(false);
                verify(count(WhiteBlade.Phase.SUSPEND) == 20, "low formation 4 by 5");
            }
            case 128 -> {
                var b = weapons.getFirst();
                close(b.getXRot(),-55,"55 degree plunge");
                verify(count(WhiteBlade.Phase.STUCK) == 20, "low blades embed");
            }
            case 134 -> chain(p, RECALL);
            case 144 -> {
                clear();
                move(p,0,0,0,7);
                ready(p);
                cast(p,NIGHT);
                close(value(p,"dodge_chance"),1,"flat +1 dodge capped by base attribute");
                first = cow(p,0,6);
                Mana.set(p, 35);
                float before = p.getHealth();
                for (int i = 0; i < 2; i++) {
                    p.invulnerableTime = 0;
                    p.hurt(p.damageSources().mobAttack(first),2);
                }
                close(Mana.get(p),75,"two dodged attacks refund without delay");
                close(p.getHealth(),before,"dodge prevents health loss");
            }
            case 154 -> {
                ready(p);
                chain(p,PETALS);
                verify(!p.hasEffect(Echo.DUSK) && p.hasEffect(Echo.VEIL), "triggering spell preserves veil");
                close(value(p,"dodge_chance"),.1,"dusk removed before new snapshot");
                verify(WhitePassives.hidden(first,p), "veil hides owner from enemy");
            }
            case 161 -> {
                chain(p,PETALS);
                verify(!p.hasEffect(Echo.VEIL) && count(WhiteBlade.Phase.HOVER) == 5
                        && count(WhiteBlade.Phase.PETAL) == 5, "next cast reveals and releases prior volley");
            }
            case 165,169,173,177 -> chain(p,PETALS);
            case 178 -> {
                verify(SpellCaster.chainCooldown(p,PETALS) > 0, "sixth segment commits cooldown");
                verify(first.getHealth() < 500, "petals hit through hurt frames");
                verify(launches == 35, "five per segment plus original five");
            }
            case 198 -> {
                clear();
                move(p,0,0,0,8);
                ready(p);
                chain(p,PETALS);
            }
            case 217 -> verify(count(WhiteBlade.Phase.HOVER) == 5, "all five petals held at tick nineteen");
            case 218 -> verify(count(WhiteBlade.Phase.PETAL) == 5, "single volley of five at tick twenty");
            case 220 -> {
                verify(count(WhiteBlade.Phase.HOVER) == 0 && count(WhiteBlade.Phase.PETAL) > 0, "one second automatic release");
                chain(p,RECALL);
                chain(p,RECALL);
                verify(count(WhiteBlade.Phase.RETURN) == 30, "early recall creates five unthrown waves");
            }
            case 229 -> {
                clear();
                ready(p);
                move(p,0,0,0,0);
                p.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
            }
            case 237 -> {
                cast(p,ARROW);
                close(Mana.get(p),350,"arrow payment at start");
                verify(!SpellCaster.cancel(p) && SpellCaster.isCasting(p), "manual cancellation cannot skip the shot");
                verify(p.hasEffect(Echo.SPEED) && p.hasEffect(Echo.PIERCE) && p.hasEffect(Echo.SHADOW),
                        "three buffs at charge start");
            }
            case 242 -> {
                p.addEffect(new MobEffectInstance(ContentEffects.STUN,6));
                verify(SpellCaster.isCasting(p), "charge survives external stun");
            }
            case 252 -> {
                verify(SpellCaster.release(p), "early release accepted");
                verify(arrows == 1 && SpellCaster.cooldown(p,ARROW)>0, "shot starts cooldown");
                close(Mana.get(p),350,"no double payment");
            }
            case 258 -> {
                clear();
                ready(p);
                // A single centered block, an exact half-plane, then a full wall.
                p.serverLevel().setBlockAndUpdate(new BlockPos(0,-59,5),Blocks.STONE.defaultBlockState());
                plane(p, 10, -3, -1, true);
                plane(p, 24, -3, 3, true);
                move(p,-.5,0,0,0);
                first = cow(p, -.5, 8);
                second = cow(p, .4, 16);
                first.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(1);
                second.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(1);
            }
            case 260 -> cast(p,ARROW);
            case 309 -> close(SpellCaster.activeCast(p).orElseThrow().progress(),49,"real time 49 ticks");
            case 310 -> {
                grazing = cow(p, 1, 19);
                outside = cow(p, 1, 21);
                grazing.setNoGravity(true);
                outside.setNoGravity(true);
                grazing.setPos(1.299 + grazing.getBbWidth() / 2, p.getEyeY() - .5, grazing.getZ());
                outside.setPos(1.301 + outside.getBbWidth() / 2, p.getEyeY() - .5, outside.getZ());
                verify(SpellCaster.release(p), "full release accepted");
                verify(arrows == 2, "second pierced shot");
            }
            case 321 -> {
                verify(fullArrow, "max power bypasses interception");
                verify(arrowAmounts.size() == 3 && arrowAmounts.stream().allMatch(v -> Math.abs(v - 126) < .0001),
                        "three contacts at 60C and no repeat contact " + arrowAmounts);
                verify(arrowHits.contains(grazing.getUUID()) && !arrowHits.contains(outside.getUUID()),
                        "1.3 radius hits at 1.299 and misses at 1.301");
                verify(arrowHits.containsAll(Set.of(first.getUUID(),second.getUUID())), "pierces enemies and obstacles, ignores dodge");
                verify(arrow.isRemoved() && Math.abs(arrow.getZ()-24)<.01, "majority stop " + arrow.position());
                p.serverLevel().setBlockAndUpdate(new BlockPos(0,-59,5),Blocks.AIR.defaultBlockState());
                plane(p,10,-3,-1,false);
                plane(p,24,-3,3,false);
                clear();
                move(p,0,0,0,2);
                ready(p);
            }
            case 325 -> cast(p,ARROW);
            case 335 -> {
                other = IceActiveSmoke.peer(p, "WhitePeer");
                role(other.player(),Characters.WHITE_MAGE);
                move(other.player(),15,3,0,0);
                other.player().setItemInHand(InteractionHand.MAIN_HAND, RescueItems.EMPRESS_STYX.toStack());
            }
            case 350 -> {
                ready(other.player());
                cast(other.player(),NIGHT);
                roll(other.player());
            }
            case 353 -> {
                var ally = other.player();
                verify(ally.hasEffect(Echo.VEIL) && !ally.hasEffect(Echo.DUSK)
                        && ally.hasEffect(Echo.SPEED) && ally.getEffect(Echo.SPEED).isInfiniteDuration(),
                        "Combat Roll clears dusk, starts veil and holds haste until damage");
                close(value(ally,"armor_penetration"),4,"rolling grants flat penetration");
                var victim = cow(p,15,4);
                victim.hurt(ally.damageSources().playerAttack(ally),2);
                victim.discard();
                verify(!ally.getEffect(Echo.SPEED).isInfiniteDuration() && ally.getEffect(Echo.SPEED).getDuration()==40,
                        "first damage starts a two-second timer");
            }
            case 374 -> {
                var board = p.getScoreboard();
                var side = board.addPlayerTeam("visibility");
                side.setSeeFriendlyInvisibles(true);
                board.addPlayerToTeam(p.getScoreboardName(), side);
                board.addPlayerToTeam(other.player().getScoreboardName(), side);
            }
            case 394 -> verify(!other.player().hasEffect(Echo.SPEED), "roll haste expired");
            case 395 -> p.getScoreboard().getPlayerTeam("visibility").setSeeFriendlyInvisibles(false);
            case 409 -> p.getScoreboard().removePlayerTeam(p.getScoreboard().getPlayerTeam("visibility"));
            case 410 -> {
                withoutTotem = IceActiveSmoke.peer(p, "WhiteExpiry");
                role(withoutTotem.player(), Characters.WHITE_MAGE);
                move(withoutTotem.player(), -20, 3, 0, 0);
            }
            case 424 -> verify(SpellCaster.isCasting(p) && arrows == 2,"still holding on tick 99");
            case 425 -> verify(!SpellCaster.isCasting(p) && arrows == 3,"forced release on tick 100");
            case 430 -> {
                ready(p);
                focus = cow(p,0,8);
                cast(p,SWORDS);
                focus.discard();
            }
            case 441 -> {
                verify(!SpellCaster.isCasting(p) && SpellCaster.cooldown(p,SWORDS) == 0, "lost lock cancels without cooldown");
                close(Mana.get(p),500,"lost target refunds");
                clear();
                ready(p);
                focus = cow(p,0,8);
                focus.getAttribute(ModAttributes.get("effect_resistance")).setBaseValue(.5);
                focus.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                focus.setHealth(1000);
                Mana.setWithOverflow(p,535);
            }
            case 448 -> {
                cast(p,SWORDS);
                verify(!SpellCaster.release(p), "chant cannot be released early");
            }
            case 469 -> {
                verify(!SpellCaster.isCasting(p) && p.hasEffect(Echo.SEAL), "swords resolved after chant");
                close(Mana.get(p),0,"swords drain all mana");
                verify(p.getEffect(Echo.SEAL).getAmplifier() == 32, "33 seal levels include overflow");
                close(value(p,"armor_penetration_ratio"),.33,"seal grants ratio penetration");
                var stun = focus.getEffect(ContentEffects.STUN);
                var slow = focus.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                verify(stun != null && slow != null && stun.getDuration() - slow.getDuration() == 20
                                && stun.getDuration() >= 32,
                        "forced stun but resistible slow " + stun + "/" + slow);
                focus.setDeltaMovement(new Vec3(.2,0,0));
            }
            case 471 -> verify(focus.getDeltaMovement().lengthSqr() < .00001,"opening momentum lock");
            case 500 -> revive(withoutTotem.player());
            case 503 -> {
                verify(landed > 0, "sword impacts");
                focus.removeEffect(ContentEffects.STUN);
                com.xxttcrystal.cube_tale_magic_lib.effect.ControlImmunity.grant(focus, 60);
                focus.setItemInHand(InteractionHand.OFF_HAND, Items.SHIELD.getDefaultInstance());
                focus.startUsingItem(InteractionHand.OFF_HAND);
            }
            case 510 -> verify(focus.isBlocking() && !focus.hasEffect(ContentEffects.STUN),
                    "control-immune shield target during sword rain");
            case 525 -> {
                verify(!blockedSwords.isEmpty() && shieldLeaks == 0 && shieldBonuses.equals(blockedSwords),
                        "shield stops physical swords only, true components " + shieldBonuses.size()
                                + "/" + blockedSwords.size() + " physical leaks " + shieldLeaks);
                focus.stopUsingItem();
                focus.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(1);
                dodgeBegin = swordAmounts.size();
                dodgeHealthHits = landed;
                dodgeBonuses = bonus.size();
            }
            case 540 -> {
                verify(swordAmounts.size() > dodgeBegin && landed == dodgeHealthHits && bonus.size() == dodgeBonuses,
                        "full dodge stops both components on " + (swordAmounts.size() - dodgeBegin) + " swords");
                focus.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(0);
            }
            case 554 -> {
                verify(swords == 384 && stray == 192,"384 swords and 192 deviations " + swords + "/" + stray);
                verify(singleBonus, "projectile multiplier consumed only by the constant");
                boolean curve = swordAmounts.size() >= 86;
                for (int n = 0; n < swordAmounts.size(); n++)
                    curve &= Math.abs(swordAmounts.get(n) - 2.43 * Math.max(.15, 1 - .01 * n)) < .0001;
                verify(curve, "post-seal C, additive sword decay and 15 percent floor over " + swordAmounts.size() + " impacts");
                verify(!bonus.isEmpty() && bonus.stream().allMatch(d -> Math.abs(d-1) < .0001),
                        "unstunned fixed true component " + bonus.size());
                clear();
                ready(p);
                p.removeAllEffects();
                var ally = other.player();
                move(ally,5,3,0,0);
                var board = p.getScoreboard();
                var team = board.addPlayerTeam("white_party");
                board.addPlayerToTeam(p.getScoreboardName(),team);
                board.addPlayerToTeam(ally.getScoreboardName(),team);
                cast(p,NIGHT);
                chain(p,PETALS);
                team.setSeeFriendlyInvisibles(false);
                verify(WhitePassives.hidden(ally,p),"concealed when friendly invisibles off");
                team.setSeeFriendlyInvisibles(true);
                verify(!WhitePassives.hidden(ally,p),"visible when friendly invisibles on");
                revive(ally);
                var victim = cow(p,4,4);
                victim.hurt(ally.damageSources().playerAttack(ally),1000);
                verify(!ally.hasEffect(Echo.LAST_STAND) && ally.hasEffect(Echo.BREAK)
                        && ally.getEffect(Echo.BREAK).getDuration() == 2400,"confirmed kill enters short intermission");
                role(ally,Characters.EMPTY);
                verify(ally.hasEffect(Echo.BREAK),"intermission survives role change");
            }
            case 566 -> {
                clear();
                ready(p);
                move(p,0,0,0,5);
                p.removeAllEffects();
                p.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(.02);
                cast(p,NIGHT);
                Mana.set(p,25);
                revive(p);
                verify(SpellCaster.cooldown(p,NIGHT) == 0,"cooldowns refreshed on give-up");
                verify(value(p,"healing_efficiency") == 0 && value(p,"mana_regen") == 0,"no healing or natural regen");
                p.heal(4);
                close(p.getHealth(),p.getMaxHealth()*.8,"healing blocked");
                Mana.set(p,25);
                cast(p,NIGHT);
                first = cow(p,0,5);
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().mobAttack(first),2);
                close(Mana.get(p),45,"direct refund still works during stand");
            }
            case 600 -> {
                close(Mana.get(p),45,"passive holds mana fixed");
                p.removeAllEffects();
            }
            case 603 -> verify(p.hasEffect(Echo.LAST_STAND),"uncleansable life clock");
            case 615 -> {
                ready(p);
                cast(p, NIGHT);
                chain(p, PETALS);
                verify(p.hasEffect(Echo.VEIL), "veil before shooting");
                p.setItemInHand(InteractionHand.OFF_HAND,Items.SPECTRAL_ARROW.getDefaultInstance());
                ItemStack bow = p.getMainHandItem();
                bow.getItem().releaseUsing(bow, p.level(), p, bow.getUseDuration(p) - 20);
                verify(p.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.SpectralArrow.class,
                        p.getBoundingBox().inflate(5)).stream().anyMatch(EmpressBow::isStyxArrow),
                        "spectral ammunition retains its type and the Styx model");
                verify(!p.hasEffect(Echo.VEIL), "normal bow attack breaks veil at release");
            }
            case 645 -> {
                clear();
                ready(p);
            }
            case 650 -> {
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
                ready(p);
                p.setShiftKeyDown(true);
                chain(p,RECALL);
                p.setShiftKeyDown(false);
            }
            case 665 -> verify(count(WhiteBlade.Phase.STUCK) == 20, "stuck blade lifetime starts on contact");
            case 690 -> {
                var caster = other.player();
                role(caster, Characters.WHITE_MAGE);
                move(caster, 15, 2, 0, 2);
                caster.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
                caster.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
                focus = cow(p, 15, 10);
            }
            case 700 -> {
                var caster = other.player();
                ready(caster);
                beforeSeal = value(caster, "crit_damage_multiplier");
                Mana.setWithOverflow(caster, 3209);
                cast(caster, SWORDS);
            }
            case 704 -> plane(p, 5, 13, 17, true);
            case 713 -> {
                verify(SpellCaster.isCasting(other.player()), "temporary obstruction does not interrupt the chant");
                plane(p, 5, 13, 17, false);
            }
            case 728 -> {
                var caster = other.player();
                close(value(caster, "crit_damage_multiplier") - beforeSeal, 3, "300 seal levels beyond vanilla display cap");
                caster.removeEffect(Echo.SEAL);
                close(value(caster, "crit_damage_multiplier"), beforeSeal, "dispel clears overflow seal");
                role(caster, Characters.EMPTY);
                verify(weapons.stream().noneMatch(b -> b.getOwner() == caster && !b.isRemoved()), "role switch clears sword rain");
                focus.discard();
            }
            case 741 -> {
                var caster = other.player();
                role(caster, Characters.WHITE_MAGE);
                move(caster, 15, 2, 0, 2);
                caster.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
                focus = cow(p, 15, 10);
            }
            case 748 -> {
                var caster = other.player();
                ready(caster);
                cast(caster, SWORDS);
                plane(p, 5, 13, 17, true);
            }
            case 780 -> {
                var caster = other.player();
                verify(!SpellCaster.isCasting(caster) && SpellCaster.cooldown(caster, SWORDS) == 0
                        && !caster.hasEffect(Echo.SEAL), "blocked sight at release cancels before cooldown or seal");
                close(Mana.get(caster), 500, "blocked sight leaves mana unchanged");
                plane(p, 5, 13, 17, false);
                focus.discard();
                role(caster, Characters.EMPTY);
            }
            case 800 -> verify(SpellCaster.chainCooldown(p,RECALL) > 0 && count(WhiteBlade.Phase.STUCK) == 20,
                    "chain timeout starts cooldown without clearing embedded knives");
            case 810 -> {
                var caster = other.player();
                role(caster, Characters.WHITE_MAGE);
                move(caster, 15, 2, 0, 0);
                caster.getAttribute(ModAttributes.get("max_mana")).setBaseValue(500);
                focus = cow(p, 15, 10);
                focus.setItemInHand(InteractionHand.OFF_HAND, Items.SHIELD.getDefaultInstance());
                focus.startUsingItem(InteractionHand.OFF_HAND);
            }
            case 820, 845 -> {
                var caster = other.player();
                ready(caster);
                cast(caster, ARROW);
            }
            case 830, 895 -> {
                verify(focus.isBlocking(), "defender blocking before shot " + age);
                verify(SpellCaster.release(other.player()), "release against active shield " + age);
            }
            case 840 -> close(focus.getHealth(), 500, "partial charge blocked by shield");
            case 904 -> {
                verify(focus.getHealth() < 500, "complete charge pierces active shield");
                focus.discard();
            }
            case 910 -> {
                var caster = other.player();
                ready(caster);
                chain(caster, PETALS);
            }
            case 916 -> {
                var caster = other.player();
                verify(count(WhiteBlade.Phase.HOVER) == 5, "five petals ready before charge");
                cast(caster, ARROW);
                verify(count(WhiteBlade.Phase.HOVER) == 0 && count(WhiteBlade.Phase.PETAL) == 5,
                        "a successful ranged charge launches all petals on its first tick");
            }
            case 925 -> {
                var caster = other.player();
                verify(caster.getProjectile(RescueItems.EMPRESS_STYX.toStack()).isEmpty(), "no usable bow ammo to consume");
                verify(SpellCaster.release(caster), "release without arrow ammunition");
            }
            case 940 -> {
                var caster = other.player();
                ready(caster);
                caster.setShiftKeyDown(true);
                chain(caster, RECALL);
                caster.setShiftKeyDown(false);
            }
            case 959 -> {
                var caster = other.player();
                chain(caster, RECALL);
                move(caster, 12, 3, 0, 0);
            }
            case 985 -> {
                var caster = other.player();
                ready(caster);
                chain(caster, PETALS);
                var own = weapons.stream().filter(b -> b.getOwner() == caster && !b.isRemoved()).toList();
                verify(own.stream().filter(b -> b.phase() == WhiteBlade.Phase.HOVER).count() == 5,
                        "five hovering knives before changing dimension");
                var pos = caster.position();
                var nether = Objects.requireNonNull(p.server.getLevel(net.minecraft.world.level.Level.NETHER));
                caster.teleportTo(nether, .5, 90, .5, 0, 0);
                verify(caster.level() == nether && own.stream().allMatch(WhiteBlade::isRemoved),
                        "changing dimension removes all of the travelling player's knives immediately");
                caster.teleportTo(p.serverLevel(), pos.x, pos.y, pos.z, 0, 0);
                role(caster, Characters.EMPTY);
                verify(count(WhiteBlade.Phase.STUCK) == 20, "recall and role cleanup never touch another owner's knives");
            }
            case 1005 -> {
                var peer = withoutTotem.player();
                verify(PlayerRescue.downed(peer) && peer.hasEffect(Echo.BREAK), "expiry without a totem can down again");
                PlayerRescue.assist(peer, 1);
                role(peer, Characters.EMPTY);
            }
            case 1010 -> {
                p.setItemInHand(InteractionHand.OFF_HAND,Items.TOTEM_OF_UNDYING.getDefaultInstance());
                p.setAbsorptionAmount(12);
            }
            case 1050 -> verify(count(WhiteBlade.Phase.STUCK) == 20, "still embedded just before twenty seconds");
            case 1060 -> verify(count(WhiteBlade.Phase.STUCK) == 0, "twenty second expiry");
            case 1070 -> {
                verify(p.isAlive() && !PlayerRescue.downed(p) && p.getOffhandItem().isEmpty(),"expiry reaches totem despite absorption");
                verify(p.hasEffect(Echo.BREAK) && p.getEffect(Echo.BREAK).getDuration()>17970,
                        "900-second intermission committed before totem");
                clear();
                move(p, 0, 0, 0, 8);
                ceiling(p, true);
            }
            case 1076 -> {
                ready(p);
                chain(p, RECALL);
            }
            case 1088 -> verify(p.getY() <= -58.79 && p.getZ() >= .29 && p.level().noCollision(p),
                    "jump respects a low ceiling and rear wall " + p.position());
            case 1095 -> {
                ceiling(p, false);
                clear();
                move(p, 0, 0, 0, 0);
                ready(p);
            }
            case 1100 -> chain(p, RECALL);
            case 1109, 1112, 1115 -> verify(Math.abs(p.getY()+56) < .3 && Math.abs(p.getZ()+1.5) < .3,
                    "repeat jump within 0.3 blocks of apex " + p.position());
            case 1136 -> {
                var ground = weapons.stream().filter(b -> !b.isRemoved() && b.phase() == WhiteBlade.Phase.STUCK)
                        .map(WhiteBlade::position).toList();
                boolean grid = ground.size() == 25;
                if (grid) {
                    for (int row = 0; row < 5; row++) {
                        // Test world coordinates independent of which side of the fan is emitted first.
                        var sorted = ground.subList(row * 5, row * 5 + 5).stream()
                                .sorted(Comparator.comparingDouble(Vec3::x)).toList();
                        for (int col = 0; col < 5; col++) {
                            Vec3 at = sorted.get(col);
                            grid &= Math.abs(at.x - .5 - (col - 2) * .8) < .03
                                    && Math.abs(at.z - ground.getFirst().z - row) < .03;
                        }
                    }
                }
                verify(grid, "flat aim produces a 5 by 5 grid with 0.8 lateral and 1.0 longitudinal spacing"
                        + (grid ? "" : " " + ground));
                clear();
                ready(p);
                move(p, 0, 0, 0, 0);
            }
            case 1142 -> {
                p.setShiftKeyDown(true);
                chain(p, RECALL);
                p.setShiftKeyDown(false);
            }
            case 1152 -> {
                verify(Math.abs(p.getZ()+3.5) < .3 && Math.abs(p.getY()+60) < .1,
                        "crouch moves four blocks without lifting " + p.position());
                chain(p, RECALL);
            }
            case 1175 -> {
                verify(count(WhiteBlade.Phase.RETURN) + count(WhiteBlade.Phase.SEEK) == 0,
                        "stationary caster collects every knife");
                done = !WhitePreview.ENABLED;
            }
        }
        if (WhitePreview.ENABLED && age > 1175) showcase(p);
    }

    // Optional view-only take in the existing disposable stage, after all mechanical assertions.
    private void showcase(ServerPlayer p) {
        var actor = other.player();
        switch (age) {
            case 1176 -> {
                clear();
                move(actor, -34, 22, 0, 0);
                move(withoutTotem.player(), -34, 24, 0, 0);
                p.removeAllEffects();
                move(p, 0, -4, 0, 2);
                ready(p);
                FrostStudio.build(p.serverLevel());
                p.serverLevel().setDayTime(10900);
                focus = net.minecraft.world.entity.EntityType.PILLAGER.create(p.serverLevel());
                focus.moveTo(.5, -60, 6.5, 180, 0);
                focus.setYHeadRot(180);
                focus.setYBodyRot(180);
                focus.setNoAi(true);
                focus.setSilent(true);
                focus.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                focus.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                focus.setHealth(1000);
                targets.add(focus);
                p.serverLevel().addFreshEntity(focus);
            }
            case 1208, 1222 -> chain(p, PETALS);
            case 1246 -> cast(p, ARROW);
            case 1306 -> SpellCaster.release(p);
            case 1320 -> {
                ready(p);
                focus.setHealth(1000);
                cast(p, SWORDS);
            }
            case 1435 -> {
                clear();
                move(p, 12, -6, 0, 0);
                role(actor, Characters.WHITE_MAGE);
                actor.setItemInHand(InteractionHand.MAIN_HAND, RescueItems.EMPRESS_STYX.toStack());
                move(actor, 0, 0, 0, 3);
                ready(actor);
                var team = p.getScoreboard().getPlayerTeam("white_party");
                if (team != null) team.setSeeFriendlyInvisibles(false);
            }
            case 1454 -> cast(actor, NIGHT);
            case 1462 -> roll(actor);
            case 1488 -> {
                ready(actor);
                actor.setShiftKeyDown(true);
                chain(actor, RECALL);
                actor.setShiftKeyDown(false);
            }
            case 1516 -> chain(actor, RECALL);
            case 1562 -> done = true;
        }
        if (age > 1516 && age <= 1532) {
            double t = (age - 1516) / 16d;
            move(actor, 6 * t, -4 + 4 * t, 0, 0);
        }
    }

    void cleanup() {
        if (revive != null) PlayerRevive.CONFIG.bleedInSingleplayer = revive;
        if (other != null) other.embedded().finishAndReleaseAll();
        if (withoutTotem != null) withoutTotem.embedded().finishAndReleaseAll();
    }
}
