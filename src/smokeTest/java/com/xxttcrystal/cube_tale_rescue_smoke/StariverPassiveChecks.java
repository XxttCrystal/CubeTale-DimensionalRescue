package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.DamageHelper;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModDamageTypes;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class StariverPassiveChecks {
    private final BiConsumer<String, Boolean> check;
    private boolean heldAt99, lostAt100;
    volatile boolean expired;

    StariverPassiveChecks(BiConsumer<String, Boolean> check) { this.check = check; }

    private void near(String label, double actual, double expected) {
        check.accept(label + ": " + actual + " vs " + expected, Math.abs(actual - expected) < 1e-5);
    }
    private void cast(ServerPlayer player, Holder<Spell> skill) {
        var result = SpellCaster.cast(player, skill, CastSource.API);
        check.accept("test cast resolved: " + skill.getRegisteredName() + " " + result.failure(), result.succeeded());
    }
    private boolean stance(ServerPlayer player, Weapon weapon) { return StariverPassives.weapon(player).orElse(null) == weapon; }

    void start(ServerPlayer player) {
        cast(player, StariverTestSkills.NEXT);
        check.accept("non-Stariver cannot acquire stance or guard",StariverPassives.weapon(player).isEmpty() && !StariverPassives.guarded(player));
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), "character set " + Characters.STARIVER + " force");
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.items.size(); slot++) inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        var spear = RescueItems.STORM_SPEAR.toStack();
        spear.set(DataComponents.CUSTOM_NAME, Component.literal("saved spear"));
        spear.setDamageValue(17);
        inventory.setItem(inventory.selected, spear);
        Mana.set(player, 0);
        check.accept("unpaid cast does not rotate, arm guard or grant boon", !SpellCaster.cast(player, StariverTestSkills.CURRENT, CastSource.API).succeeded()
                && stance(player, Weapon.SPEAR) && !StariverPassives.guarded(player) && !StariverPassives.hasEffect(player, Weapon.SPEAR));
        Mana.set(player, Mana.max(player));
        cast(player, StariverTestSkills.CURRENT);
        check.accept("current-first skill grants spear boon, generates sword and rotates", stance(player, Weapon.SWORD)
                && inventory.getSelected().is(RescueItems.GALE_SWORD) && StariverPassives.hasEffect(player, Weapon.SPEAR) && !StariverPassives.hasEffect(player, Weapon.SWORD));
        near("spear cooldown multiplier", ModAttributes.value(player,"cooldown_multiplier"), .85);
        near("spear lightning power", ModAttributes.value(player,"lightning_power"), 1.20);
        player.setInvulnerable(true);
        check.accept("rejected damage preserves guard", !player.hurt(player.damageSources().generic(), 10) && StariverPassives.guarded(player));
        player.setInvulnerable(false);
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        float health = player.getHealth();
        player.hurt(player.damageSources().generic(), 10);
        near("guard reduces accepted 10 to 7", health-player.getHealth(), 7);
        check.accept("accepted hit consumes guard", !StariverPassives.guarded(player));
        player.invulnerableTime = 0;
        health = player.getHealth();
        player.hurt(player.damageSources().generic(), 10);
        near("unguarded second hit deals full 10", health-player.getHealth(), 10);
        player.setHealth(player.getMaxHealth());
        cast(player, StariverTestSkills.NEXT);
        check.accept("other rotating skill uses sword boon and draws axe", stance(player, Weapon.AXE)
                && inventory.getSelected().is(RescueItems.EARTH_AXE) && StariverPassives.hasEffect(player, Weapon.SWORD) && !StariverPassives.hasEffect(player, Weapon.AXE));
        cast(player, StariverTestSkills.NEXT);
        check.accept("axe wraps to spear with original name and durability at full inventory", stance(player, Weapon.SPEAR)
                && inventory.getSelected().is(RescueItems.STORM_SPEAR) && inventory.getSelected().getHoverName().getString().equals("saved spear") && inventory.getSelected().getDamageValue()==17);
        var sword = RescueItems.GALE_SWORD.toStack();
        sword.setDamageValue(23);
        inventory.setItem(12, sword);
        cast(player, StariverTestSkills.FIXED);
        check.accept("fixed sword skill swaps existing sword and ends in sword stance", stance(player, Weapon.SWORD)
                && inventory.getSelected().getDamageValue()==23 && inventory.getItem(12).isEmpty() && inventory.countItem(RescueItems.STORM_SPEAR.get())==0);
        cast(player, StariverTestSkills.FIXED);
        check.accept("same-stance recast neither clones nor replaces weapon", inventory.getSelected() == sword);
        long switched = player.level().getGameTime();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (PlayerTickEvent.Post event) -> {
            if (event.getEntity() != player || expired) return;
            long elapsed = player.level().getGameTime() - switched;
            if (elapsed == 99) heldAt99 = StariverPassives.hasEffect(player, Weapon.SPEAR) && StariverPassives.hasEffect(player, Weapon.AXE)
                    && Math.abs(ModAttributes.value(player,"cooldown_multiplier")-.85)<1e-6;
            if (elapsed >= 100) {
                lostAt100 = elapsed == 100 && !StariverPassives.hasEffect(player,Weapon.SPEAR) && !StariverPassives.hasEffect(player,Weapon.AXE)
                        && Math.abs(ModAttributes.value(player,"cooldown_multiplier")-1)<1e-6 && player.getAttributeValue(Attributes.ARMOR)==0;
                expired = true;
            }
        });
    }

    void checkEquipped(ServerPlayer player) {
        near("spear movement with sword equipment", player.getAttributeValue(Attributes.MOVEMENT_SPEED), .1*1.025*1.25);
        near("sword chant multiplier", ModAttributes.value(player,"chant_time_multiplier"), .65);
        near("sword general power", ModAttributes.value(player,"spell_power"), 2*1.10);
        near("sword wind power", ModAttributes.value(player,"wind_power"), 1.20);
        near("sword flat armor penetration", ModAttributes.value(player,"armor_penetration"), 4+4);
        near("sword attack speed with role and boon", player.getAttributeValue(Attributes.ATTACK_SPEED), 1.6*1.15*1.15);
        near("axe armor", player.getAttributeValue(Attributes.ARMOR), 8);
        near("axe earth power", ModAttributes.value(player,"earth_power"), 1.20);
        near("axe attack damage", player.getAttributeValue(Attributes.ATTACK_DAMAGE), 7.5*1.20);
        near("axe vanilla knockback immunity", player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 1);
        player.invulnerableTime=0;
        float health=player.getHealth();
        DamageHelper.hurt(player, ModDamageTypes.TRUE, 4);
        near("true damage bypasses guard",health-player.getHealth(),4);
        check.accept("true damage preserves guard", StariverPassives.guarded(player));
        player.invulnerableTime=0;
        health=player.getHealth();
        DamageHelper.hurt(player, ModDamageTypes.TRUE, 4);
        near("second true hit still bypasses guard",health-player.getHealth(),4);
    }

    void finish(ServerPlayer player) {
        check.accept("old weapon boons still active at server tick 99", heldAt99);
        check.accept("old boons and their modifiers expire at server tick 100", lostAt100);
        check.accept("current sword boon outlives linger window", StariverPassives.hasEffect(player,Weapon.SWORD));
        near("expired movement leaves only equipment bonus", player.getAttributeValue(Attributes.MOVEMENT_SPEED), .1025);
        near("expired axe returns base attack", player.getAttributeValue(Attributes.ATTACK_DAMAGE), 7.5);
        cast(player,StariverTestSkills.FIXED);
        var inventory = player.getInventory();
        inventory.setItem(15, ItemStack.EMPTY);
        inventory.setItem(16, ItemStack.EMPTY);
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), "character remove");
        check.accept("leave clears guard and all stance markers", StariverPassives.weapon(player).isEmpty() && !StariverPassives.guarded(player));
        near("leave clears boon and role penetration",ModAttributes.value(player,"armor_penetration"),0);
        near("leave clears sword power",ModAttributes.value(player,"spell_power"),2);
        check.accept("leave releases reserved weapons to inventory", inventory.countItem(RescueItems.EARTH_AXE.get())==1 && inventory.countItem(RescueItems.GALE_SWORD.get())==2);
    }
}
