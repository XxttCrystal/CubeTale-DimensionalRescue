package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.one36.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.one36.client.One36Client;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import java.util.*;
import java.util.function.BiConsumer;
import net.combat_roll.api.CombatRoll;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.decoration.ArmorStand;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.CastInputClient;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.xxttcrystal.cube_tale_dimensional_rescue.one36.One36.*;
import static com.xxttcrystal.cube_tale_dimensional_rescue.one36.Edicts.Rule.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** Runs only under -Pone36Review=true, in a new flat world and a private desktop. */
final class One36Review {
    interface Capture { void save(String name) throws Exception; }
    private final BiConsumer<Boolean,String> report;
    private volatile int time;
    private int cursor;
    volatile boolean done;
    private final One36Lifecycle lifecycle = new One36Lifecycle(this::ok);
    private int selected;
    private Mob loud, raised, follower, forward, backward, fast, leaving, together, close, alone, ground;
    private ArmorStand pivot;
    private Vec3 launch;
    private long lastAttack;
    private Mob victim, near, carried, mount, traveler;
    private ServerPlayer ally;
    private Peer connection;
    private ItemFrame frame;
    private ItemEntity dropped;
    private UUID travelerId;
    private double expectedCost;
    private long created;
    private static final Vec3 HOME = new Vec3(.5, -60, .5);

    One36Review(BiConsumer<Boolean,String> report) { this.report = report; }
    private void ok(boolean value, String text) { report.accept(value, time + " " + text); }
    private void eq(double actual, double expected, String text) {
        ok(Math.abs(actual - expected) < .005, text + " " + actual + " / " + expected);
    }
    private void cast(ServerPlayer p, Holder<Spell> spell, SpellTarget target) {
        var result = SpellCaster.cast(p, spell, CastSource.PLAYER, target);
        ok(result.succeeded(), spell.value().id() + " cast " + result.failure());
    }
    private void chain(ServerPlayer p, Holder<SpellChain> chain, SpellTarget target) {
        var result = SpellCaster.castChain(p, chain, CastSource.PLAYER, target);
        ok(result.succeeded(), chain.value().id() + " stage " + result.failure());
    }
    static SpellTarget at(double x, double z) { return new SpellTarget.PositionTarget(HOME.add(x, 0, z)); }
    static SpellTarget lock(LivingEntity e) { return SpellTarget.EntityTarget.of(e); }
    static void stock(ServerPlayer p, double max) {
        p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(max);
        p.getAttribute(ModAttributes.get("mana_regen")).setBaseValue(0);
        Mana.set(p, max);
    }
    private void hands(ServerPlayer p) {
        ok(p.getMainHandItem().is(RescueItems.BURIAL.get()) && p.getOffhandItem().is(Items.TORCH)
                && p.getInventory().selected == selected, "both hands and selected index retained");
    }

