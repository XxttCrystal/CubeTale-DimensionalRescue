package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.EclipseRenderer;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ScytheWave;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.attachment.AttachmentType;

import static com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems.ECLIPSE_SCYTHE;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.move;

/** Check the selected stack in survival, then take real item views before the spell sequence. */
final class EclipseReview {
    private final Minecraft mc;
    private final Consumer<Consumer<ServerPlayer>> server;
    private final BowReview.Screenshot shot;
    private final BiConsumer<Boolean,String> check;
    private int tick;
    private ItemEntity drop;
    private ItemFrame frame;

    EclipseReview(Minecraft mc, Consumer<Consumer<ServerPlayer>> server, BowReview.Screenshot shot,
                  BiConsumer<Boolean,String> check) {
        this.mc=mc;
        this.server=server;
        this.shot=shot;
        this.check=check;
    }

    private void inspect(ServerPlayer p) {
        move(p,0,0,0,0);
        var inv=p.getInventory();
        var item=p.getMainHandItem();
        var starter=Characters.REGISTRY.get(Characters.FUN).startingItems();
        check.accept(starter.size()==1 && starter.getFirst().is(ECLIPSE_SCYTHE)
                && item.is(ECLIPSE_SCYTHE) && inv.countItem(ECLIPSE_SCYTHE.get())==1,"selected exactly one Eclipse");
        check.accept(!p.isCreative() && item.is(ItemTags.SWORDS) && item.getMaxStackSize()==1,"survival sword, single stack");
        var stats=item.get(DataComponents.ATTRIBUTE_MODIFIERS);
        double[] panel={1,4};
        stats.forEach(EquipmentSlot.MAINHAND,(key,mod)->{
            if (mod.operation()!=AttributeModifier.Operation.ADD_VALUE) throw new AssertionError(mod);
            if (key.equals(Attributes.ATTACK_DAMAGE)) panel[0]+=mod.amount();
            if (key.equals(Attributes.ATTACK_SPEED)) panel[1]+=mod.amount();
        });
        check.accept(stats.modifiers().size()==2 && panel[0]==10 && Math.abs(panel[1]-1.1)<1.e-6,
                "Eclipse panel "+panel[0]+" / "+panel[1]);
        check.accept(item.has(DataComponents.UNBREAKABLE) && !item.isDamageableItem() && !item.isBarVisible(),
                "unbreakable component without a durability bar");
        item.hurtAndBreak(100000,p,EquipmentSlot.MAINHAND);
        item.mineBlock(p.level(),Blocks.COBWEB.defaultBlockState(),p.blockPosition(),p);
        check.accept(item.is(ECLIPSE_SCYTHE) && item.getDamageValue()==0,"100000 wear and block break leave the weapon intact");
        var restored=ItemStack.parseOptional(p.registryAccess(),(net.minecraft.nbt.CompoundTag)item.save(p.registryAccess()));
        check.accept(ItemStack.isSameItemSameComponents(item,restored) && !restored.isDamageableItem(),"unbreakable after save and load");
        var sword=Items.NETHERITE_SWORD.getDefaultInstance();
        sword.set(DataComponents.CUSTOM_NAME,item.getHoverName());
        p.setItemInHand(InteractionHand.MAIN_HAND,sword);
        check.accept(!FunReview.wave(p) && !ScytheWave.fire(p,1,20,.5f,1.2f),"renaming does not turn a sword into Eclipse");
        p.setItemInHand(InteractionHand.MAIN_HAND,item);
        p.setItemInHand(InteractionHand.OFF_HAND,item.copy());
        check.accept(!p.gameMode.useItem(p,p.level(),p.getOffhandItem(),InteractionHand.OFF_HAND).consumesAction(),
                "off-hand cannot cast");
        p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        Mana.set(p,9);
        check.accept(!FunReview.wave(p) && Mana.get(p)==9 && !p.getCooldowns().isOnCooldown(item.getItem()),
                "insufficient mana costs nothing");
        Mana.set(p,200);
        check.accept(Fun10156.spirit(p)<10,"new profile under the enhanced wave threshold");
        p.setShiftKeyDown(true);
        check.accept(!FunReview.wave(p) && Mana.get(p)==200,"insufficient Spirit costs nothing");
        p.setShiftKeyDown(false);
        verifyGrant(p);
        p.inventoryMenu.broadcastChanges();
    }

