package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_magic_content.registry.ContentSpells;
import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client.LanmaoMusic;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellPreviewClient;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellWheelScreen;
import com.xxttcrystal.cube_tale_magic_lib.item.SpellText;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.knowledge.SpellKnowledge;
import java.util.*;
import java.util.function.BiConsumer;
import net.combat_roll.api.CombatRoll;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.Music;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.scores.PlayerTeam;

import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao.*;
import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.LanmaoSkills.*;
import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.ScoreEffects.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** A local integrated-world exercise. No test hooks are present in the game module. */
final class LanmaoReview {
    interface Capture { void save(String label) throws Exception; }
    private final BiConsumer<Boolean, String> check;
    private final List<Peer> party = new ArrayList<>();
    private final List<Mob> mobs = new ArrayList<>();
    private PlayerTeam team;
    private ServerPlayer ice, high, low;
    private Mob one, two;
    private net.minecraft.world.entity.decoration.ItemFrame display;
    private net.minecraft.world.entity.item.ItemEntity dropped;
    private final IceRangeChecks indicators = new IceRangeChecks();
    private static final boolean LOOP = Boolean.getBoolean("cubetale.lanmaoLoop");
    private static final int EXIT = LOOP ? 4240 : 2520;
    private final List<Long> starts = new ArrayList<>();
    private int cursor, settings;
    private boolean heard;
    private volatile boolean ready;
    volatile boolean done;
    private volatile int t;
    private final Music theme = new Music(ScoreSound.THEME, 0, 0, true);

