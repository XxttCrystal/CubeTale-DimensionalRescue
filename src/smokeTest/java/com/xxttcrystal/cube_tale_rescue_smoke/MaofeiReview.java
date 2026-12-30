package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiRelay;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiStorm;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiAsh;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.effect.BleedingEffect;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellClientConfig;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellPreviewClient;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayList;
import static com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiSkills.*;
import java.util.List;
import java.util.function.BiConsumer;
import net.combat_roll.api.CombatRoll;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.PlayerTeam;

final class MaofeiReview {
    private final BiConsumer<Boolean,String> check;
    private IceActiveSmoke.Peer peer;
    private PlayerTeam team;
    private final List<Mob> targets = new ArrayList<>();
    private double rolls;
    private IceActiveSmoke.Peer distant;
    private final java.util.Map<Integer, List<Float>> wave = new java.util.HashMap<>();

    void waveHit(SpellDamage.InvulnerabilityEvent e) {
        if (time >= 164 && time < 204 && e.source().is(ModDamageTypes.FIRE))
            wave.computeIfAbsent(e.target().getId(), key -> new ArrayList<>()).add(e.amount());
    }

    MaofeiReview(BiConsumer<Boolean,String> check) { this.check = check; }
    private void eq(double actual, double expected, String label) {
        check.accept(Math.abs(actual-expected)<.001, label+" = "+actual+" (expected "+expected+")");
    }
    private boolean use(ServerPlayer p) {
        return p.getMainHandItem().use(p.level(),p,InteractionHand.MAIN_HAND).getResult().consumesAction();
    }