    // Reproduce an initialized pre-weapon save with and without an existing item, then a trade.
    private void verifyGrant(ServerPlayer p) {
        try {
            var field=CharacterSelection.class.getDeclaredField("ECLIPSE_ISSUED");
            field.setAccessible(true);
            var key=(AttachmentType<?>)((java.util.function.Supplier<?>)field.get(null)).get();
            var login=CharacterSelection.class.getDeclaredMethod("refresh",net.minecraft.world.entity.player.Player.class,boolean.class);
            login.setAccessible(true);
            p.removeData(key);
            login.invoke(null,p,true);
            check.accept(p.getInventory().countItem(ECLIPSE_SCYTHE.get())==1,"existing Eclipse not duplicated");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            login.invoke(null,p,true);
            check.accept(p.getInventory().countItem(ECLIPSE_SCYTHE.get())==0,"no reissue after trading");
            p.removeData(key);
            login.invoke(null,p,true);
            login.invoke(null,p,true);
            check.accept(p.getMainHandItem().is(ECLIPSE_SCYTHE) && p.getInventory().countItem(ECLIPSE_SCYTHE.get())==1,
                    "old Fun profile gets the missing Eclipse once");
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private void display(ServerPlayer p) {
        var level=p.serverLevel();
        var pos=p.blockPosition().offset(-1,1,3);
        level.setBlockAndUpdate(pos.south(),Blocks.SMOOTH_STONE.defaultBlockState());
        frame=new ItemFrame(level,pos,Direction.NORTH);
        frame.setItem(ECLIPSE_SCYTHE.toStack());
        check.accept(level.addFreshEntity(frame),"Eclipse in frame");
        drop=new ItemEntity(level,p.getX()+.65,p.getY()+.1,p.getZ()+2.65,ECLIPSE_SCYTHE.toStack());
        drop.setDeltaMovement(0,0,0);
        drop.setNeverPickUp();
        check.accept(level.addFreshEntity(drop),"Eclipse drop");
        move(p,0,0,0,14);
    }

    boolean step() throws Exception {
        var player=mc.player;
        switch(++tick) {
            case 1 -> {
                mc.options.fov().set(70);
                mc.options.bobView().set(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                server.accept(this::inspect);
            }
            case 12 -> {
                var sword=Items.NETHERITE_SWORD.getDefaultInstance();
                sword.set(DataComponents.CUSTOM_NAME,player.getMainHandItem().getHoverName());
                check.accept(!EclipseRenderer.render(sword,net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                        false,new com.mojang.blaze3d.vertex.PoseStack(),null,0,0,player),"renamed vanilla sword keeps its model");
                var icon=mc.getItemRenderer().getModel(player.getMainHandItem(),mc.level,player,0).getParticleIcon().contents();
                check.accept(icon.width()==16 && icon.height()==16 && icon.name().getPath().equals("item/eclipse_scythe"),
                        "Eclipse GUI sprite "+icon.name());
                check.accept(player.getMainHandItem().has(DataComponents.UNBREAKABLE),"unbreakable on the client");
                shot.take("eclipse-first");
                check.accept(mc.gameMode.useItem(player,InteractionHand.MAIN_HAND).consumesAction(),"client right click accepted");
                player.swing(InteractionHand.MAIN_HAND);
            }
            case 14,15,16,17 -> {
                if (tick==14) check.accept(!FunVisualChecks.swings().containsKey(player),"right click has no melee trail");
                shot.take("eclipse-cut-"+tick);
            }
            case 18 -> server.accept(p->check.accept(!p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(20)).isEmpty(),
                    "client right click reached server"));
            case 22 -> mc.setScreen(new InventoryScreen(player));
            case 27 -> {
                shot.take("eclipse-inventory");
                mc.options.hideGui=true;
                mc.setScreen(null);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.options.fov().set(42);
            }
            case 40 -> {
                shot.take("eclipse-front");
                server.accept(p->{
                    check.accept(p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(32)).isEmpty(),
                            "outbound wave expires at range");
                    move(p,0,0,0,0);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 49 -> {
                shot.take("eclipse-rear");
                mc.options.hideGui=false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.fov().set(70);
                server.accept(p->{
                    var stack=p.getMainHandItem();
                    p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                    p.setItemInHand(InteractionHand.OFF_HAND,stack);
                });
            }
            case 63 -> {
                check.accept(player.getOffhandItem().is(ECLIPSE_SCYTHE)
                        && EclipseRenderer.armAngle(player,HumanoidArm.LEFT)>0 && EclipseRenderer.armAngle(player,HumanoidArm.RIGHT)==0,
                        "left grip follows offhand only");
                shot.take("eclipse-left");
                mc.options.hideGui=true;
                server.accept(p->{
                    p.setItemInHand(InteractionHand.MAIN_HAND,p.getOffhandItem());
                    p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                    display(p);
                });
            }
            case 77 -> shot.take("eclipse-display");
            case 90 -> {
                shot.take("eclipse-display-later");
                mc.options.hideGui=false;
                server.accept(p->{
                    frame.discard();
                    drop.discard();
                    p.level().removeBlock(p.blockPosition().offset(-1,1,4),false);
                    move(p,0,0,0,0);
                });
            }
            case 98 -> { return true; }
        }
        return false;
    }
}