    LanmaoReview(BiConsumer<Boolean,String> check) { this.check = check; }
    private void ok(boolean result, String label) { check.accept(result, t + " " + label); }
    private void eq(double actual, double expected, String label) {
        ok(Math.abs(actual - expected) < .005, label + " = " + actual + " (expected " + expected + ")");
    }
    private void cast(ServerPlayer p, Holder<Spell> spell) {
        var result = SpellCaster.cast(p, spell, CastSource.PLAYER);
        ok(result.succeeded(), spell.value().id().getPath() + " " + result.failure());
    }
    private void curtain(ServerPlayer p) {
        var result = SpellCaster.castChain(p, CURTAIN, CastSource.PLAYER);
        ok(result.succeeded(), "finale " + result.failure());
    }
    private boolean use(ServerPlayer p, boolean shift) {
        p.setShiftKeyDown(shift);
        boolean used = p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND).getResult().consumesAction();
        p.setShiftKeyDown(false);
        return used;
    }
    private List<MusicNote> notes(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(MusicNote.class, p.getBoundingBox().inflate(55),
                note -> !note.isRemoved() && note.getOwner() == p);
    }
    private void set(ServerPlayer p, int units) {
        p.setData(MELODY, units);
        restore(p);
    }
    private void clear(ServerPlayer p) {
        mobs.forEach(Mob::discard);
        mobs.clear();
        notes(p).forEach(MusicNote::discard);
    }
    private Mob target(ServerPlayer p, double x, double z) {
        var mob = dummy(p, x, z);
        mobs.add(mob);
        return mob;
    }
    private ServerPlayer partner(ServerPlayer p, String name, int health) {
        var support = peer(p, name);
        party.add(support);
        var ally = support.player();
        p.getScoreboard().addPlayerToTeam(ally.getScoreboardName(), team);
        ally.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        ally.setHealth(health);
        return ally;
    }

    void start(ServerPlayer p) {
        ok(owner(p) && PlayerForms.currentId(p).filter(LIGHT::equals).isPresent(), "selected in light");
        ok(p.getMainHandItem().is(RescueItems.LIUFENG.get()), "issued Liufeng");
        eq(melody(p), 1000, "initial melody");
        eq(p.getAttributeValue(Attributes.MOVEMENT_SPEED), p.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)*1.15, "speed");
        eq(p.getAttributeValue(CombatRoll.Attributes.COUNT.entry), p.getAttributeBaseValue(CombatRoll.Attributes.COUNT.entry)+1,"roll");
        eq(p.getAttributeValue(CombatRoll.Attributes.DISTANCE.entry), p.getAttributeBaseValue(CombatRoll.Attributes.DISTANCE.entry)*1.1,"roll distance");
        eq(ModAttributes.value(p,"dodge_chance"),.1,"dodge");
        eq(ModAttributes.value(p,"armor_penetration"),6,"flat penetration");
        eq(ModAttributes.value(p,"final_damage_multiplier"),1.35,"cap");
        eq(factor(p,false),1.3,"base factor");
        ok(CharacterSkills.available(p).equals(ORDER.stream().map(Holder::value).toList()),"all 5 slots in order");
        p.serverLevel().getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false,p.server);
        TraceService.set(p,16);
        move(p,0,0,0,1);
    }

    private void setting(Minecraft mc, boolean value) {
        OptionsList list = (OptionsList) mc.screen.children().stream().filter(OptionsList.class::isInstance).findFirst().orElseThrow();
        list.setScrollAmount(list.getMaxScroll());
        String label = Component.translatable(LanmaoMusic.KEY).getString();
        List<? extends net.minecraft.client.gui.components.events.ContainerEventHandler> rows = list.children();
        var button = rows.stream().flatMap(row -> row.children().stream())
                .filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(b -> b.getMessage().getString().contains(label)).findFirst().orElseThrow();
        if (LanmaoMusic.selected() != value) button.onPress();
        ok(LanmaoMusic.selected() == value, "local Music & Sounds switch " + value);
    }

    void hear(net.minecraft.client.resources.sounds.SoundInstance sound) {
        if (sound.getLocation().equals(ScoreSound.THEME.getId())) starts.add(System.nanoTime());
    }

    private void wheel(Minecraft mc, int index, String expected) {
        var slots = ActiveSpellSlots.visible(mc.player);
        var menu = new SpellWheelScreen(null, slots, ActiveSpellSlots.selected(mc.player));
        mc.setScreen(menu);
        menu.forceHover(slots.indexOf(ActiveSpellSlots.CHARACTER_START + index));
        String label = SpellText.mana(ORDER.get(index).get(), SpellText.Scale.of(mc.player), 1).getString();
        ok(label.contains(expected), "wheel " + label);
    }

    private void preview(int index) {
        var preview = SpellPreviewClient.current().orElseThrow(() -> new AssertionError("no area " + index));
        ok(preview.spell() == ORDER.get(index).get(), "selected act " + (index + 1));
        var list = preview.areas();
        var first = list.getFirst().indicator();
        switch (index) {
            case 0 -> ok(first.shape()==SpellIndicator.Shape.CONE && first.width()==56 && first.radius()==20, "fan cone");
            case 1 -> ok(first.shape()==SpellIndicator.Shape.LINE && first.radius()==32, "giant path");
            case 2 -> ok(first.radius()==10 && list.getLast().indicator().radius()==16, "seek and cadence rings");
            case 3 -> ok(first.shape()==SpellIndicator.Shape.RING && first.radius()<1, "echo");
            case 4 -> ok(first.radius()==16, "performance ring");
        }
    }

    void client(Minecraft mc, Capture capture) throws Exception {
        if (!ready) {
            if (!present(mc.player)) return;
            switch (++settings) {
                case 1 -> mc.setScreen(new SoundOptionsScreen(null, mc.options));
                case 3 -> setting(mc, true);
                case 8 -> capture.save("music-settings");
                case 10 -> {
                    mc.screen.onClose();
                    SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START);
                    ready = true;
                }
            }
            return;
        }
        if (mc.getMusicManager().isPlayingMusic(theme)) heard = true;
        while (cursor < t) {
            switch (++cursor) {
                case 6 -> capture.save("ice-link");
                case 15 -> capture.save("creation-upper");
                case 37 -> {
                    ok(heard, "vanilla MusicManager selected the supplied recording");
                    capture.save("melody-35");
                }
                case 39 -> wheel(mc,0,"+10%");
                case 43 -> capture.save("wheel-gain");
                case 46, 65, 477 -> mc.setScreen(null);
                case 54 -> capture.save("creation-lower");
                case 58 -> wheel(mc,0,"15%");
                case 63 -> capture.save("wheel-cost");
                case 66 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + 1);
                case 89 -> capture.save("giant");
                case 140 -> capture.save("dark-form");
                case 195 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                case 218 -> capture.save("echo");
                case 275 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + 2);
                case 309 -> capture.save("ascent");
                case 321 -> capture.save("ascent-seek");
                case 379 -> capture.save("echo-light");
                case 425 -> {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + 4);
                }
                case 467 -> capture.save("finale");
                case 469 -> wheel(mc,4,Component.translatable("melody.cube_tale_dimensional_rescue.burst").getString());
                case 474 -> capture.save("wheel-burst");
                case 490 -> capture.save("finale-note");
                case 566 -> capture.save("light-performance");
                case 666 -> capture.save("dark-performance");
                case 745 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                case 776 -> capture.save("duet");
                case 901 -> capture.save("sustained");
                case 1640 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
                case 1698 -> capture.save("cadenza");
                case 1790 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                case 1897 -> capture.save("curtain-call");
                case 1929 -> capture.save("exhaustion");
                case 1958 -> {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                }
                case 1966 -> {
                    capture.save("liufeng-inventory");
                    mc.setScreen(null);
                    mc.options.hideGui = true;
                }
                case 1979,1990,2001,2012 -> capture.save("liufeng-display-" + cursor);
                case 2020 -> {
                    mc.options.hideGui = false;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                }
                case 2035 -> capture.save("liufeng-front");
                case 2050 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
                case 2230, 2250, 2270, 2290, 2310 -> {
                    indicators.enable(mc);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + (cursor - 2230)/20);
                }
                case 2244, 2264, 2284, 2304, 2324 -> {
                    int index=(cursor-2244)/20;
                    preview(index);
                    capture.save("range-" + (index+1));
                }
                case 2330 -> indicators.restore(mc);
                case 2410 -> capture.save("liufeng-hand");
            }
            switch (cursor - EXIT) {
                case -10 -> {
                    if (LOOP) {
                        ok(starts.size()==2,"one full playback and repeat " + starts.size());
                        if (starts.size()>=2) {
                            double seconds=(starts.get(1)-starts.getFirst())/1e9;
                            ok(seconds>198 && seconds<205,"same stream replay interval = "+seconds);
                        }
                    }
                }
                case 29 -> ok(!LanmaoMusic.selected() && !mc.getMusicManager().isPlayingMusic(theme), "last performer left and restored situational music");
                case 49 -> ok(LanmaoMusic.selected() && mc.getMusicManager().isPlayingMusic(theme), "another player alone can start the track");
            }
        }
        if (t >= EXIT+59) {
            switch (++settings) {
                case 11 -> mc.setScreen(new SoundOptionsScreen(null, mc.options));
                case 13 -> setting(mc,false);
                case 16 -> mc.screen.onClose();
                case 24 -> {
                    ok(!mc.getMusicManager().isPlayingMusic(theme), "music disabled while performer remained in play");
                    done = true;
                }
            }
        }
    }

    void server(ServerPlayer p) throws Exception {
        if (!ready || done || p == null) return;
        for (var peer : party) peer.player().doTick();
        ++t;
        switch (t) {
            case 1 -> {
                eq(TraceService.balance(p),0,"trace wallet");
                eq(p.getAttributeValue(CombatRoll.Attributes.COUNT.entry),p.getAttributeBaseValue(CombatRoll.Attributes.COUNT.entry)+2,"full rolls");
                eq(ModAttributes.value(p,"light_power"),1.75,"converted light");
                eq(ModAttributes.value(p,"dark_power"),1.5,"base dark");
                eq(ModAttributes.value(p,"spell_power"),1.45,"all traces");
                eq(factor(p,false),3.29875,"light constant");
                eq(factor(p,true),3.29875,"echo excludes transferred bonuses");
                p.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
                p.getAttribute(ModAttributes.get("mana_cost_multiplier")).setBaseValue(1.7);
                Mana.set(p,50);
                SpellKnowledge.learn(p,ContentSpells.HEALING.getId(),SpellKnowledge.LearnSource.COMMAND);
                ok(!SpellCaster.cast(p,ContentSpells.HEALING,CastSource.PLAYER).succeeded()
                        && !SpellCaster.cast(p,ContentSpells.HEALING,CastSource.API).succeeded(), "no paid generic magic");
                Mana.set(p,10);
                set(p,325);
                eq(ModAttributes.value(p,"final_damage_multiplier"),1.1625,"continuous passive at 32.5%");
                team = p.getScoreboard().addPlayerTeam("ensemble");
                p.getScoreboard().addPlayerToTeam(p.getScoreboardName(),team);
                ice = partner(p,"IceLink",50);
                CharacterSelection.setCharacter(ice, Characters.ICE, true);
                ice.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
                Mana.setWithOverflow(ice,445);
                move(ice,0,8,180,0);
                cast(ice,IceSkills.CHAIN);
                eq(Mana.get(ice),390,"chain spell paid 55");
            }
            case 8 -> {
                eq(ice.getZ()-p.getZ(),1.35,"Frost Chain pulled Lanmao");
                eq(Mana.get(p),10,"Lanmao mana did not increase");
                eq(Mana.get(ice),390,"Ice did not divide remaining mana");
                eq(melody(p),332,"only seven passive melody ticks");
                ok(IcePassives.layers(p)==1 && p.getAbsorptionAmount()>0,"chain shield and absorption preserved");
                CharacterSelection.setCharacter(ice,Characters.EMPTY,true);
                ice.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
                ice.setHealth(40);
                move(ice,-6,6,180,0);
                move(p,0,0,0,3);
                set(p,348);
            }
            case 10 -> {
                eq(ActiveSpellSlots.selected(p), ActiveSpellSlots.CHARACTER_START,"server slot one");
                eq(melody(p),350,"exact boundary");
                cast(p,CREATE);
                eq(melody(p),200,"high creation spends 15%");
                eq(notes(p).size(),12,"12 separate notes");
                var charges=SpellCaster.charges(p,CREATE);
                ok(charges.current()==2 && charges.rechargeTotal()==160 && charges.intervalRemaining()==40,"three charges, 8s recovery and 2s interval "+charges);
                ok(!SpellCaster.cast(p,CREATE,CastSource.PLAYER).succeeded(),"fan interval enforced");
            }
            case 30 -> {
                eq(melody(p),220,"2% per second independent of mana");
                eq(Mana.get(p),10,"blue pool unchanged");
            }
            case 50 -> {
                set(p,349);
                cast(p,CREATE);
                eq(notes(p).size(),8,"8 separate notes");
                eq(melody(p),449,"34.9% low creation +10%");
            }
            case 82 -> {
                set(p,0);
                ok(!SpellCaster.cast(p,GATHER,CastSource.PLAYER).succeeded(),"zero giant blocked");
                ok(!SpellCaster.cast(p,ASCENT,CastSource.PLAYER).succeeded(),"unpaid channel blocked");
                one=target(p,0,5);
                two=target(p,0,8);
                move(ice,0,11,180,0);
                ice.setHealth(40);
                set(p,175);
                cast(p,GATHER);
                eq(melody(p),0,"17.5% giant used all");
                eq(SpellCaster.cooldown(p,GATHER),240,"giant cooldown");
            }
            case 109 -> {
                eq(500-one.getHealth(), 35*3.29875,"first pierced target launch snapshot");
                eq(500-two.getHealth(), 35*3.29875,"second pierced target");
                eq(ice.getHealth(),49,"light giant ally, 6 x 1.5");
                clear(p);
                move(ice,0,6,180,0);
                ice.setHealth(20);
            }
            case 121 -> {
                Mana.setWithOverflow(p,Mana.max(p)+25);
                set(p,502);
                ok(use(p,false) && !use(p,false) && weaponTicks(p,false)==40,"2s weapon cooldown");
                ok(use(p,true) && !use(p,true) && weaponTicks(p,true)==160,"independent 8s switch");
                ok(dark(p),"entered dark");
                eq(Mana.get(p),Mana.max(p)+25,"swap retained a pre-existing mana surplus");
                Mana.set(p,10);
                eq(ModAttributes.value(p,"dark_power"),1.75,"converted dark");
                eq(ModAttributes.value(p,"light_power"),1.5,"light stripped on swap");
                eq(factor(p,false),3.29875,"opposite factor independent");
            }
            case 136 -> {
                eq(ice.getHealth(),24.5,"light projectile keeps its melody in flight");
                eq(melody(p),547,"single weapon refund + passive");
                move(ice,5,4,180,0);
                one=target(p,0,1.6);
                move(p,0,0,0,9);
            }
            case 162 -> {
                set(p,700);
                ok(use(p,false),"dark note");
            }
            case 166 -> {
                eq(500-one.getHealth(),8*3.29875*1.35,"dark direct damage");
                var stop=one.getEffect(STASIS);
                ok(stop!=null && stop.getAmplifier()==0 && stop.getDuration()>=95,"first stasis +5s "+stop);
                eq(one.getAttributeValue(Attributes.MOVEMENT_SPEED),one.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)*.92,"-8% speed");
                cast(p,CREATE);
            }
            case 175 -> {
                var stop=one.getEffect(STASIS);
                ok(stop!=null && stop.getAmplifier()==3 && stop.getDuration()<=240 && stop.getDuration()>=230,"4 stacks, 12s cap "+stop);
                one.setHealth(500);
                move(p,0,0,0,2);
                move(ice,0,5,180,0);
                ice.setHealth(10);
            }
            case 205 -> {
                SpellCaster.setCooldown(p,GATHER,0);
                cast(p,POLYPHONY);
                eq(echoTicks(p),240,"12s echo");
                eq(SpellCaster.cooldown(p,POLYPHONY),600,"echo cooldown");
                set(p,610);
                cast(p,GATHER);
                eq(melody(p),310,"only caster spends");
            }
            case 212 -> ok(notes(p).stream().noneMatch(MusicNote::echo),"no premature replay");
            case 213 -> {
                var list=notes(p);
                ok(list.stream().filter(MusicNote::echo).count()==1 && list.stream().anyMatch(x->x.echo()&&x.giant()&&!x.dark()),"one opposite piercing replay at 0.4s");
            }
            case 228 -> {
                ok(!one.hasEffect(STASIS) && one.hasEffect(ContentEffects.STUN) && one.hasEffect(DISSONANCE),"four-stack chord stunned and consumed all");
                eq(ModAttributes.value(one,"final_damage_resistance"),-.15,"5s chord vulnerability");
                eq(melody(p),383,"two chord targets, one +5% refund, no echo costs");
                eq(ice.getHealth(),10+6+6*.6*1.5+5*1.5,"ally echo 60% + light chord");
                eq(ice.getAbsorptionAmount(),6,"chord absorption");
                var buff=ice.getEffect(CONCERTO);
                ok(buff!=null && buff.getAmplifier()==2 && buff.getDuration()>88,"concerto III "+buff);
                eq(ice.getAttributeValue(Attributes.ATTACK_DAMAGE),ice.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)+3,"concerto attack");
                eq(ModAttributes.value(ice,"physical_damage_resistance"),.15,"concerto physical resistance");
                eq(ModAttributes.value(ice,"final_damage_multiplier"),1.15,"concerto final damage");
                ok(use(p,false),"echoed weapon");
            }
            case 246 -> {
                eq(melody(p),431,"echo grants no weapon energy, same target chord on 2s cooldown");
                clear(p);
                move(ice,4,5,180,0);
            }
            case 292 -> {
                ok(use(p,true) && !dark(p),"echo follows form swap");
                eq(ModAttributes.value(p,"light_power"),1.75,"repeat conversion no accumulation");
                ice.removeEffect(CONCERTO);
                ice.setHealth(80);
                high=partner(p,"Alto",50);
                low=partner(p,"Bass",10);
                move(high,-4,5,180,0);
                move(low,3,-4,0,0);
                for (int i=0;i<9;i++) {
                    double a=(i+.5)*Math.TAU/9;
                    target(p,8.75*Math.cos(a),8.75*Math.sin(a));
                }
            }
            case 302 -> {
                set(p,700);
                cast(p,ASCENT);
                eq(melody(p),670,"first channel beat");
                eq(notes(p).size(),10,"channel target cap 8 + 2");
            }
            case 313 -> ok(notes(p).stream().anyMatch(n->n.echo() && n.dark()),"dark tracking echo follows light");
            case 327 -> {
                eq(ice.getHealth(),80,"higher health third ally skipped");
                ok(low.getHealth()>10 && high.getHealth()>50,"two hurt allies selected");
                ok(mobs.stream().filter(m->m.getHealth()<500).count()==8,"eight enemies struck");
                var channel = SpellCaster.activeCast(p).orElseThrow();
                ok(SpellCaster.cancel(p, channel.castId()), "channel stopped at 1.25s");
                var buff=ice.getEffect(CONCERTO);
                ok(buff!=null && buff.getAmplifier()==1 && buff.getDuration()==40,"ceil channel grants 2s concerto II "+buff);
                eq(SpellCaster.cooldown(p,ASCENT),240,"channel cooldown begins on stop");
                clear(p);
                move(high,20,0,0,0);
                move(low,-20,0,0,0);
            }
            case 441 -> {
                move(p,0,0,0,-20);
                ok(use(p,false),"shot just before echo expiry");
            }
            case 451 -> {
                ok(notes(p).stream().anyMatch(MusicNote::echo),"last echo after regular expiration");
                clear(p);
                move(p,0,0,0,3);
                eq(echoTicks(p),0,"echo expired");
                ice.removeEffect(CONCERTO);
                ice.setHealth(30);
                ice.setAbsorptionAmount(0);
                ice.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,700));
                ice.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,700));
                one=target(p,7,6);
                two=target(p,0,7);
            }
            case 460 -> {
                set(p,799);
                ok(!SpellCaster.castChain(p,CURTAIN,CastSource.PLAYER).succeeded(),"79.9% rejected");
                set(p,800);
                curtain(p);
                eq(melody(p),800,"80% sufficient, no debit");
                eq(finaleTicks(p),1200,"60 second first act");
                eq(uses(p),1,"first round counted");
            }
            case 485 -> {
                ok(use(p,false),"finale right click");
                var list=notes(p);
                ok(list.size()==1 && list.getFirst().finale(),"red note");
                if (!list.isEmpty()) eq(list.getFirst().getDeltaMovement().length(),.92*1.5,"+50% speed");
            }
            case 495 -> {
                ok(two.getHealth()<500-8*3.29875*1.35-.5 && notes(p).size()==1,"extra damage and piercing on contact");
                two.discard();
            }
            case 561 -> {
                eq(ice.getHealth(),42,"5s light performance");
                eq(ice.getAbsorptionAmount(),6,"fills to six");
                ok(ice.hasEffect(MobEffects.WEAKNESS)^ice.hasEffect(MobEffects.DIG_SLOWDOWN),"cleanse exactly one effect");
                eq(one.getHealth(),500,"light solo no damage");
                ok(use(p,true) && dark(p),"switch to dark mid finale");
            }
            case 661 -> {
                eq(500-one.getHealth(),20*3.29875*1.35,"dark performance");
                eq(ModAttributes.value(one,"light_damage_resistance"),-.15,"light vulnerability");
                eq(ModAttributes.value(one,"dark_damage_resistance"),-.15,"dark vulnerability");
                var stop=one.getEffect(STASIS);
                ok(stop!=null && stop.getAmplifier()==1,"two stasis layers");
                eq(ice.getHealth(),42,"no dark solo healing");
                Vitality.grantAbsorption(ice,10,10);
                SpellCaster.setCooldown(p,POLYPHONY,0);
                cast(p,POLYPHONY);
            }
            case 761 -> {
                eq(ice.getHealth(),54,"echo simultaneously plays light");
                eq(ice.getAbsorptionAmount(),10,"keep higher absorption");
                ok(one.getHealth()<330,"echo simultaneously plays dark");
                ok(!ice.hasEffect(MobEffects.WEAKNESS) && !ice.hasEffect(MobEffects.DIG_SLOWDOWN),"second cleanse");
                clear(p);
                move(ice,0,14,180,0);
                var boss = target(p,12,0);
                boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                boss.setHealth(1000);
            }
            case 920 -> {
                set(p,1000);
                cast(p,ASCENT);
            }
            case 1521 -> {
                ok(!SpellCaster.isCasting(p),"natural 30s channel stopped");
                eq(melody(p),701,"30 payments with 2%/s income");
                var buff=ice.getEffect(CONCERTO);
                ok(buff!=null && buff.getAmplifier()==1 && buff.getDuration()>=596,"30s concerto II "+buff);
            }

            case 1654 -> {
                one=target(p,7,2);
                move(ice,0,7,180,0);
                ice.setHealth(12);
            }
            case 1662 -> {
                ok(finaleTicks(p)==0 && restTicks(p)==0 && melody(p)>0,"normal finish, no exhaustion");
                ok(SpellCaster.chainCooldown(p,CURTAIN)>0 && !SpellCaster.castChain(p,CURTAIN,CastSource.PLAYER).succeeded(),
                        "360s cooldown persists independently of combat reset");
                eq(uses(p),1,"combat kept alive by repeated hostile hits");
                SpellCaster.setChainCooldown(p,CURTAIN,0);
                set(p,900);
                curtain(p);
                eq(uses(p),2,"second and last round in battle");
            }
            case 1664 -> {
                cast(p,CREATE);
                cast(p,GATHER);
                SpellCaster.setCooldown(p,ASCENT,0);
                cast(p,ASCENT);
            }
            case 1687 -> {
                var channel = SpellCaster.activeCast(p).orElseThrow();
                ok(SpellCaster.cancel(p, channel.castId()), "stop only Ascent");
                ok(SpellCaster.chainStatus(p).filter(s -> s.chain().is(CURTAIN.getId())).isPresent()
                        && SpellCaster.cooldown(p,ASCENT)>0, "manual finale survives stopping an intervening channel");
            }
            case 1690 -> {
                ok(melody(p)<800,"spending below threshold during first segment");
                curtain(p);
                ok(burst(p) && echoTicks(p)==200 && finaleTicks(p)==200,"full 10s release with free echo");
                eq(melody(p),800,"lock 80");
                ok(SpellCaster.charges(p,CREATE).current()==3 && SpellCaster.charges(p,CREATE).intervalRemaining()==0
                        && SpellCaster.cooldown(p,GATHER)==0 && SpellCaster.cooldown(p,ASCENT)==0,"1 to 3 refreshed");
                eq(SpellCaster.chainCooldown(p,CURTAIN),7200,"360s chain cooldown");
                ok(use(p,false) && !use(p,false) && weaponTicks(p,false)==4,"burst shot 0.2s");
                cast(p,CREATE);
                eq(melody(p),800,"spending cannot change 80%");
                p.setHealth(0);
                eq(p.getHealth(),1,"1 HP clamp");
                p.setHealth(7);
                eq(IcePassives.layers(p),1,"shield retained from the earlier rescue");
                p.hurt(p.damageSources().generic(), 1000);
                eq(IcePassives.layers(p),0,"ice shield intercepts the first lethal hit");
                eq(p.getHealth(),7,"ice shield acts before the last-HP guard");
            }
            case 1694 -> ok(use(p,false),"next 0.2s shot ready");
            case 1710 -> {
                clear(p);
                ice.setHealth(10);
                ice.removeAllEffects();
                ice.setAbsorptionAmount(0);
                move(ice,0,5,180,0);
                one=target(p,5,2);
            }
            case 1716 -> {
                // Wait for both the four-tick ice ward and ordinary hurt immunity to expire.
                p.hurt(p.damageSources().generic(), 1000);
                eq(p.getHealth(),1,"lethal damage with no ice shield leaves 1 HP");
                ok(p.isAlive() && !Vitality.isCritical(p) && !com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue.downed(p),
                        "no critical debt or rescue during release");
            }
            case 1732 -> {
                eq(ice.getHealth(),22,"first 2s release performance");
                ok(one.hasEffect(NOCTURNE),"dark part of release");
                eq(melody(p),800,"release steady");
            }
            case 1771 -> eq(ice.getHealth(),34,"second 2s release performance");
            case 1887 -> {
                clear(p);
                one=target(p,5,2);
                ice.setHealth(12);
                move(p,0,0,0,-25);
                ok(use(p,false),"last volley");
                ok(!notes(p).isEmpty(),"unspent notes before return");
            }
            case 1891 -> {
                ok(!burst(p) && echoTicks(p)==0 && notes(p).isEmpty(),"all notes recalled and echo removed");
                eq(melody(p),0,"empty after release");
                eq(restTicks(p),199,"10s exhaustion");
                ok(one.getHealth()<240,"paired 40 + 40 finale damage");
                var buff=ice.getEffect(CONCERTO);
                ok(buff!=null && buff.getAmplifier()==2 && buff.getDuration()>=598,"30s concerto III "+buff);
                eq(ice.getHealth(),44,"last duet + 20 health in dark");
                move(p,0,0,0,3);
                cast(p,CREATE);
                eq(melody(p),0,"low fan cannot bypass exhaustion");
            }
            case 1920 -> {
                eq(melody(p),0,"no passive regeneration or chord during rest");
                ok(use(p,false),"weapon usable during rest");
            }
            case 1934 -> eq(melody(p),0,"all recovery blocked, including weapon");
            case 1954 -> {
                clear(p);
                move(ice,10,6,180,0);
                move(p,0,0,0,15);
                var level=p.serverLevel();
                var pos=p.blockPosition().offset(-1,1,2);
                level.setBlockAndUpdate(pos.south(),net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                display = new net.minecraft.world.entity.decoration.ItemFrame(level,pos,net.minecraft.core.Direction.NORTH);
                display.setItem(RescueItems.LIUFENG.toStack());
                ok(level.addFreshEntity(display),"Liufeng display frame");
                dropped = new net.minecraft.world.entity.item.ItemEntity(level,p.getX()+.52,p.getY()+.1,p.getZ()+2.22,
                        RescueItems.LIUFENG.toStack(),0,0,0);
                dropped.setNeverPickUp();
                ok(level.addFreshEntity(dropped),"Liufeng ground pose");
            }
            case 2016 -> {
                display.discard();
                dropped.discard();
                p.serverLevel().removeBlock(p.blockPosition().offset(-1,1,3),false);
                move(p,0,0,0,0);
            }
            case 2091 -> {
                ok(restTicks(p)==0 && melody(p)>0 && melody(p)<=2,"natural recovery resumes");
                eq(Mana.get(p),10,"original mana preserved");
                set(p,1000);
                int cd=SpellCaster.chainCooldown(p,CURTAIN);
                SpellCaster.setChainCooldown(p,CURTAIN,0);
                ok(uses(p)==2 && !SpellCaster.castChain(p,CURTAIN,CastSource.PLAYER).succeeded(),"third round blocked even with cooldown cleared");
                SpellCaster.setChainCooldown(p,CURTAIN,cd);
                clear(p);
            }
            case 2221 -> {
                eq(uses(p),0,"15s combat inactivity forgiven");
                ok(SpellCaster.chainCooldown(p,CURTAIN)>6000,"cooldown not forgiven");
                SpellCaster.clearCooldowns(p);
                move(ice,-8,-6,0,0);
                move(p,0,0,0,48);
            }
            case 2332 -> {
                move(p,0,0,0,3);
                set(p,30);
                cast(p,ASCENT);
            }
            case 2353 -> {
                ok(!SpellCaster.isCasting(p) && melody(p)==21,"channel stopped when it could not fund its next beat");
                set(p,715);
                move(ice,0,7,180,0);
                ice.setHealth(25);
                ice.getAttribute(ModAttributes.get("healing_efficiency")).setBaseValue(1.5);
                ok(use(p,true) && use(p,false),"switch and fire");
            }
            case 2364 -> {
                eq(ice.getHealth(),25+3*1.5*1.5,"light and recipient healing multiply once each");
                move(ice,5,4,180,0);
                move(p,0,0,0,0);
            }
            case 2412 -> {
                // A slow red note intersects this target for multiple ticks. Take bonuses off the
                // player immediately after launch, so the first hit must use the saved snapshot.
                set(p,1000);
                curtain(p);
                move(p,0,0,0,3);
                one=target(p,0,5);
                p.setHealth(6);
                var bonus=p.getAttribute(ModAttributes.get("projectile_damage_bonus"));
                var velocity=p.getAttribute(ModAttributes.get("projectile_velocity_multiplier"));
                var crit=p.getAttribute(ModAttributes.get("crit_chance"));
                var steal=p.getAttribute(ModAttributes.get("life_steal"));
                bonus.setBaseValue(1.25);
                velocity.setBaseValue(.2);
                crit.setBaseValue(1);
                steal.setBaseValue(2);
                ok(use(p,false),"slow contact shot");
                eq(notes(p).getFirst().getDeltaMovement().length(),.92*1.5*.2,"velocity applied exactly once");
                bonus.setBaseValue(1);
                velocity.setBaseValue(1);
                crit.setBaseValue(0);
                steal.setBaseValue(0);
                set(p,430);
            }
            case 2428,2429,2430,2432,2436 -> {
                int contacts = t>=2432 ? 3 : t>=2430 ? 2 : 1;
                eq(500-one.getHealth(),(8*1.25*1.5+contacts)*3.29875*1.35,"primary crit once and contact every two ticks");
                eq(p.getHealth(),8,"flat life steal only on the direct hit");
                eq(melody(p),430+(t-2412)+30,"weapon refunds only on initial contact");
            }
            case 2440 -> {
                clear(p);
                move(ice,0,5,180,0);
                ice.setHealth(10);
                ice.getAttribute(ModAttributes.get("healing_efficiency")).setBaseValue(1);
            }
            case 2453 -> {
                var velocity=p.getAttribute(ModAttributes.get("projectile_velocity_multiplier"));
                velocity.setBaseValue(.2);
                ok(use(p,false),"continued contact on an ally");
                velocity.setBaseValue(1);
            }
            case 2478 -> {
                eq(ice.getHealth(),10+(3+.5*2)*1.5,"one initial heal and two contact heals");
                eq(Mana.get(p),10,"no conversion to mana on hit");
            }
        }
        switch (t - EXIT) {
            case 0 -> {
                CharacterSelection.setCharacter(p,Characters.EMPTY,true);
                ok(!owner(p) && !dark(p) && PlayerForms.currentId(p).isEmpty(),"leave form and role");
                eq(ModAttributes.value(p,"final_damage_multiplier"),1,"passive removed");
                ok(finaleTicks(p)==0 && SpellCaster.chainStatus(p).isEmpty() && notes(p).isEmpty(),
                        "removing the role clears open finale, projectiles and manual continuation");
            }
            case 34 -> CharacterSelection.setCharacter(ice,Characters.LANMAO,true);
        }
    }
}