    void start(ServerPlayer p) {
        check.accept(Maofei.owner(p) && PlayerForms.currentId(p).orElseThrow().equals(Maofei.WICK), "selected in Wick");
        check.accept(p.getMainHandItem().is(RescueItems.MAOFEI_BLADE.get()) && !p.getMainHandItem().isDamageableItem(), "issued blade");
        eq(p.getMaxHealth(),23,"base HP");
        eq(Mana.max(p),175,"base mana");
        eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE),8.4,"base with blade");
        eq(p.getAttributeValue(Attributes.ATTACK_SPEED),1.6,"blade speed");
        eq(ModAttributes.value(p,"fire_damage_resistance"),.65,"fire resistance");
        for (var key : List.of("water_power","dark_power","wood_power")) {
            p.getAttribute(ModAttributes.get(key)).setBaseValue(2);
            eq(ModAttributes.value(p,key),0,"locked "+key);
        }
        rolls = p.getAttributeValue(CombatRoll.Attributes.COUNT.entry);
        TraceService.set(p,20);
    }

    void party(ServerPlayer p) {
        eq(TraceService.balance(p),0,"trace wallet");
        eq(p.getMaxHealth(),28,"full HP");
        eq(Mana.max(p),250,"full mana");
        eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE),10.5,"full attack");
        eq(p.getAttributeValue(CombatRoll.Attributes.COUNT.entry),rolls+1,"roll");
        eq(ModAttributes.value(p,"spell_power"),1.1,"spell");
        eq(ModAttributes.value(p,"fire_power"),1.24,"fire");
        eq(ModAttributes.value(p,"crit_chance"),.25,"crit");
        eq(ModAttributes.value(p,"healing_efficiency"),1.3,"healing");
        eq(ModAttributes.value(p,"effect_resistance"),.3,"resistance trace");
        var debuff = new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("negative_test"), -.5,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        for (var stat : List.of(Attributes.MAX_HEALTH, ModAttributes.get("healing_efficiency"))) {
            double before = p.getAttributeValue(stat);
            p.getAttribute(stat).addTransientModifier(debuff);
            eq(p.getAttributeValue(stat),before,"negative filtered");
            p.getAttribute(stat).removeModifier(debuff.id());
        }
        IceActiveSmoke.move(p,0,0,0,0);
        p.setHealth(28);
        peer = IceActiveSmoke.peer(p,"WickAlly");
        var ally = peer.player();
        team = p.getScoreboard().addPlayerTeam("wick");
        p.getScoreboard().addPlayerToTeam(p.getScoreboardName(),team);
        p.getScoreboard().addPlayerToTeam(ally.getScoreboardName(),team);
        IceActiveSmoke.move(ally,6,6,0,0);
    }

    // Embedded connections have no network listener to advance the player's potion timers.
    void tickPeer() { peer.player().doTick(); }

    void aura(ServerPlayer p) {
        var ally = peer.player();
        check.accept(ally.hasEffect(MobEffects.FIRE_RESISTANCE) && ally.hasEffect(Maofei.ENERGY), "square aura includes corner");
        eq(ModAttributes.value(ally,"fire_power"),2.4,"ally fire");
        eq(ModAttributes.value(ally,"cooldown_multiplier"),.916,"ally cooldown");
        check.accept(p.hasEffect(MobEffects.REGENERATION) && !p.hasEffect(Maofei.ENERGY), "regeneration and no self aura");
    }

    void shift(ServerPlayer p) {
        check.accept(PlayerForms.currentId(p).filter(Maofei.EMBERS::equals).isPresent(),"server received main hand switch");
        check.accept(!p.hasEffect(MobEffects.REGENERATION), "Wick regeneration removed");
        eq(p.getMaxHealth(),18.2,"embers HP");
        eq(p.getHealth(),11.83,"cap");
        eq(p.getEffect(Maofei.CANDLE).getAmplifier()+1,16,"candle stacks");
        eq(ModAttributes.value(p,"final_damage_multiplier"),1.64,"stack scaling");
        eq(Maofei.remaining(p),0,"over seven free");
        p.setHealth(p.getMaxHealth());
        check.accept(use(p),"free return");
        eq(p.getHealth(),28,"full-to-full");
        eq(Maofei.remaining(p),200,"normal cooldown");
        check.accept(!use(p),"repeat rejected");
        Maofei.refresh(p);
        p.setHealth(19);
        check.accept(use(p),"refresh");
        eq(Maofei.remaining(p),200,"seven not free");
        for (int i=0;i<4;i++) targets.add(IceActiveSmoke.dummy(p,i-2,3));
        targets.add(IceActiveSmoke.dummy(p,6,2));
    }

    void logout(ServerPlayer p) {
        var q = peer.player();
        check.accept(!q.hasEffect(Maofei.ENERGY),"aura expired");
        try { CharacterSelection.setCharacter(q,Characters.MAOFEI,true); }
        catch (Exception e) { throw new AssertionError(e); }
        q.setHealth(q.getMaxHealth());
        q.setItemInHand(InteractionHand.OFF_HAND,net.minecraft.world.item.Items.TOTEM_OF_UNDYING.getDefaultInstance());
        q.invulnerableTime = 0;
        q.getInventory().add(RescueItems.FROST_TOTEM.toStack());
        check.accept(q.hurt(q.damageSources().generic(),60), "Wick took damage after spawn protection");
        check.accept(q.getOffhandItem().isEmpty() && Maofei.remaining(q) == 0, "vanilla totem first");
        q.removeAllEffects();
        q.invulnerableTime = 0;
        q.hurt(q.damageSources().generic(),60);
        check.accept(PlayerForms.currentId(q).filter(Maofei.EMBERS::equals).isPresent(), "fatal Wick to Embers");
        eq(q.getHealth(),7.475,"rescue into reduced maximum");
        eq(q.getInventory().countItem(RescueItems.FROST_TOTEM.get()), 1, "shift precedes frost totem");

        eq(Maofei.remaining(q),3600,"rescue wins free shift");
        p.server.getPlayerList().remove(q);
        peer.embedded().finishAndReleaseAll();
    }

    void login(ServerPlayer p) {
        peer = IceActiveSmoke.peer(p,peer.player().getGameProfile(),false);
        var q = peer.player();
        check.accept(Maofei.owner(q) && PlayerForms.currentId(q).filter(Maofei.EMBERS::equals).isPresent(),
                "role and form retained after login");
        check.accept(Maofei.remaining(q)>3500 && Maofei.remaining(q)<3600, "rescue deadline retained");
        check.accept(q.getMainHandItem().is(RescueItems.MAOFEI_BLADE.get()) && !use(q), "relogin cannot bypass cooldown");
        eq(q.getHealth(),7.475,"relogin health");
    }

    void totem(ServerPlayer p) {
        var q = peer.player();
        IceActiveSmoke.move(q, 25, 25, 0, 0);
        eq(q.getInventory().countItem(RescueItems.FROST_TOTEM.get()), 1, "frost in inventory");
        q.invulnerableTime=0;
        check.accept(q.hurt(q.damageSources().generic(),60), "second hit after login protection");
        check.accept(q.getInventory().countItem(RescueItems.FROST_TOTEM.get()) == 0 && q.isAlive() && !q.hasEffect(MaofeiAsh.ASH), "frost totem third");
        q.invulnerableTime = 0;
        Mana.set(q, 0);
        q.hurt(q.damageSources().generic(), 100);
        check.accept(q.isAlive() && q.hasEffect(MaofeiAsh.ASH) && ActionRestrictions.controlImmune(q), "ash last without mana");
        eq(q.getHealth(), q.getMaxHealth() * .5, "fatal ash half");
        eq(SpellCaster.cooldown(q, ASH), 9600, "fatal ash cooldown");
    }

    volatile int time;
    volatile boolean done;
    private Mob dummy;
    private double baseSpeed, baseHealth;
    private float ashBefore;

    private void cast(ServerPlayer p, net.minecraft.core.Holder<Spell> skill) {
        var result = SpellCaster.cast(p, skill, CastSource.PLAYER);
        check.accept(result.succeeded(), "cast " + skill.value().id() + " " + result);
    }

    private void rain(ServerPlayer p) {
        var result = SpellCaster.castChain(p, STORM, CastSource.PLAYER);
        check.accept(result.succeeded(), "rain " + time + " " + result);
    }

    void skills(ServerPlayer p) throws Exception {
        time++;
        if (time == 1) {
            targets.forEach(Mob::discard);
            targets.clear();
            CharacterSelection.setCharacter(p, Characters.MAOFEI, true);
            Maofei.refresh(p);
            IceActiveSmoke.move(p, 0, 0, 0, 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            peer = IceActiveSmoke.peer(p, "CandleAlly");
            team = p.getScoreboard().addPlayerTeam("vigil");
            p.getScoreboard().addPlayerToTeam(p.getScoreboardName(), team);
            p.getScoreboard().addPlayerToTeam(peer.player().getScoreboardName(), team);
            IceActiveSmoke.move(peer.player(), 0, 2, 180, 0);
            p.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
            p.getAttribute(Attributes.ARMOR).setBaseValue(8);
        }
        var ally = peer.player();
        tickPeer();
        if (time >= 76 && time <= 98) {
            ally.setPos(.5 + (time - 87) * .2, -60, 4.5);
            ally.setOnGround(true);
        }
        switch (time) {
            case 10 -> {
                check.accept(CharacterSkills.available(p).equals(List.of(VIGIL.get(), SHARE.get(), RELAY.get(), ASH.get())), "wick grants");
                p.setHealth(p.getMaxHealth());
                check.accept(!SpellCaster.cast(p, ASH, CastSource.PLAYER).succeeded(), "400 mana required");
                Mana.set(p, 150);
                ally.setHealth(8);
                Mana.set(ally, 0);
                baseHealth = p.getMaxHealth();
                baseSpeed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
                cast(p, VIGIL);
                eq(Mana.get(p), 115, "first payment");
                eq(ally.getHealth(), 11, "first heal");
                eq(Mana.get(ally), 10, "mana gifted");
                eq(p.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed, "vigil speed");
                var block = new com.xxttcrystal.cube_tale_magic_lib.api.damage.BeforeAbsorptionEvent(ally, p.damageSources().generic(), 5);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(block);
                eq(block.amount(), 2.5, "half damage");
                var own = new com.xxttcrystal.cube_tale_magic_lib.api.damage.BeforeAbsorptionEvent(p, p.damageSources().generic(), 5);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(own);
                eq(own.amount(), 5, "caster excluded");
            }
            case 32 -> {
                eq(Mana.get(p), 80, "second payment");
                check.accept(SpellCaster.release(p), "release vigil");
                eq(p.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed, "speed restored");
                eq(p.getEffect(BleedingEffect.EFFECT).getDuration(), Math.round(60 * (1 - ModAttributes.value(p, "effect_resistance"))), "bleed after resistance");
                check.accept(!p.getEffect(BleedingEffect.EFFECT).isVisible(), "no custom bleed particles");
                p.removeEffect(BleedingEffect.EFFECT);
                check.accept(SpellCaster.cooldown(p, VIGIL) > 0, "vigil cooldown");
                Mana.set(p, 150);
                p.setHealth(p.getMaxHealth());
                cast(p, SHARE);
            }
            case 69 -> {
                check.accept(p.getHealth() >= p.getMaxHealth() / 2 && p.getHealth() <= p.getMaxHealth() / 2 + 1.31, "half red with passive regeneration");
                eq(p.getEffect(Maofei.CANDLE).getAmplifier() + 1, Math.floor(p.getMaxHealth()/2), "own candle");
                eq(ally.getEffect(Maofei.CANDLE).getAmplifier(), p.getEffect(Maofei.CANDLE).getAmplifier(), "shared candle");
                IceActiveSmoke.move(p, 0, 0, 0, 20);
            }
            case 75 -> {
                Mana.set(p, 100);
                // Isolate this grant from the stronger, still-active Vigil snapshot.
                distant = IceActiveSmoke.peer(p, "LanternDistant");
                p.getScoreboard().addPlayerToTeam(distant.player().getScoreboardName(), team);
                IceActiveSmoke.move(distant.player(), 36, 0, 0, 0);
                distant.player().setHealth(10);
                ally.removeEffect(Maofei.ENERGY);
                ally.setHealth(5);
                ally.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 80));
                cast(p, RELAY);
                eq(Mana.get(p), 20, "relay cost");
                eq(ally.getHealth(), 13, "relay heal");
                check.accept(ally.hasEffect(MaofeiRelay.RESIST) && !ally.hasEffect(MobEffects.POISON)
                        && !ally.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 80)), "resist cleanse + immunity");
                eq(ModAttributes.value(ally, "effect_resistance"), .3, "resist duration modifier");
                check.accept(ally.getEffect(Maofei.ENERGY).getDuration() >= 190, "ten second aura on heal");
            }
            case 78 -> eq(distant.player().getHealth(), 10, "higher ratio waits");
            case 79 -> {
                eq(distant.player().getHealth(), 18, "second heal after four ticks");
                check.accept(distant.player().hasEffect(Maofei.ENERGY)
                        && distant.player().hasEffect(MobEffects.FIRE_RESISTANCE), "distant ally inspired");
                p.server.getPlayerList().remove(distant.player());
                distant.embedded().finishAndReleaseAll();
            }
            case 100 -> {
                IceActiveSmoke.move(ally, 9, 9, 0, 0);
                IceActiveSmoke.move(p, 0, 0, 0, 0);
                Maofei.refresh(p);
                Mana.setWithOverflow(p, 500);
                cast(p, VIGIL);
                check.accept(PlayerForms.set(p, Maofei.EMBERS) && !SpellCaster.isCasting(p), "switch interrupts channel");
                eq(p.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed, "switch clears speed");
                check.accept(CharacterSkills.available(p).equals(List.of(FLAME.get(), RAIN.get(), SLASH.get(), ASH.get())), "embers grants");
                dummy = IceActiveSmoke.dummy(p, 0, 4);
                dummy.setNoAi(false);
                dummy.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                dummy.setNoGravity(true);
                dummy.setPos(dummy.position().add(0, .5, 0));
                cast(p, FLAME);
                PlayerForms.set(p, Maofei.WICK);
            }
            case 109 -> {
                check.accept(dummy.getHealth() < 500 && dummy.getRemainingFireTicks() > 125, "flame survives switch " + dummy.getHealth() + " fire " + dummy.getRemainingFireTicks() + " at " + dummy.position());
                check.accept(dummy.getY() > -59 || dummy.getDeltaMovement().y > .5, "launched " + dummy.position() + " " + dummy.getDeltaMovement());
                check.accept(SpellCaster.charges(p, FLAME).current() == 1 && SpellCaster.charges(p, FLAME).intervalRemaining() > 0, "hidden cooldown retained");
                dummy.discard();
                PlayerForms.set(p, Maofei.EMBERS);
                IceActiveSmoke.move(p, 0, 0, 0, 12);
                dummy = IceActiveSmoke.dummy(p, 0, 7);
                for (int x = -5; x <= 5; x++) for (int z = 2; z <= 12; z++)
                    p.serverLevel().setBlockAndUpdate(p.blockPosition().offset(x, 5, z), Blocks.STONE.defaultBlockState());
                Mana.setWithOverflow(p, 310);
                rain(p);
            }
            case 110 -> {
                eq(MaofeiStorm.energy(p), 100, "stance only");
                check.accept(ActionRestrictions.controlImmune(p) && !SpellCaster.cast(p, SLASH, CastSource.PLAYER).succeeded()
                        && !SpellCaster.castChain(p, STORM, CastSource.PLAYER).succeeded(), "immune, exclusive, cadence");
            }
            case 130 -> {
                rain(p);
                eq(MaofeiStorm.energy(p), 87, "first wave and drain");
            }
            case 154 -> {
                eq(dummy.getHealth(), 500, "roof blocks rain");
                eq(Mana.get(p), 50, "rain paid once");
                for (int x = -5; x <= 5; x++) for (int z = 2; z <= 12; z++)
                    p.serverLevel().setBlockAndUpdate(p.blockPosition().offset(x, 5, z), Blocks.AIR.defaultBlockState());
                for (int x = -1; x <= 1; x++) targets.add(IceActiveSmoke.dummy(p, x, 8));
            }
            case 164, 227, 248, 269, 290 -> rain(p);
            case 206 -> {
                IceActiveSmoke.move(p, 0, 0, -90, 12);
                rain(p);
                eq(MaofeiStorm.energy(p),58,"independent recast after reaim");
            }
            case 204 -> {
                check.accept(wave.values().stream().anyMatch(hits -> hits.size() > 1), "wave has repeated hits");
                check.accept(wave.values().stream().allMatch(hits -> hits.stream().skip(1)
                        .allMatch(amount -> Math.abs(amount - hits.getFirst() * .2f) < .001)), "same-wave repeats deal 20 percent");
                check.accept(targets.stream().anyMatch(q -> q.getHealth() < 500 && q.hasEffect(Maofei.LEGACY)
                        && q.getRemainingFireTicks() > 300), "rain impact damage mark and burn " +
                        targets.stream().map(q -> q.getHealth() + "/" + q.hasEffect(Maofei.LEGACY) + "/" + q.getRemainingFireTicks()).toList());
            }
            case 302 -> {
                eq(Mana.get(p), 50, "waves free");
                check.accept(SpellCaster.chainCooldown(p, STORM) > 0 && SpellCaster.chainStatus(p).isEmpty(), "depletion closes storm");
                eq(MaofeiStorm.energy(p),0,"energy cleared");
                check.accept(!ActionRestrictions.controlImmune(p), "immune cleared");
                targets.forEach(Mob::discard);
                dummy.discard();
                PlayerForms.set(p, Maofei.WICK);
                IceActiveSmoke.move(ally, 2, 2, 180, 0);
                p.removeEffect(Maofei.CANDLE);
                ally.removeEffect(Maofei.CANDLE);
                Mana.setWithOverflow(p, 410);
                IceActiveSmoke.move(p, 0, 0, 0, 12);
                cast(p, ASH);
                dummy = IceActiveSmoke.dummy(p, 0, 3);
            }
            case 351 -> {
                eq(Mana.get(p), 10, "400 spent");
                check.accept(ActionRestrictions.controlImmune(p), "ash immunity");
                check.accept(dummy.hasEffect(Maofei.LEGACY) && !p.hasEffect(Maofei.CANDLE), "mark and no self candle");
                eq(ally.getEffect(Maofei.CANDLE).getAmplifier(), 4, "ally candle V");
                eq(p.getMaxHealth(), baseHealth * 3, "ash triples max");
                check.accept(p.getHealth() >= baseHealth * 1.5 && p.getHealth() < baseHealth * 1.5 + 7, "ash half and regen");
                p.setHealth(p.getMaxHealth());
                dummy.setHealth(500);
                eq(p.getArmorValue(), 0, "armor disabled");
                eq(ModAttributes.value(p, "armor_penetration_ratio"), .65, "percent penetration");
                eq(p.getEffect(MobEffects.REGENERATION).getAmplifier(), 4, "regeneration V");
                Vitality.grantAbsorption(p, 3, 3);
                p.heal(1);
                eq(dummy.getHealth(), 500, "yellow and overheal excluded");
                dummy.removeEffect(Maofei.LEGACY);
                double hit = p.getAttributeValue(Attributes.ATTACK_DAMAGE) * .25
                        * (ModAttributes.value(p, "spell_power") * ModAttributes.value(p, "fire_power"));
                p.setHealth(p.getMaxHealth() - 4);
                eq(500 - dummy.getHealth(), hit, "one loss proc");
                p.heal(1);
                eq(500 - dummy.getHealth(), hit * 2, "one heal proc through frames");
                PlayerForms.set(p, Maofei.EMBERS);
                eq(p.getMaxHealth(), baseHealth * 3 * .65, "ash and embers");
                check.accept(dummy.getHealth() < 500 - hit * 2, "form clamp proc");
                PlayerForms.set(p, Maofei.WICK);
            }
            case 570 -> p.setHealth(p.getMaxHealth() - 3);
            case 730 -> {
                p.setHealth(p.getMaxHealth());
                ashBefore = dummy.getHealth();
            }
            case 757 -> {
                check.accept(!p.hasEffect(MaofeiAsh.ASH), "ash expired");
                eq(p.getMaxHealth(), baseHealth, "maximum restored");
                eq(p.getHealth(), baseHealth, "red clamped");
                eq(p.getArmorValue(), 8, "armor restored");
                eq(dummy.getHealth(), ashBefore, "end clamp excluded");
                SpellCaster.setCooldown(p, ASH, 0);
                Mana.setWithOverflow(p, 500);
                check.accept(!SpellCaster.cast(p, ASH, CastSource.PLAYER).succeeded(), "active lock persists after cooldown reset");
                dummy.discard();
                PlayerForms.set(p, Maofei.EMBERS);
                Maofei.refresh(p);
                IceActiveSmoke.move(p, 0, 0, 0, 12);
                // Cut an open shaft in this disposable flat smoke world. The suspended target must not intercept rain.
                for (int x = -5; x <= 5; x++) for (int z = 2; z <= 12; z++)
                    for (int y = p.serverLevel().getMinBuildHeight(); y <= p.getBlockY(); y++)
                        p.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                dummy = IceActiveSmoke.dummy(p, 0, 7);
                dummy.setNoGravity(true);
                Mana.setWithOverflow(p, 310);
                rain(p);
            }
            case 778 -> {
                rain(p);
                check.accept(SpellCaster.chainStatus(p).isPresent(), "manual window open");
                PlayerForms.set(p, Maofei.WICK);
                check.accept(SpellCaster.chainStatus(p).isEmpty() && SpellCaster.chainCooldown(p, STORM) > 0, "switch closes window with cooldown");
            }
            case 810 -> {
                eq(dummy.getHealth(), 500, "void has no explosion and airborne enemy cannot intercept");
                check.accept(!dummy.isOnFire() && !dummy.hasEffect(Maofei.LEGACY), "void no ignition or mark");
                dummy.discard();
                PlayerForms.set(p, Maofei.EMBERS);
                Maofei.refresh(p);
                p.setHealth(p.getMaxHealth());
                baseHealth = p.getHealth();
                IceActiveSmoke.move(p, -18, 0, 0, 0);
                dummy = IceActiveSmoke.dummy(p, -18, 4);
                Mana.set(p, 100);
                cast(p, SLASH);
                check.accept(!SpellCaster.cancel(p), "slash cannot cancel");
            }
            case 820 -> {
                eq(p.getZ(), 2, "dash distance");
                eq(p.getHealth(), baseHealth * .9, "slash health cost");
                eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1.5 * 1.35, "unarmed excludes blade");
                eq(Mana.get(p), 70, "slash mana");
                check.accept(dummy.getHealth() < 500, "slash hit");
                dummy.discard();
                PlayerForms.set(p, Maofei.WICK);
                done = true;
            }
        }
    }

    private final IceRangeChecks ranges = new IceRangeChecks();

    void prepareRange(ServerPlayer p, int index) {
        if (index == 3) {
            PlayerForms.set(p, Maofei.EMBERS);
            dummy = IceActiveSmoke.dummy(p, -18, 6);
            dummy.setNoGravity(true);
            dummy.setPos(dummy.position().add(0, .5, 0));
        }
        IceActiveSmoke.move(peer.player(), -18, index == 1 || index == 2 ? 5 : -7, 180, 0);
        int pitch = switch (index) {
            case 1 -> 4;
            case 3 -> 15;
            case 2, 4 -> 16;
            case 0 -> 64;
            default -> 56;
        };
        IceActiveSmoke.move(p, -18, 0, 0, pitch);
        Maofei.refresh(p);
        Mana.setWithOverflow(p, 800);
    }

    void selectRange(Minecraft mc, int index) {
        ranges.enable(mc);
        mc.options.setCameraType(index >= 1 && index <= 3 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
        SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + (index == 6 ? 3 : index % 3));
    }

    void verifyRange(int index) {
        var preview = SpellPreviewClient.current().orElseThrow(() -> new AssertionError("missing range " + index));
        check.accept(preview.spell() == ORDER.get(index).get(), "selected " + preview.spell().id());
        var areas = preview.areas();
        var first = areas.getFirst().indicator();
        var last = areas.getLast().indicator();
        switch (index) {
            case 0 -> check.accept(first.volume().width() == 7, "vigil 7x7");
            case 1 -> check.accept(first.radius() == 16 && preview.target() instanceof SpellTarget.EntityTarget
                    && last.shape() == SpellIndicator.Shape.TETHER, "share 16 and ally tether");
            case 2 -> check.accept(first.shape() == SpellIndicator.Shape.RING, "relay target");
            case 3 -> check.accept(first.shape() == SpellIndicator.Shape.LINE && first.radius() > 4 && first.radius() < 6
                    && last.volume().width() == 6 && last.volume().height() == 6, "flame stops at enemy with 6-cube");
            case 4 -> check.accept(first.radius() == 16 && areas.size() == 3
                    && areas.get(1).indicator().volume().width() == 8 && last.volume().width() == 6
                    && Math.abs(areas.get(1).feet().y + 60) < .01, "rain aim, ground and secondary areas");
            case 5 -> check.accept(last.shape() == SpellIndicator.Shape.CONE && last.width() == 120 && last.radius() == 3, "slash cone");
            case 6 -> {
                check.accept(first.volume().width() == 15 && last.volume().width() == 8, "ash buff and strike");
                SpellClientConfig.setShowDefaultIndicators(false);
                check.accept(SpellPreviewClient.current().isEmpty(), "range toggle hides preview");
            }
        }
    }

    void restoreRange(Minecraft mc) { ranges.restore(mc); }

    void closeRange(ServerPlayer p) {
        dummy.discard();
        p.getScoreboard().removePlayerTeam(team);
        p.server.getPlayerList().remove(peer.player());
        peer.embedded().finishAndReleaseAll();
    }

    void finish(ServerPlayer p) {
        try {
            check.accept(!p.hasEffect(Maofei.CANDLE), "candle expired");
            eq(Maofei.remaining(p),0,"natural expiry");
            eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE),20.25,"embers attack");
            eq(ModAttributes.value(p,"crit_chance"),.60,"embers crit");
            var marked = targets.stream().filter(t -> t.hasEffect(Maofei.LEGACY)).toList();
            eq(marked.size(),3,"three marked");
            check.accept(!targets.getLast().hasEffect(Maofei.LEGACY), "outside excluded");
            var t = marked.getFirst();
            float before = t.getHealth();
            Vitality.grantAbsorption(t,1,1);
            t.invulnerableTime=0;
            t.hurt(DamageHelper.source(p.level(), ModDamageTypes.FIRE, null, p, p, null),1);
            eq(before-t.getHealth(),20.25*.3*(1.1*1.24),"absorbed fire triggers once");
            check.accept(t.invulnerableTime>0,"original hit frames");
            t.invulnerableTime=0;
            before=t.getHealth();
            t.hurt(t.damageSources().generic(),2);
            eq(before-t.getHealth(),2,"non fire");
            var plain = targets.getLast();
            plain.invulnerableTime=0;
            before=plain.getHealth();
            plain.hurt(p.damageSources().playerAttack(p),2);
            eq(before-plain.getHealth(), 2+p.getMaxHealth()*.1, "melee fire");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            p.getAttribute(ModAttributes.get("critical_health")).setBaseValue(5);
            p.setHealth(8);
            p.invulnerableTime=0;
            p.hurt(p.damageSources().generic(),10);
            check.accept(Vitality.isCritical(p) && Maofei.remaining(p)==0, "critical reserve before rescue");
            p.invulnerableTime=0;
            p.hurt(p.damageSources().generic(),40);
            check.accept(p.isAlive() && PlayerForms.currentId(p).orElseThrow().equals(Maofei.WICK),"unarmed rescue");
            eq(p.getHealth(),14,"rescue health");
            eq(Maofei.remaining(p),3600,"rescue cooldown");
            check.accept(!Maofei.toggle(p),"unarmed switch rejected");
            CharacterSelection.setCharacter(p,Characters.EMPTY,true);
            check.accept(PlayerForms.currentId(p).isEmpty(),"clear role");
            eq(ModAttributes.value(p,"water_power"),2,"restore water");
            eq(ModAttributes.value(p,"dark_power"),2,"restore dark");
            eq(p.getMaxHealth(),20,"clear traces");
        } catch (Exception error) { throw new AssertionError(error); }
        finally {
            p.getScoreboard().removePlayerTeam(team);
            p.server.getPlayerList().remove(peer.player());
            peer.embedded().finishAndReleaseAll();
        }
    }
}
