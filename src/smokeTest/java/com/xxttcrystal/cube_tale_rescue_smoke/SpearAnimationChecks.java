package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.weapon.SpearItem;
import com.xxttcrystal.cube_tale_magic_lib.client.SpearAnimation;
import com.xxttcrystal.cube_tale_magic_lib.item.Spears;
import com.xxttcrystal.cube_tale_magic_lib.item.SpearEnchantments;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.registries.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.phys.Vec3;

final class SpearAnimationChecks {
    static void curves(BiConsumer<String,Boolean> check) throws IOException {
        int matched=0;
        try(var reader=new BufferedReader(new InputStreamReader(Objects.requireNonNull(SpearAnimationChecks.class.getResourceAsStream("/spear-1.21.11-poses.csv")),StandardCharsets.UTF_8))) {
            for(String line;(line=reader.readLine())!=null;) {
                var cols=line.split(","); var side=HumanoidArm.valueOf(cols[1]); float time=Float.parseFloat(cols[2]),hit=Float.parseFloat(cols[3]);
                var pose=new PoseStack(); float[] actual;
                if(cols[0].equals("arm")) {
                    var arm=new ModelPart(List.of(),Map.of());var head=new ModelPart(List.of(),Map.of());head.xRot=.34f;head.yRot=-.68f;arm.zRot=.13f;
                    SpearAnimation.armPose(arm,head,side,SpearItem.Material.IRON,time,time==0);
                    actual=new float[]{arm.xRot,arm.yRot,arm.zRot};
                } else if(cols[0].equals("stab_arm")) {
                    var parts=new HashMap<String,ModelPart>();for(String key:List.of("body","head","hat","left_arm","right_arm","left_leg","right_leg"))parts.put(key,new ModelPart(List.of(),Map.of()));
                    var model=new net.minecraft.client.model.HumanoidModel<>(new ModelPart(List.of(),parts));
                    model.rightArm.xRot=-.52f;model.leftArm.xRot=.42f;model.rightArm.yRot=.13f;model.leftArm.yRot=-.11f;
                    SpearAnimation.thirdAttackArm(model,side,time);
                    actual=new float[]{model.body.yRot,model.rightArm.x,model.rightArm.z,model.leftArm.x,model.leftArm.z,model.rightArm.xRot,model.leftArm.xRot,model.rightArm.yRot,model.leftArm.yRot};
                } else {
                    switch(cols[0]) {
                        case "jab" -> SpearAnimation.firstAttack(pose,side,time);
                        case "jab_world" -> SpearAnimation.thirdAttackItem(pose,time);
                        case "charge" -> SpearAnimation.firstUse(pose,side,SpearItem.Material.IRON,time,hit);
                        case "charge_world" -> SpearAnimation.thirdUseItem(pose,side,SpearItem.Material.IRON,time,hit,0);
                        default -> throw new AssertionError(cols[0]);
                    }
                    actual=pose.last().pose().get(new float[16]);
                }
                for(int index=0;index<actual.length;index++) {
                    float expected=Float.parseFloat(cols[index+4]);
                    if(!(Math.abs(expected-actual[index])<=.00015f)) throw new AssertionError("1.21.11 reference "+cols[0]+" "+side+" t="+time+" hit="+hit+" component="+index+" expected="+expected+" actual="+actual[index]);
                }
                matched++;
            }
        }
        check.accept("official 1.21.11 matrix/arm samples matched: "+matched,matched==282);
    }
    static void tabs(Minecraft mc,BiConsumer<String,Boolean> check) {
        CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(),true,mc.level.registryAccess());
        var tab=BuiltInRegistries.CREATIVE_MODE_TAB.getOrThrow(CreativeModeTabs.COMBAT);
        var expected=new ArrayList<Item>();expected.add(Items.NETHERITE_SWORD);Spears.STANDARD.forEach(item->expected.add(item.get()));
        expected.add(RescueItems.STORM_SPEAR.get());expected.add(Items.WOODEN_AXE);
        for(var entries:List.of(tab.getDisplayItems(),tab.getSearchTabDisplayItems())) {
            var actual=entries.stream().map(ItemStack::getItem).toList();check.accept("combat subgroup mirrors vanilla order and includes Storm Spear",Collections.indexOfSubList(actual,expected)>=0);
        }
    }
    static void world(ServerPlayer owner,BiConsumer<String,Boolean> check) {
        var book=owner.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);var lunge=book.getOrThrow(Spears.LUNGE);
        var item=Spears.STANDARD.get(2);var stack=item.toStack();
        for(var key:List.of(Enchantments.SHARPNESS,Enchantments.SMITE,Enchantments.BANE_OF_ARTHROPODS,Enchantments.KNOCKBACK,Enchantments.LOOTING,Enchantments.FIRE_ASPECT)) {
            var enchantment=book.getOrThrow(key);check.accept("spear enchanting and anvil "+key.location(),stack.supportsEnchantment(enchantment) && stack.isPrimaryItemFor(enchantment));
        }
        check.accept("no sweeping edge; Lunge III only on spears",!stack.supportsEnchantment(book.getOrThrow(Enchantments.SWEEPING_EDGE)) && stack.isPrimaryItemFor(lunge) && !new ItemStack(Items.IRON_SWORD).supportsEnchantment(lunge) && lunge.value().getMaxLevel()==3);
        var held=owner.getMainHandItem();owner.setYRot(0);owner.setXRot(0);owner.getFoodData().setFoodLevel(20);
        for(int rank=1;rank<=3;rank++) {
            stack=item.toStack();stack.enchant(lunge,rank);owner.setItemSlot(EquipmentSlot.MAINHAND,stack);
            owner.setDeltaMovement(Vec3.ZERO);owner.getFoodData().setExhaustion(0);SpearEnchantments.afterJab(owner,stack);
            check.accept("level "+rank+" costs one durability and 4 exhaustion per level; correct forward impulse",stack.getDamageValue()==1 && owner.getFoodData().getExhaustionLevel()==rank*4 && Math.abs(owner.getDeltaMovement().z-.458*rank)<.0001);
        }
        int damage=stack.getDamageValue();owner.getFoodData().setFoodLevel(6);owner.setDeltaMovement(Vec3.ZERO);SpearEnchantments.afterJab(owner,stack);
        check.accept("low food skips all effects",stack.getDamageValue()==damage && owner.getDeltaMovement().equals(Vec3.ZERO));
        owner.getFoodData().setFoodLevel(20);var horse=EntityType.HORSE.create(owner.serverLevel());horse.moveTo(owner.position());owner.serverLevel().addFreshEntity(horse);owner.startRiding(horse,true);
        SpearEnchantments.afterJab(owner,stack);check.accept("riding skips damage, impulse and exhaustion",stack.getDamageValue()==damage && owner.getDeltaMovement().equals(Vec3.ZERO) && owner.getFoodData().getExhaustionLevel()==12);
        owner.stopRiding();horse.discard();owner.setItemSlot(EquipmentSlot.MAINHAND,held);owner.getFoodData().setExhaustion(0);
        owner.connection.teleport(.5,-60,.5,0,0);owner.serverLevel().setDayTime(6000);
    }
    private SpearAnimationChecks() {}
}