    void client(Minecraft mc, Capture capture) throws Exception {
        if (mc.player == null || mc.level == null) return;
        while (cursor < time) switch (++cursor) {
            case 4 -> {
                ok(owner(mc.player) && CharacterSkills.available(mc.player).size() == 5, "client character and slots");
                var icon = com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id("textures/gui/passive/tenth_slot.png");
                ok(mc.getResourceManager().getResource(icon).isPresent(),"tenth slot icon shared by selection and HUD");
                mc.setScreen(new InventoryScreen(mc.player));
            }
            case 10 -> {
                capture.save("inventory-empty");
                int extra = mc.player.inventoryMenu.slots.stream().filter(TenthSlot.Extra.class::isInstance).findFirst().orElseThrow().index;
                mc.gameMode.handleInventoryMouseClick(0, 9, 0, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(0, extra, 0, ClickType.PICKUP, mc.player);
            }
            case 18 -> {
                capture.save("inventory");
                ok(TenthSlot.stack(mc.player).is(Items.ENDER_PEARL), "client inventory menu pickup");
                mc.setScreen(null);
            }
            case 23 -> capture.save("weapon-first-person");
            case 27, 60, 112 -> One36Client.KEY.setDown(true);
            case 29, 98, 139 -> One36Client.KEY.setDown(false);
            case 75 -> {
                ok(TenthSlot.using(mc.player) && mc.player.isUsingItem() && mc.player.getUseItem().is(Items.BREAD), "client sustained use");
                capture.save("eating");
            }
            case 125 -> {
                ok(TenthSlot.using(mc.player) && mc.player.getUseItem().is(Items.BOW), "client charging bow");
                capture.save("charging");
            }
            case 163 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 168 -> capture.save("weapon-third-person");
            case 173 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 179 -> capture.save("weapon-back");
            case 182 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 191, 203, 214 -> capture.save("weapon-display-" + cursor);
            case 230 -> {
                ok(Binding.bound(mc.player) && Math.abs(Mana.max(mc.player) - 1) < .001, "client binding and mana cap");
                capture.save("binding");
            }
            case 247 -> PacketDistributor.sendToServer(Controls.BLINK);
            case 277 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + 1);
            case 282 -> PacketDistributor.sendToServer(Controls.FARTHER);
            case 288 -> capture.save("gate-aim");
            case 301 -> capture.save("gate-single");
            case 315 -> capture.save("gate-pair");
            case 372 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + 2);
            case 390 -> capture.save("babel");
            case 400 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + 4);
            case 412 -> {
                ok(Poltergeist.distance(mc.player) >= 2, "client poltergeist distance");
                PacketDistributor.sendToServer(Controls.FARTHER);
            }
            case 417 -> capture.save("poltergeist");
            case 424 -> capture.save("poltergeist-swing");
            case 425 -> KeyMapping.click(CastInputClient.CAST.getKey());
            case 457 -> { for (int i=0;i<34;i++) PacketDistributor.sendToServer(Controls.FARTHER); }
            case 490 -> { for (int i=0;i<34;i++) PacketDistributor.sendToServer(Controls.NEARER); }
            case 506 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START + 3);
            case 627 -> capture.save("edicts");
            case 635 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 648 -> capture.save("edicts-dome");
            case 652 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 999 -> {
                mc.setScreen(new InventoryScreen(mc.player));
                if (mc.screen instanceof CreativeModeInventoryScreen screen) {
                    var select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
                    select.setAccessible(true);
                    select.invoke(screen, BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.INVENTORY));
                }
            }
            case 1004 -> {
                ok(mc.screen instanceof CreativeModeInventoryScreen screen && screen.isInventoryOpen(), "creative personal inventory visible");
                capture.save("creative-inventory");
                int extra = mc.player.inventoryMenu.slots.stream().filter(TenthSlot.Extra.class::isInstance).findFirst().orElseThrow().index;
                mc.gameMode.handleCreativeModeItemAdd(new ItemStack(Items.GOLDEN_CARROT, 5), extra);
                mc.setScreen(null);
            }
            default -> {
                if (cursor >= 1030) {
                    lifecycle.client(mc, cursor, capture);
                    if (cursor >= lifecycle.end()) done = true;
                }
            }
        }
    }

    void tick(ServerPlayer p) throws Exception {
        if (p == null || done) return;
        switch (++time) {
            case 1 -> {
                ok(owner(p) && !CharacterSelection.locked(p), "selected 136");
                eq(Mana.max(p), 100, "no free mana bonus");
                ok(!SpellCaster.cast(p, EDICTS, CastSource.PLAYER).succeeded(), "136 mana rejected at start");
                ok(!SpellCaster.castChain(p, TOWER, CastSource.PLAYER).succeeded(), "Babel rejected with 100");
                ok(CharacterSkills.available(p).equals(ORDER.stream().map(Holder::value).toList()), "server skill order");
                p.level().getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, p.server);
                p.level().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, p.server);
                p.serverLevel().setDayTime(3000);
                selected = p.getInventory().selected;
                ok(p.getMainHandItem().is(RescueItems.BURIAL.get()), "starter weapon granted");
                ok(p.getMainHandItem().getItem() instanceof AxeItem axe && axe.getTier() == Tiers.NETHERITE
                        && p.getMainHandItem().getMaxDamage() == 2031 && p.getMainHandItem().has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT), "netherite axe tier, durability, fire resistance");
                ok(p.getMainHandItem().is(net.minecraft.tags.ItemTags.AXES), "weapon included in vanilla axe tag");
                var netherite = Items.NETHERITE_AXE.getDefaultInstance();
                ok(p.getMainHandItem().getComponents().equals(netherite.getComponents()), "all default components match netherite axe");
                ok(p.getMainHandItem().isCorrectToolForDrops(Blocks.OAK_LOG.defaultBlockState())
                        == netherite.isCorrectToolForDrops(Blocks.OAK_LOG.defaultBlockState()), "axe tool suitability");
                eq(p.getMainHandItem().getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()),
                        netherite.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()),"axe mining speed");
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
                p.getInventory().setItem(9, new ItemStack(Items.ENDER_PEARL, 3));
                move(p, 0, 0, 0, -5);
                p.inventoryMenu.broadcastChanges();
            }
            case 22 -> {
                eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE), 10, "netherite damage");
                eq(p.getAttributeValue(Attributes.ATTACK_SPEED), 1, "netherite speed");
                ok(TenthSlot.stack(p).getCount() == 3 && p.getInventory().getItem(9).isEmpty(), "server menu accepted move");
            }
            case 32 -> {
                ok(TenthSlot.stack(p).getCount() == 2 && p.getCooldowns().isOnCooldown(Items.ENDER_PEARL), "tap consumes pearl and sets cooldown");
                TenthSlot.press(p);
                ok(TenthSlot.stack(p).getCount() == 2, "cooldown blocks a second press");
                p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.ThrownEnderpearl.class,
                        p.getBoundingBox().inflate(40)).forEach(Entity::discard);
                hands(p);
                TenthSlot.set(p, new ItemStack(Items.NETHERITE_SWORD));
            }
            case 42 -> {
                eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE), 10, "stored sword grants no damage");
                eq(p.getAttributeValue(Attributes.ATTACK_SPEED), 1, "stored sword grants no speed");
                p.getFoodData().setFoodLevel(20);
                TenthSlot.set(p, new ItemStack(Items.BREAD, 3));
                TenthSlot.press(p);
                ok(!p.isUsingItem() && TenthSlot.stack(p).getCount() == 3, "cannot eat with full hunger");
                p.getFoodData().setFoodLevel(8);
            }
            case 76 -> ok(p.isUsingItem() && p.getUseItem() == TenthSlot.stack(p), "server food still active after key press");
            case 101 -> {
                ok(!p.isUsingItem() && p.getFoodData().getFoodLevel() >= 13 && TenthSlot.stack(p).getCount() == 2, "food finishes exactly once");
                hands(p);
                TenthSlot.set(p, new ItemStack(Items.BOW));
                TenthSlot.press(p);
                ok(!p.isUsingItem(), "no bow use without ammo");
                p.getInventory().setItem(11, new ItemStack(Items.ARROW, 4));
            }
            case 133 -> ok(p.isUsingItem() && p.getTicksUsingItem() > 15, "bow charges in tenth slot");
            case 144 -> {
                eq(TenthSlot.stack(p).getDamageValue(), 1, "bow loses durability");
                eq(p.getInventory().getItem(11).getCount(), 3, "one arrow consumed");
                ok(!p.serverLevel().getEntitiesOfClass(Arrow.class, p.getBoundingBox().inflate(80)).isEmpty(), "bow released a real arrow");
                hands(p);
                TenthSlot.set(p, new ItemStack(Items.SHIELD));
                TenthSlot.press(p);
            }
            case 152 -> {
                ok(p.isBlocking(), "sustained shield use in extra slot");
                TenthSlot.release(p);
                hands(p);
                TenthSlot.set(p, new ItemStack(Items.BREAD, 3));
                move(p, 0, 0, 0, 5);
            }
            case 183 -> {
                var level = p.serverLevel();
                move(p, 0, 0, 0, 12);
                var at = p.blockPosition().offset(-1, 1, 3);
                level.setBlockAndUpdate(at.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                frame = new ItemFrame(level, at, Direction.NORTH);
                frame.setItem(RescueItems.BURIAL.toStack());
                ok(level.addFreshEntity(frame), "display frame");
                dropped = new ItemEntity(level, p.getX() + .9, p.getY() + .1, p.getZ() + 3.3, RescueItems.BURIAL.toStack(), 0, 0, 0);
                dropped.setNeverPickUp();
                ok(level.addFreshEntity(dropped), "drop pose");
            }
            case 218 -> {
                frame.discard();
                dropped.discard();
                p.serverLevel().removeBlock(p.blockPosition().offset(-1,1,4), false);
                move(p,0,0,0,5);
                connection = peer(p, "BabelPeer");
                ally = connection.player();
                move(ally, 9, 6, 0, 0);
                var board = p.getScoreboard();
                var team = board.addPlayerTeam("test136");
                board.addPlayerToTeam(p.getScoreboardName(), team);
                board.addPlayerToTeam(ally.getScoreboardName(), team);
                stock(p, 270);
                cast(p, BINDING, null);
                eq(Mana.get(p), 0, "binding empties mana");
                eq(Mana.max(p), 1, "mana cap overrides bonus");
                eq(p.getMaxHealth(), 40, "health doubled");
                eq(p.getAttributeValue(Attributes.ATTACK_DAMAGE), 20, "damage doubled with axe");
                eq(p.getAttributeValue(Attributes.ATTACK_SPEED), 1.35, "attack speed");
                eq(p.getAttributeValue(Attributes.MOVEMENT_SPEED), p.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)*2, "movement");
                eq(p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 1, "knockback resistance vanilla cap");
                eq(p.entityInteractionRange(), 4.5, "reach");
                eq(p.getAttributeValue(CombatRoll.Attributes.COUNT.entry), p.getAttributeBaseValue(CombatRoll.Attributes.COUNT.entry) + 3, "roll count");
                for (var a : List.of(CombatRoll.Attributes.DISTANCE.entry, CombatRoll.Attributes.RECHARGE.entry))
                    eq(p.getAttributeValue(a), p.getAttributeBaseValue(a)*1.3, "roll bonus " + a.getKey());
                eq(ModAttributes.value(p,"effect_resistance"), .99, "effect resistance");
                eq(ModAttributes.value(p,"final_damage_multiplier"), 1.3, "final damage");
                eq(ModAttributes.value(p,"final_damage_resistance"), .3, "final resistance");
                eq(ModAttributes.value(p,"magic_damage_resistance"), 1, "magic resistance");
                eq(ModAttributes.value(p,"crit_chance"), .5, "crit");
                ok(!TargetSelector.canLock(ally, p) && TargetSelector.canLock(p, p), "friendly locks blocked, self allowed");
                eq(SpellCaster.cooldown(p, BINDING), 200, "binding cooldown");
                ok(!SpellCaster.cast(p, BINDING, CastSource.PLAYER).succeeded(), "no early unbind");
                victim = dummy(p, 0, 11);
                near = dummy(p, 1.4, 11);
                ok(TargetSelector.canLock(victim, p), "non-allies still lock");
                var blocker = dummy(p, 1.5, 3);
                ok(Binding.blinkTarget(p) == null, "enemy within five blocks prevents blink");
                blocker.discard();
            }
            case 242 -> ok(Binding.blinkTarget(p) == victim, "server finds distant enemy under crosshair");
            case 256 -> {
                ok(p.distanceTo(victim) < 3 && victim.getHealth() < 500, "blink lands and performs ordinary attack");
                ok(near.getHealth() < 485, "full attack adds sweep, actual damage " + (500 - near.getHealth()));
                SpellCaster.clearCooldowns(p);
                cast(p, BINDING, null);
                eq(Mana.max(p), 270, "mana cap restored");
                eq(Mana.get(p), 0, "no free mana on unbind");
                eq(p.getMaxHealth(), 20, "health restored");
                ok(TargetSelector.canLock(ally, p), "teammate can lock after unbind");
                victim.discard();
                near.discard();
                stock(p, 5000);
                move(p, 0, 0, 0, 8);
            }
            default -> skills(p);
        }
    }

    private void skills(ServerPlayer p) throws Exception {
        switch (time) {
            case 289 -> eq(DoorMaker.range(p), 9, "server accepted wheel step");
            case 292 -> {
                chain(p, GATES, at(-3, 8));
                eq(Mana.get(p), 4998.64, "only 1.36 mana for stage one");
                ok(!SpellCaster.castChain(p, GATES, CastSource.PLAYER, at(1, 8)).succeeded(), "exclusion zone");
                victim = dummy(p, -3, 8);
            }
            case 295 -> {
                eq(victim.getHealth(), 485, "single gate magic damage");
                eq(Mana.get(p), 4978.64, "single gate debit");
                ok(victim.getDeltaMovement().lengthSqr() > .01 || victim.distanceToSqr(HOME.add(-3,0,8)) > .02, "repelled");
                victim.discard();
            }
            case 305 -> {
                chain(p, GATES, at(3, 8));
                eq(Mana.get(p), 4978.64, "second gate free");
                p.setShiftKeyDown(true);
                ok(!SpellCaster.castChain(p, GATES, CastSource.PLAYER).succeeded(), "sneaking keeps third stage");
                p.setShiftKeyDown(false);
                ok(SpellCaster.chainStatus(p).map(s -> s.segments() == 2 && s.remainingTicks() == 2400).orElse(false), "stage three waiting");
            }
            case 317 -> {
                victim = dummy(p, -3,8);
                victim.setHealth(250);
                expectedCost = 800 * 250 / Math.sqrt(2000 * 500);
                eq(DoorMaker.travelCost(victim,false,false), expectedCost, "enemy formula");
                victim.setDeltaMovement(.03,0,.02);
            }
            case 321 -> {
                ok(victim.getX() > 2 && victim.hasEffect(ContentEffects.STUN), "enemy arrived and was stunned");
                eq(Mana.get(p), 4978.64 - expectedCost, "enemy fare once on arrival");
                victim.teleportTo(5.5,-60,9);
            }
            case 324 -> victim.teleportTo(3.5,-60,8.5);
            case 328 -> {
                eq(Mana.get(p),4978.64 - expectedCost, "reentry no charge");
                ok(victim.getX() > 1, "no teleport on 5s reentry");
                victim.discard();
                move(ally, 3, 8, 180, 0);
                ally.setKnownMovement(new Vec3(.11,.19,-.32));
            }
            case 329 -> eq(ally.getDeltaMovement().distanceTo(new Vec3(.11,.19,-.32)),0,"all velocity components preserved");
            case 331 -> {
                ally.setKnownMovement(Vec3.ZERO);
                ok(ally.getX() < 0 && !ally.hasEffect(ContentEffects.STUN), "teammate travels without stun");
                eq(Mana.get(p), 4958.64 - expectedCost, "friend fare");
                move(ally, 10, 2, 180, 0);
                Mana.set(p, 26);
                traveler = dummy(p, 3,8);
            }
            case 335 -> {
                eq(traveler.getHealth(), 485, "unaffordable transfer falls back to magic hit");
                eq(Mana.get(p), 6, "fallback cost");
                traveler.discard();
                victim = dummy(p, -3, 8);
            }
            case 339 -> {
                eq(victim.getHealth(), 500, "under 20 mana only repels");
                eq(Mana.get(p), 6, "no overdraft");
                victim.discard();
                chain(p, GATES, null);
                eq(SpellCaster.chainCooldown(p,GATES),2720,"136s gate cooldown");
                stock(p, 5000);
                traveler = dummy(p, -3, 8);
            }
            case 343 -> {
                eq(traveler.getHealth(), 500, "third stage removed both gates");
                traveler.discard();
                SpellCaster.clearCooldowns(p);
                chain(p, GATES, at(0, 6));
                for (int i=0; i<11; i++) dummy(p, 0, 6);
            }
            case 347 -> {
                eq(Mana.get(p),4798.64,"single gate forced destruction after ten entries");
                for (var e : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(10))) e.discard();
                move(p,0,0,0,8);
                chain(p, GATES, at(0, 12));
                chain(p, GATES, null);
                SpellCaster.clearCooldowns(p);
                stock(p, 5000);
            }
            case 375 -> {
                carried = dummy(p, -1, 5);
                mount = dummy(p, 1, 6);
                chain(p, TOWER, lock(carried));
                eq(SpellCaster.chainStatus(p).orElseThrow().remainingTicks(),300,"Babel 15s interval");
                eq(Mana.get(p),4864,"Babel first charge");
                ok(!SpellCaster.castChain(p,TOWER,CastSource.PLAYER,lock(carried)).succeeded(),"no self-riding");
                chain(p, TOWER, lock(mount));
                created = p.level().getGameTime();
                eq(Mana.get(p),4864,"Babel second cast free");
                eq(SpellCaster.chainCooldown(p,TOWER),720,"Babel 36s cooldown");
            }
            case 382 -> {
                ok(carried.getVehicle() == mount, "forced riding");
                carried.stopRiding();
                ok(carried.getVehicle() == mount, "cannot escape ride early");
            }
            case 404 -> {
                stock(p,500);
                cast(p, POLTERGEIST, lock(carried));
                eq(Mana.get(p), 498.2, "first 1.8 mana tick");
            }
            case 419 -> {
                ok(mount.getX() < 1.48 && carried.getVehicle() == mount, "pull follows the bottom mount");
                launch = mount.position();
                move(p,0,0,75,-22);
            }
            case 431 -> {
                ok(!SpellCaster.isCasting(p), "pressing cast again releases the target");
                ok(mount.getDeltaMovement().length() > .001 && mount.getDeltaMovement().length() <= 1.351
                        && mount.getDeltaMovement().dot(mount.position().subtract(launch)) > 0,
                        "sling retained actual capped motion " + mount.getDeltaMovement());
                ok(SpellCaster.cooldown(p,POLTERGEIST) >= 310 && SpellCaster.cooldown(p,POLTERGEIST) <= 320,"16s release cooldown");
                eq(Poltergeist.distance(p),0,"release clears camera control");
                move(p,0,0,0,2);
            }
            case 445 -> {
                SpellCaster.clearCooldowns(p);
                move(ally,0,5,180,0);
                cast(p,POLTERGEIST,lock(ally));
                ok(SpellCaster.isCasting(p), "ally target allowed");
                ally.setShiftKeyDown(true);
            }
            case 450 -> {
                ok(!SpellCaster.isCasting(p),"ally crouch releases");
                ally.setShiftKeyDown(false);
                move(ally, 18,6,180,0);
                SpellCaster.clearCooldowns(p);
                stock(p,500);
                victim=dummy(p,0,4);
                cast(p,POLTERGEIST,lock(victim));
            }
            case 456 -> {
                for (int y=0; y<5; y++) for (int x=-4; x<=4; x++) p.level().setBlockAndUpdate(
                        new BlockPos(x,-60+y,6), Blocks.STONE.defaultBlockState());

            }
            case 469 -> {
                eq(Poltergeist.distance(p),32,"wheel upper bound");
                ok(victim.getZ() <= 5.56 && victim.getZ() > 5.1,"stops at face of wall " + victim.getZ());
                victim.fallDistance=7;
                SpellCaster.cancel(p);
                eq(victim.fallDistance,7,"fall distance survives release");
                victim.discard();
                for (int y=0; y<5; y++) for (int x=-4; x<=4; x++) p.level().removeBlock(new BlockPos(x,-60+y,6),false);
            }
            case 479 -> {
                SpellCaster.clearCooldowns(p);
                stock(p,500);
                victim=dummy(p,0,6);
                cast(p,POLTERGEIST,lock(victim));
            }
            case 500 -> eq(Poltergeist.distance(p),2,"wheel lower bound");
            case 512 -> {
                move(p,0,0,0,5);
                move(ally,0,1,180,0);
            }
            case 602 -> {
                eq(Mana.get(p),284,"6s costs exactly 216 mana");
                ok(!SpellCaster.isCasting(p),"natural release");
                victim.discard();
                stock(p,500);
                p.setOnGround(true);
                raised = dummy(p, 4, 7);
                raised.teleportTo(4.5,-55,7.5);
                raised.setOnGround(false);
                loud = dummy(p, 0, 3);
                ok(!SpellCaster.cast(p,EDICTS,CastSource.PLAYER,at(0,37)).succeeded(), "edict range 36");
                edicts(p,at(0,5),JUMP,HIGH,NOISE);
                eq(Mana.get(p),364,"edicts charge");
                eq(SpellCaster.cooldown(p,EDICTS),2720,"edicts cooldown");
            }
            case 604 -> {
                ok(raised.getDeltaMovement().y < -.50 && raised.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                        && raised.hasEffect(MobEffects.WEAKNESS), "jump and height enforce downward movement and both penalties");
                ally.attack(loud);
                ally.attack(loud);
                ok(!Edicts.disarmed(ally),"first two attacks allowed");
                ally.attack(loud);
                lastAttack = p.level().getGameTime();
                ok(Edicts.disarmed(ally),"third attack disarms teammate");
                var protectedTarget=dummy(p, 1, 3);
                ally.attack(protectedTarget);
                eq(protectedTarget.getHealth(),500,"disarm prevents melee hit");
                protectedTarget.discard();
                raised.discard();
            }
            case 612 -> interdimensional(p);
            case 622 -> checkTransit(p);
            case 643 -> ok(Edicts.disarmed(ally) && p.level().getGameTime()-lastAttack == 39,"disarm holds for two seconds");
            case 645 -> ok(!Edicts.disarmed(ally),"disarm expires");
            case 674 -> {
                loud.discard();
                move(ally, 22, -4, 0, 0);
                follower = dummy(p,25,0);
                forward = dummy(p,24,3);
                backward = dummy(p,26,3);
                fast = dummy(p,25,-2);
                leaving = dummy(p,40.8,0);
                forward.setDeltaMovement(0,0,.15);
                backward.setDeltaMovement(0,0,-.22);
                fast.setDeltaMovement(.85,0,.1);
                leaving.setDeltaMovement(.4,0,0);
                edicts(ally,lock(follower),SPEED,REVERSE,EXIT);
                ok(backward.getDeltaMovement().z > 0, "reverse motion opposed");
                ok(leaving.getDeltaMovement().x < 0, "outgoing boundary crossing opposed");
                eq(fast.getDeltaMovement().horizontalDistance(),0,"speed limit clears horizontal motion");
                ok(fast.getEffect(MobEffects.MOVEMENT_SLOWDOWN) != null && fast.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier()==2,
                        "speed limit adds slowness III");
            }
            case 678 -> {
                eq(forward.getAttributeValue(Attributes.MOVEMENT_SPEED),forward.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)*1.5,"with-flow speed");
                follower.teleportTo(44.5,-60,.5);
                leaving.discard();
                leaving=dummy(p,54,0);
                leaving.setDeltaMovement(0,0,.1);
            }
            case 683 -> {
                eq(forward.getAttributeValue(Attributes.MOVEMENT_SPEED),forward.getAttributeBaseValue(Attributes.MOVEMENT_SPEED),"exit clears speed bonus");
                eq(leaving.getAttributeValue(Attributes.MOVEMENT_SPEED),leaving.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)*1.5,"entity field moved with target");
                for (var e : List.of(forward, backward, leaving, fast, follower)) e.discard();
            }
            case 710 -> {
                move(ally,-25,-20,0,0);
                together=dummy(p,-25,0);
                close=dummy(p,-24,0);
                alone=dummy(p,-25,9);
                edicts(ally,at(-25,0),ALONE,CROWD,STILL);
                ok(together.getDeltaMovement().x < 0 && close.getDeltaMovement().x > 0,"crowding creates mutual repulsion");
                ok(alone.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && alone.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier()==4
                      && alone.getEffect(MobEffects.WEAKNESS).getAmplifier()==2, "isolation applies slowness V and weakness III");
            }
            case 749 -> ok(!alone.hasEffect(ContentEffects.STUN),"stillness does not trigger early");
            case 752 -> {
                ok(alone.hasEffect(ContentEffects.STUN) && alone.getEffect(ContentEffects.STUN).getDuration() >= 57,
                        "two seconds stationary triggers three second stun");
                for (var e : List.of(together,close,alone)) e.discard();
            }
            case 785 -> {
                move(ally, 20, -25,0,0);
                ground=dummy(p,0,-27);
                ground.setOnGround(true);
                edicts(ally,at(0,-27),GROUND,STILL,NOISE);
            }
            case 812 -> ok(Math.abs(ground.getDeltaMovement().y) < .01, "no early pulse before 1.36 seconds");
            case 814 -> {
                ok(ground.getDeltaMovement().y > .4, "ground pulse launched target");
                ground.discard();
                move(ally,26,26,180,0);
            }
            case 972 -> ok(carried.getVehicle() == mount && p.level().getGameTime()-created<600,"still mounted before deadline");
            case 981 -> ok(!carried.isPassenger(),"Babel expires at 30s");
            case 994 -> p.setGameMode(GameType.CREATIVE);
            case 1003 -> {
                eq(Mana.get(p),500,"compliant player fully refilled");
                eq(p.getInventory().countItem(Items.ENCHANTED_GOLDEN_APPLE),1,"one apple for compliant participant");
                eq(ally.getInventory().countItem(Items.ENCHANTED_GOLDEN_APPLE),0,"punished participant receives no apple");
            }
            case 1010 -> {
                p.setGameMode(GameType.SURVIVAL);
                stock(p, 250);
                SpellCaster.clearCooldowns(p);
                cast(p, BINDING, null);
                ok(Binding.bound(p), "binding active before role change");
                ok(TenthSlot.stack(p).is(Items.GOLDEN_CARROT) && TenthSlot.stack(p).getCount() == 5,"creative extra slot packet accepted");
                CharacterSelection.setCharacter(p, Characters.EMPTY, true);
                ok(!Binding.bound(p) && TenthSlot.stack(p).isEmpty(), "role change clears binding and slot");
                ok(p.getInventory().countItem(Items.GOLDEN_CARROT)==5, "no item loss on role change");
                eq(Mana.max(p),250,"no cap leaked");
                ok(p.inventoryMenu.slots.stream().filter(TenthSlot.Extra.class::isInstance).noneMatch(s -> s.isActive()),"slot hidden without role");
            }
            case 1015 -> {
                CharacterSelection.setCharacter(p,Characters.ONE36,true);
                move(p,0,0,0,0);
                SpellCaster.clearCooldowns(p);
                stock(p,500);
                pivot=new ArmorStand(p.serverLevel(),.5,-60,8.5);
                p.serverLevel().addFreshEntity(pivot);
                cast(p,POLTERGEIST,lock(pivot));
            }
            case 1027 -> {
                ok(p.getZ()>3 && Math.abs(pivot.getZ()-8.5) < .001,"immovable target pulls caster");
                SpellCaster.cancel(p);
                pivot.discard();
            }
            case 1030 -> lifecycle.start(p, connection);
            default -> {
                if (time > 1030) lifecycle.server(p, time);
            }
        }
    }

    // Set only the isolated world's RNG, then use the normal caster pipeline for all ten instructions.
    private void edicts(ServerPlayer p, SpellTarget target, Edicts.Rule a, Edicts.Rule b, Edicts.Rule c) {
        int wanted = a.bit() | b.bit() | c.bit();
        for (int seed=0;seed<10000;seed++) {
            var rng=RandomSource.create(seed);
            int mask=0;
            while (Integer.bitCount(mask)<3) mask |= 1 << rng.nextInt(Edicts.Rule.values().length);
            if (mask!=wanted) continue;
            SpellCaster.setCooldown(p,EDICTS,0);
            p.getRandom().setSeed(seed);
            cast(p,EDICTS,target);
            return;
        }
        throw new AssertionError("No seed for " + wanted);
    }

    private void interdimensional(ServerPlayer p) throws Exception {
        CharacterSelection.setCharacter(ally, Characters.ONE36, true);
        stock(ally, 5000);
        move(ally, 0, 22, 180, 0);
        chain(ally,GATES,at(0, 27));
        var nether = Objects.requireNonNull(p.server.getLevel(Level.NETHER));
        nether.setBlockAndUpdate(new BlockPos(0,179,0), Blocks.STONE.defaultBlockState());
        nether.setBlockAndUpdate(new BlockPos(0,179,5), Blocks.STONE.defaultBlockState());
        ally.teleportTo(nether, .5, 180, .5, 0, 0);
        ok(ally.level()==nether && SpellCaster.chainStatus(ally).filter(c -> c.segments()==1).isPresent(), "gate chain survives dimension transition");
        chain(ally,GATES,new SpellTarget.PositionTarget(new Vec3(.5,180,5.5)));
        traveler = dummy(p,0,27);
        travelerId=traveler.getUUID();
        expectedCost=DoorMaker.travelCost(traveler,false,true);
        eq(expectedCost,2000,"enemy cost x5");
    }

    private void checkTransit(ServerPlayer p) {
        var nether = Objects.requireNonNull(p.server.getLevel(Level.NETHER));
        ok(nether.getEntity(travelerId) instanceof LivingEntity e && e.hasEffect(ContentEffects.STUN), "cross-world replacement entity stunned");
        eq(Mana.get(ally),5000-1.36-expectedCost,"cross-world cost");
        chain(ally,GATES,null);
        ally.teleportTo(p.serverLevel(),30,-60,30,0,0);
    }
}
