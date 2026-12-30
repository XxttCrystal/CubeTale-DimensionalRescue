package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Bingtang;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;

final class BingtangReview {
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-4; }

    static void start(ServerPlayer p, BiConsumer<Boolean, String> check) {
        check.accept(Characters.selectedId(p).filter(Characters.BINGTANG::equals).isPresent(), "selected Bingtang");
        check.accept(near(p.getMaxHealth(),22) && near(Mana.max(p),160), "base HP and mana");
        for (String name : List.of("dark", "fire", "earth", "water"))
            check.accept(ModAttributes.value(p, name + "_power") == 0, "blocked " + name);
        for (var item : List.of(RescueItems.STORM_SPEAR, RescueItems.GALE_SWORD, RescueItems.EARTH_AXE,
                RescueItems.SILVER_ASH, RescueItems.DRAGON_GOD_SWORD, RescueItems.FANG_KNIFE, RescueItems.EMPRESS_STYX)) {
            var stack = item.toStack();
            stack.hurtAndBreak(5000, p, EquipmentSlot.MAINHAND);
            check.accept(!stack.isEmpty() && stack.has(DataComponents.UNBREAKABLE) && !stack.isDamageableItem()
                    && stack.getDamageValue() == 0, "unbreakable " + item.getId());
        }
        check.accept(RescueItems.DRAGON_GOD_HELMET.toStack().isDamageableItem(), "armor still damageable");
        TraceService.set(p, 18);
    }

    static void game(ServerPlayer p, BiConsumer<Boolean, String> check) {
        check.accept(near(p.getMaxHealth(),25) && near(Mana.max(p),235), "max HP and mana");
        check.accept(near(ModAttributes.value(p,"spell_power"),1.25) && near(ModAttributes.value(p,"light_power"),1.488),
                "spell and light");
        check.accept(near(ModAttributes.value(p,"healing_efficiency"),1.25)
                && near(ModAttributes.value(p,"projectile_damage_bonus"),1.5), "healing and projectile");
        party(p, check);
        p.setHealth(5);
        check.accept(Bingtang.charges(p) == 3, "exact 20 percent");
        p.heal(1);
        check.accept(!p.hasEffect(Bingtang.FIRST_AID), "anonymous healing ignored");
        p.setHealth(12.5f);
        Vitality.healFrom(p,p,1);
        check.accept(!p.hasEffect(Bingtang.FIRST_AID), "exact half");
        p.setHealth(10);
        Vitality.healFrom(p,p,4);
        check.accept(near(p.getHealth(),15) && near(ModAttributes.value(p,"healing_efficiency"),1.45)
                && near(ModAttributes.value(p,"final_damage_resistance"),.2), "aid applies after heal");
        p.removeEffect(Bingtang.FIRST_AID);
        p.setHealth(25);
        Vitality.healFrom(p,p,1);
        check.accept(near(p.getHealth(),25) && near(p.getMaxHealth(),33), "full attempts add empty HP");
        check.accept(p.hasEffect(MobEffects.HEALTH_BOOST) && p.getEffect(MobEffects.HEALTH_BOOST).getAmplifier() == 1,
                "vanilla health boost II");
        p.setHealth(p.getMaxHealth());
        Vitality.healFrom(p,p,1);
        check.accept(near(p.getMaxHealth(),33) && p.getEffect(MobEffects.HEALTH_BOOST).getDuration() == 400,
                "refresh does not stack");
        p.removeEffect(MobEffects.HEALTH_BOOST);
        check.accept(near(p.getMaxHealth(),25), "boost removal");
        p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 2, 1));
        check.accept(near(p.getMaxHealth(),35), "ordinary health boost unchanged");
        p.removeEffect(MobEffects.HEALTH_BOOST);
        p.setHealth(25);
        Vitality.healFrom(p,p,1);
        ((com.xxttcrystal.cube_tale_magic_lib.mixin.effect.MobEffectDurationAccess)
                (Object)p.getEffect(MobEffects.HEALTH_BOOST)).cubeMagic$setDuration(2);
        p.setHealth(7);
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1), p);
    }

    private static void party(ServerPlayer p, BiConsumer<Boolean, String> check) {
        var peer = IceActiveSmoke.peer(p, "MedicPeer");
        var ally = peer.player();
        var board = p.getScoreboard();
        var team = board.addPlayerTeam("medics");
        try {
            ally.setHealth(5);
            Vitality.healFrom(p, ally, 1);
            check.accept(!ally.hasEffect(Bingtang.FIRST_AID), "non-allied player excluded");
            board.addPlayerToTeam(p.getScoreboardName(), team);
            board.addPlayerToTeam(ally.getScoreboardName(), team);
            var efficiency = ally.getAttribute(ModAttributes.get("healing_efficiency"));
            efficiency.setBaseValue(0);
            Vitality.healFrom(p, ally, 4);
            check.accept(near(ally.getHealth(), 6) && !ally.hasEffect(Bingtang.FIRST_AID), "zero healing excluded");
            efficiency.setBaseValue(1);
            Vitality.healFrom(p, ally, 1);
            Vitality.healFrom(p, ally, 1);
            check.accept(near(ally.getHealth(), 8.2) && near(efficiency.getValue(), 1.2)
                    && ally.getEffect(Bingtang.FIRST_AID).getDuration() == 160, "ally first aid refresh without stacking");
            ally.setHealth(20);
            Vitality.healFrom(p, ally, 1);
            check.accept(near(ally.getMaxHealth(), 28) && near(ally.getHealth(), 20), "ally 20/20 becomes 20/28");
            ally.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 800, 2));
            ally.setHealth(ally.getMaxHealth());
            Vitality.healFrom(p, ally, 1);
            check.accept(ally.getEffect(MobEffects.HEALTH_BOOST).getAmplifier() == 2
                    && near(ally.getMaxHealth(), 32), "stronger boost retained");
        } finally {
            board.removePlayerTeam(team);
            p.server.getPlayerList().remove(ally);
            peer.embedded().finishAndReleaseAll();
        }
    }

    private static long spent;

    static void after(ServerPlayer p, BiConsumer<Boolean, String> check) {
        check.accept(p.hasEffect(Bingtang.FIRST_AID), "attributed regeneration");
        check.accept(near(p.getMaxHealth(),25) && !p.hasEffect(MobEffects.HEALTH_BOOST), "boost expiry");
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        Vitality.applyDamageHealth(p, 2, p.damageSources().fellOutOfWorld());
        check.accept(Bingtang.charges(p) == 3 && near(p.getHealth(),2), "forced damage bypass");
        p.setHealth(p.getMaxHealth());
        Mana.set(p,30);
        p.setItemInHand(InteractionHand.OFF_HAND, Items.TOTEM_OF_UNDYING.getDefaultInstance());
        p.invulnerableTime = 0;
        spent = p.level().getGameTime();
        p.hurt(p.damageSources().generic(), 1000);
        check.accept(p.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && Bingtang.charges(p)==2, "before totem");
        check.accept(near(p.getHealth(),21.25) && near(Mana.get(p),0), "exhaustion first and drain remaining mana");
        check.accept(p.hasEffect(Invulnerability.EFFECT) && p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "rescue protection");
        p.setHealth(1);
        check.accept(Bingtang.charges(p)==2, "no second charge during own invulnerability");
        p.setHealth(p.getMaxHealth());
        check.accept(!p.removeEffect(Bingtang.EXHAUSTION) && p.hasEffect(Bingtang.EXHAUSTION), "ordinary cleanse blocked");
    }

    static void second(ServerPlayer p, BiConsumer<Boolean, String> check) {
        Mana.set(p,0);
        p.setHealth(1);
        check.accept(Bingtang.charges(p)==1 && near(p.getHealth(),17.5), "zero mana and two stacks");
        p.server.getWorldData().overworldData().setGameTime(spent + 6000);
    }

    static void recharge(ServerPlayer p, BiConsumer<Boolean,String> check) {
        check.accept(Bingtang.charges(p)==2, "second use preserves first recharge deadline");
        p.setHealth(1);
        check.accept(Bingtang.charges(p)==1 && near(p.getHealth(),13.75), "three exhaustion layers");
        p.server.getWorldData().overworldData().setGameTime(spent + 12000);
    }

    static void finish(ServerPlayer p, BiConsumer<Boolean,String> check) {
        check.accept(Bingtang.charges(p)==2 && near(p.getMaxHealth(),17.5), "independent expiry and sequential recharge");
        Bingtang.refill(p);
        check.accept(Bingtang.charges(p)==3 && near(p.getMaxHealth(),17.5), "refill independent of cleanse");
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),
                "effect clear @s cube_tale_dimensional_rescue:exhaustion");
        check.accept(!p.hasEffect(Bingtang.EXHAUSTION) && near(p.getMaxHealth(),25), "operator cleanse");
    }
}
