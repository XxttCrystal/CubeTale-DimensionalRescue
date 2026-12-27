package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_magic_content.registry.ContentEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.one36.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.CastInputClient;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellSlots;
import net.neoforged.neoforge.network.PacketDistributor;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.function.BiConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.world.InteractionHand;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.xxttcrystal.cube_tale_dimensional_rescue.one36.One36.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.One36Review.*;

/** Follow the real menu, vanilla stack replacement and server save/clone paths. No packet or save mocks. */
final class One36Lifecycle {
    private static final boolean TIMERS = Boolean.getBoolean("cubetale.one36Timers");
    private final BiConsumer<Boolean, String> check;
    private Peer peer;
    private ServerPlayer other;
    private ItemStack main, off;
    private int selected;
    private BlockPos block;
    private Mob enemy, ride;
    private double balance;
    private volatile int modelId;

    One36Lifecycle(BiConsumer<Boolean,String> check) { this.check=check; }

    void start(ServerPlayer p, Peer login) {
        peer=login;
        other=peer.player();
        move(p,0,0,0,30);
        move(other,15,15,0,0);
        main=p.getMainHandItem().copy();
        off=p.getOffhandItem().copy();
        selected=p.getInventory().selected;
        for (var e : p.level().getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(40))) e.discard();
    }

    private void ok(boolean valid, String text) { check.accept(valid,text); }
    private void eq(double actual, double expected, String label) {
        ok(Math.abs(actual-expected)<.005, label + " " + actual + " / " + expected);
    }
    private void hands(ServerPlayer p) {
        ok(ItemStack.matches(main,p.getMainHandItem()) && ItemStack.matches(off,p.getOffhandItem())
                && p.getInventory().selected==selected,"real hand contents and selection unchanged");
    }
    private void chain(ServerPlayer p, net.minecraft.core.Holder<SpellChain> chain, SpellTarget target) {
        var cast=SpellCaster.castChain(p,chain,CastSource.PLAYER,target);
        ok(cast.succeeded(),chain.value().id()+" stage "+cast.failure());
    }
    private void use(ServerPlayer p, ItemStack item) {
        TenthSlot.set(p,item);
        TenthSlot.press(p);
    }

    private void respawn() {
        var connection=other.connection;
        connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
        other=connection.getPlayer();
        ok(other.isAlive() && other.server.getPlayerList().getPlayer(other.getUUID())==other,
                "respawn connection points at the new live player");
    }

    // The timer run leaves the portals untouched. The shorter run uses the actual cast key
    // to continue and close the pending chain, place a fresh gate and complete Babel.
    int end() { return TIMERS ? 4850 : 1710; }

    void client(Minecraft mc, int t, One36Review.Capture capture) throws Exception {
        if (!TIMERS) switch (t) {
            case 1550 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START+1);
            case 1565,1585,1620,1654,1678 -> KeyMapping.click(CastInputClient.CAST.getKey());
            case 1608 -> {
                for (int i=0; i<50; i++) PacketDistributor.sendToServer(Controls.FARTHER);
            }
            case 1640 -> SpellSlots.requestSelect(mc.player, ActiveSpellSlots.CHARACTER_START+2);
        }
        switch(t) {
            case 1128 -> capture.save("tenth-crossbow");
            case 1167 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 1205 -> capture.save("babel-self");
            case 1280 -> capture.save("late-gate");
            case 1335, 1455 -> mc.options.hideGui=true;
            case 1354 -> {
                ok(mc.level.getEntity(modelId) instanceof LivingEntity e && e.getMainHandItem().is(RescueItems.BURIAL.get()),
                        "peer equipment visible to the observing client");
                capture.save("weapon-side");
            }
            case 1375 -> capture.save("weapon-three-quarter");
            case 1395 -> capture.save("weapon-front");
            case 1399, 1496 -> mc.options.hideGui=false;
            case 1415 -> capture.save("weapon-left");
            case 1471 -> capture.save("edicts-exterior");
        }
    }

    void server(ServerPlayer p, int t) throws Exception {
        var server=p.server;
        var world=p.serverLevel();
        // The embedded peer has no listener ticking its equipment. Let vanilla synchronize its held axe.
        if (t>1333 && t<1401) other.doTick();
        switch(t) {
            case 1040 -> {
                var hit=(BlockHitResult)p.pick(p.blockInteractionRange(),1,false);
                block=hit.getBlockPos().relative(hit.getDirection());
                use(p,new ItemStack(Items.STONE,3));
                ok(world.getBlockState(block).is(Blocks.STONE) && TenthSlot.stack(p).getCount()==2,
                        "use-on-block places exactly one stone");
                world.removeBlock(block,false);
                hands(p);
            }
            case 1042 -> {
                world.setBlockAndUpdate(block, Blocks.OAK_LOG.defaultBlockState());
                var hit=(BlockHitResult)p.pick(p.blockInteractionRange(),1,false);
                var held=p.getMainHandItem();
                var result=p.gameMode.useItemOn(p,world,held,InteractionHand.MAIN_HAND,hit);
                ok(result.consumesAction() && world.getBlockState(block).is(Blocks.STRIPPED_OAK_LOG),
                        "Burial strips oak with the real right-click path");
                eq(held.getDamageValue(),main.getDamageValue()+1,"stripping costs one durability");
                p.setItemInHand(InteractionHand.MAIN_HAND,main.copy());
                world.removeBlock(block,false);
            }
            case 1044 -> {
                use(p,new ItemStack(Items.WATER_BUCKET));
                ok(world.getBlockState(block).is(Blocks.WATER) && TenthSlot.stack(p).is(Items.BUCKET),
                        "use replaces water bucket in tenth slot");
            }
            case 1046 -> {
                TenthSlot.press(p);
                ok(TenthSlot.stack(p).is(Items.WATER_BUCKET) && !world.getBlockState(block).is(Blocks.WATER),
                        "empty bucket picks up its source");
                hands(p);
                move(p,0,0,0,-5);
            }
            case 1050 -> use(p,new ItemStack(Items.MILK_BUCKET));
            case 1086 -> {
                ok(!p.isUsingItem() && TenthSlot.stack(p).is(Items.BUCKET),"sustained milk returns its container");
                hands(p);
                use(p,new ItemStack(Items.TRIDENT));
            }
            case 1102 -> {
                TenthSlot.release(p);
                var spears=world.getEntitiesOfClass(ThrownTrident.class,p.getBoundingBox().inflate(12));
                ok(spears.size()==1 && TenthSlot.stack(p).isEmpty(),"trident leaves the slot exactly once");
                spears.forEach(Entity::discard);
                hands(p);
            }
            case 1108 -> {
                p.getInventory().setItem(11,new ItemStack(Items.ARROW,3));
                use(p,new ItemStack(Items.CROSSBOW));
            }
            case 1137 -> {
                TenthSlot.release(p);
                ok(CrossbowItem.isCharged(TenthSlot.stack(p)) && p.getInventory().getItem(11).getCount()==2,
                        "charge persisted on the crossbow and consumed ammunition");
            }
            case 1140 -> {
                TenthSlot.press(p);
                ok(!CrossbowItem.isCharged(TenthSlot.stack(p)) && TenthSlot.stack(p).getDamageValue()==1,
                        "second crossbow use fires and wears the item");
                hands(p);
                move(other,0,2,180,0);
                move(p,0,0,0,0);
            }
            case 1144 -> {
                var shield=new ItemStack(Items.SHIELD);
                shield.setDamageValue(shield.getMaxDamage()-1);
                use(p,shield);
            }
            case 1153 -> {
                float health=p.getHealth();
                p.invulnerableTime=0;
                p.hurt(p.damageSources().playerAttack(other),6);
                ok(TenthSlot.stack(p).isEmpty() && !p.isUsingItem(),"last durability breaks the projected shield");
                eq(p.getHealth(),health,"normal shield blocking");
                hands(p);
                move(other,20,18,0,0);
            }
            case 1159 -> {
                stock(p,270);
                SpellCaster.clearCooldowns(p);
                ok(SpellCaster.cast(p,BINDING,CastSource.PLAYER).succeeded(),"bind before an actual attack-key press");
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(530);
                eq(Mana.max(p),1,"equipment or base change cannot raise cap");
                enemy=dummy(p,0,10);
                enemy.setYRot(0);
                enemy.setYHeadRot(0);
                enemy.setYBodyRot(0);
                move(p,0,0,0,5);
            }
            case 1176 -> {
                ok(p.getZ()>enemy.getZ() && p.distanceTo(enemy)<3 && enemy.getHealth()<500,
                        "attack key teleports to target-facing side and hits");
                enemy.discard();
                SpellCaster.clearCooldowns(p);
                ok(SpellCaster.cast(p,BINDING,CastSource.PLAYER).succeeded(),"unbind");
                eq(Mana.max(p),530,"restore updated maximum");
                move(p,0,0,0,0);
                stock(other,380);
                SpellCaster.clearCooldowns(other);
                var saved=new ItemStack(Items.TRIDENT);
                saved.setDamageValue(137);
                saved.set(DataComponents.CUSTOM_NAME,Component.literal("136-save"));
                TenthSlot.set(other,saved);
                ok(SpellCaster.cast(other,BINDING,CastSource.PLAYER).succeeded(),"peer bound before save");
                other.setHealth(30);
                server.getPlayerList().remove(other);
                peer.embedded().finishAndReleaseAll();
            }
            case 1180 -> {
                peer=peer(p,other.getGameProfile(),false);
                other=peer.player();
                var stack=TenthSlot.stack(other);
                ok(owner(other) && stack.is(Items.TRIDENT) && stack.getDamageValue()==137 &&
                        stack.getHoverName().getString().equals("136-save"),"relogin restores stack components");
                ok(Binding.bound(other) && other.getMaxHealth()==40 && other.getHealth()==30,"relogin retains binding and health");
                eq(Mana.max(other),1,"relogin retains mana cap");
            }
            case 1184 -> {
                world.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true,server);
                other.kill();
                ok(other.isDeadOrDying(),"peer died with inventory retention");
                respawn();
                ok(owner(other) && TenthSlot.stack(other).is(Items.TRIDENT) && TenthSlot.stack(other).getDamageValue()==137,
                        "keepInventory respawn retains exactly the stored trident");
                ok(!Binding.bound(other) && other.getMaxHealth()==20,"respawn clears binding bonuses");
                eq(Mana.max(other),380,"respawn restores mana cap");
                move(other,24,24,0,0);
            }
            case 1190 -> {
                world.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false,server);
                other.kill();
                var loot=world.getEntitiesOfClass(ItemEntity.class,other.getBoundingBox().inflate(8),
                        e->e.getItem().is(Items.TRIDENT) && e.getItem().getDamageValue()==137);
                ok(loot.size()==1 && TenthSlot.stack(other).isEmpty(),"ordinary death drops exactly one saved stack");
                loot.forEach(Entity::discard);
                respawn();
                ok(TenthSlot.stack(other).isEmpty(),"no copy of the drop on respawn");
                move(other,0,-24,0,0);
                SpellCaster.clearCooldowns(other);
                stock(other,5000);
            }
            case 1200 -> {
                move(p,0,0,180,-45);
                stock(p,136);
                SpellCaster.clearCooldowns(p);
                ride=dummy(p,2,3);
                chain(p,TOWER,null);
                eq(Mana.get(p),0,"Babel first cast consumes exact budget");
                chain(p,TOWER,lock(ride));
                ok(p.getVehicle()==ride,"air defaults to caster as rider and recast works with zero mana");
            }
            case 1208 -> {
                ride.discard();
                ok(!p.isPassenger(),"destruction of mount releases rider");
                move(p,0,0,180,-40);
            }
            case 1212 -> {
                SpellCaster.clearCooldowns(p);
                stock(p,136);
                ride=dummy(p,1,4);
                chain(p,TOWER,lock(ride));
                chain(p,TOWER,null);
                ok(ride.getVehicle()==p,"air defaults to caster as mount");
            }
            case 1220 -> {
                ride.discard();
                move(p,0,0,0,0);
                SpellCaster.clearCooldowns(p);
                stock(p,5000);
                chain(p,TOWER,SpellTarget.NONE);
            }
            case 1230 -> {
                chain(other,GATES,at(-5,-20));
                chain(other,GATES,at(5,-20));
                eq(Mana.get(other),4998.64,"two gates consume one fee");
                enemy=dummy(p,-5,-21.5);
                enemy.setHealth(5);
                eq(DoorMaker.travelCost(enemy,false,false),50,"minimum transfer fare");
            }
            case 1233 -> enemy.move(MoverType.SELF,new Vec3(0,0,3));
            case 1236 -> {
                ok(enemy.getX()>3 && enemy.hasEffect(ContentEffects.STUN),"fast body crossed a complete portal in one tick");
                eq(Mana.get(other),4948.64,"minimum fare is spent once");
                enemy.discard();
                move(other,5,-20,0,0);
                ok(other.distanceToSqr(5.5,-60,-19.5)<.01,"owner standing in the entrance");
            }
            case 1240 -> {
                ok(other.distanceToSqr(-4.5,-60,-19.5)<.01 && !other.hasEffect(ContentEffects.STUN),"owner travels through own portal");
                eq(Mana.get(other),4928.64,"owner fare 20");
                move(other,0,-24,0,0);
                ok(!SpellCaster.castChain(p,GATES,CastSource.PLAYER,at(-5,-18)).succeeded(),
                        "other owners cannot overlap a gate");
                ok(!SpellCaster.castChain(p,GATES,CastSource.PLAYER,at(0,49)).succeeded(),"gate range 48");
            }
            case 1250 -> {
                chain(p,GATES,at(0,18));
                balance=Mana.get(p);
                ok(SpellCaster.chainCooldown(p,TOWER)==0,"gate placement coexists with Babel window");
            }
            case 1290 -> {
                move(other,8,1,90,0);
                SpellCaster.setCooldown(other,POLTERGEIST,0);
                ok(SpellCaster.cast(other,POLTERGEIST,CastSource.PLAYER,lock(p)).succeeded(),"peer can move the local player");
                move(other,8,1,135,-5);
            }
            case 1301 -> {
                ok(p.position().distanceTo(new Vec3(.5,-60,.5))>2 && SpellCaster.isCasting(other),
                        "client player follows the caster's turning view");
                var target=dummy(p,2,0);
                target.teleportTo(p.getX()+1,p.getY(),p.getZ());
                p.attack(target);
                ok(target.getHealth()<500,"held player attacks normally");
                target.discard();
                SpellCaster.setCooldown(p,BINDING,0);
                ok(SpellCaster.cast(p,BINDING,CastSource.PLAYER).succeeded(),"held player casts normally");
            }
            case 1306 -> {
                ok(!SpellCaster.isCasting(other),"new friendly lock immunity ends an existing tether");
                SpellCaster.setCooldown(p,BINDING,0);
                ok(SpellCaster.cast(p,BINDING,CastSource.PLAYER).succeeded(),"leave binding for lifetime probes");
                stock(p,5000);
                move(p,0,0,0,14);
            }
            case 1333 -> {
                modelId=other.getId();
                other.setItemInHand(InteractionHand.MAIN_HAND, RescueItems.BURIAL.toStack());
                move(other,0,3.4,180,0);
                move(p,3.4,3.4,90,13);
            }
            case 1358 -> move(p,2.4,1,45,13);
            case 1380 -> move(p,0,0,0,13);
            case 1400 -> {
                move(other,0,-24,0,0);
                p.setItemInHand(InteractionHand.OFF_HAND,main.copy());
                p.setItemInHand(InteractionHand.MAIN_HAND,off.copy());
            }
            case 1423 -> {
                p.setItemInHand(InteractionHand.OFF_HAND,off.copy());
                p.setItemInHand(InteractionHand.MAIN_HAND,main.copy());
                move(p,0,0,90,-25);
            }
            case 1446 -> {
                SpellCaster.setCooldown(p,EDICTS,0);
                ok(SpellCaster.cast(p,EDICTS,CastSource.PLAYER,
                        new SpellTarget.PositionTarget(new Vec3(-30.5,-43.8,.5))).succeeded(),"fixed airborne sphere");
                balance=Mana.get(p);
            }
            case 1500 -> {
                move(p,0,0,0,4);
                p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.FIREWORK_ROCKET,3));
                p.getInventory().setItem(11,new ItemStack(Items.ARROW,3));
                use(p,new ItemStack(Items.CROSSBOW));
            }
            case 1519 -> ok(SpellCaster.chainCooldown(p,TOWER)==0,"Babel not timed out early");
            case 1522 -> ok(SpellCaster.chainCooldown(p,TOWER)>710 && SpellCaster.chainCooldown(p,TOWER)<=720,
                    "Babel times out at 15 seconds without closing the gate chain");
            case 1530 -> {
                TenthSlot.release(p);
                var payload=TenthSlot.stack(p).get(DataComponents.CHARGED_PROJECTILES);
                ok(payload!=null && payload.contains(Items.FIREWORK_ROCKET),"crossbow uses the held rocket before loose arrows");
                ok(p.getOffhandItem().getCount()==2 && p.getInventory().getItem(11).getCount()==3,
                        "exactly one rocket deducted from the real offhand");
                p.setItemInHand(InteractionHand.OFF_HAND,off.copy());
                hands(p);
            }
            case 1532 -> {
                SpellCaster.setCooldown(p,POLTERGEIST,0);
                Mana.set(p,4);
                enemy=dummy(p,0,4);
                ok(SpellCaster.cast(p,POLTERGEIST,CastSource.PLAYER,lock(enemy)).succeeded(),"partial mana starts control");
            }
            case 1542 -> {
                ok(!SpellCaster.isCasting(p) && Poltergeist.distance(p)==0 && SpellCaster.cooldown(p,POLTERGEIST)>0,
                        "insufficient mana releases control and starts cooldown");
                eq(Mana.get(p),.4,"only two funded control ticks");
                enemy.discard();
                Mana.set(p,balance);
            }
            case 2444 -> enemy=dummy(p,0,18);
            case 2448 -> {
                eq(enemy.getHealth(),485,"single gate active through the last second");
                eq(Mana.get(p),balance-20,"late single-gate fee");
                enemy.discard();
            }
            case 2452 -> enemy=dummy(p,0,18);
            case 2456 -> {
                eq(enemy.getHealth(),500,"unpaired gate expired at 60 seconds");
                enemy.discard();
            }
            case 3629 -> ok(SpellCaster.chainStatus(other).map(c->c.segments()==2).orElse(false),"closing window still open before 120s");
            case 3633 -> ok(SpellCaster.chainStatus(other).isEmpty() && SpellCaster.chainCooldown(other,GATES)>2710,
                    "linked gate recast expires at 120 seconds");
            case 3653 -> ok(SpellCaster.chainStatus(p).isEmpty() && SpellCaster.chainCooldown(p,GATES)>2710,
                    "first placement also waits at most 120 seconds");
            case 4822 -> enemy=dummy(p,5,-20);
            case 4826 -> {
                ok(enemy.getX()<0 && enemy.hasEffect(ContentEffects.STUN),"pair outlives recast window up to 180 seconds");
                enemy.discard();
            }
            case 4833 -> enemy=dummy(p,5,-20);
            case 4837 -> {
                ok(enemy.getX()>0 && !enemy.hasEffect(ContentEffects.STUN),"pair expires at 180 seconds");
                enemy.discard();
            }
        }
        if (!TIMERS) switch (t) {
            case 1560 -> ok(Controls.doorSelected(p),"client selected the gate skill");
            case 1576 -> {
                ok(SpellCaster.chainStatus(p).map(c->c.segments()==2).orElse(false),
                        "cast key places second gate at the current sight line");
                eq(Mana.get(p),balance,"cast key recast has no additional fee");
            }
            case 1596 -> ok(SpellCaster.chainStatus(p).isEmpty() && SpellCaster.chainCooldown(p,GATES)>2600,
                    "third cast key input closes the pair");
            case 1600 -> {
                SpellCaster.clearCooldowns(p);
                move(p,0,0,0,0);
            }
            case 1617 -> {
                eq(DoorMaker.range(p),48,"gate wheel upper bound");
                eq(DoorMaker.aim(p).pos().distanceTo(p.getEyePosition()),48,"gate aim reaches 48 blocks in air");
            }
            case 1632 -> {
                ok(SpellCaster.chainStatus(p).map(c->c.segments()==1).orElse(false),
                        "cast key starts a fresh gate chain at maximum distance");
                eq(Mana.get(p),balance-1.36,"first key cast takes exact gate cost");
                ride=dummy(p,0,4);
                move(p,0,0,0,7);
            }
            case 1666 -> {
                eq(Mana.get(p),balance-1.36-136,"first Babel key cast takes 136");
                move(p,0,0,180,-40);
            }
            case 1690 -> {
                ok(ride.getVehicle()==p,"Babel cast key locks a rider and targets self on the second miss");
                eq(Mana.get(p),balance-1.36-136,"Babel key recast is free");
                ride.discard();
            }
        }
        if (t==end()-6) {
            server.getPlayerList().remove(other);
            peer.embedded().finishAndReleaseAll();
        }
    }
}
