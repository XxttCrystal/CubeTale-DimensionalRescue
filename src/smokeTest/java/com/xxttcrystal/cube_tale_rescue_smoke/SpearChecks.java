package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_magic_lib.api.weapon.SpearItem;
import com.xxttcrystal.cube_tale_magic_lib.item.Spears;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class SpearChecks {
    static void run(ServerPlayer player,BiConsumer<String,Boolean> check) {
        var level=player.serverLevel();
        check.accept("exactly six standard spears; no copper",Spears.STANDARD.size()==6 && !BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse("cube_tale_magic_lib:copper_spear")));
        for(var item:Spears.STANDARD) {
            var stack=item.toStack(); var material=item.get().material();
            check.accept(item.getId()+" recipe, family, tier durability",level.getRecipeManager().byKey(item.getId()).isPresent() && stack.is(Spears.TAG) && stack.getMaxDamage()==material.tier.getUses());
        }
        var weapon=player.getMainHandItem(); var spear=(SpearItem)weapon.getItem();
        check.accept("Storm Spear uses core iron contact profile",weapon.is(Spears.TAG) && spear.material()==SpearItem.Material.IRON);
        player.connection.teleport(.5,-60,.5,0,7);
        Cow close=cow(player,1),front=cow(player,3),rear=cow(player,4.3);
        var hit=Spears.targets(player);
        check.accept("straight jab hits two enemies and excludes dead zone",hit.contains(front)&&hit.contains(rear)&&!hit.contains(close));
        var wall=new BlockPos(0,-59,2);level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        check.accept("wall truncates spear reach",!Spears.targets(player).contains(front));level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
        float health=front.getHealth(); int used=weapon.getDamageValue();
        check.accept("single jab hits both; immediate jab rejected",Spears.jab(player) && front.getHealth()<health && rear.getHealth()<health && !Spears.jab(player));
        check.accept("Storm Spear ignores jab wear",!weapon.isDamageableItem() && weapon.getDamageValue()==used);
        front.setHealth(health);front.invulnerableTime=0;front.setDeltaMovement(Vec3.ZERO);rear.discard();close.discard();
        var horse=EntityType.HORSE.create(level);horse.setNoAi(true);horse.moveTo(front.position().add(1.5,0,0));level.addFreshEntity(horse);front.startRiding(horse,true);front.setPos(.5,-60,3);
        player.setKnownMovement(new Vec3(0,0,.6)); spear.onUseTick(level,player,weapon,72000-11);
        check.accept("iron charge has a twelve tick warmup",front.getHealth()==health && front.isPassenger());
        Spears.charge(player,weapon,spear,12);
        check.accept("fast charge damages and dismounts",front.getHealth()<health && !front.isPassenger());
        float after=front.getHealth();front.invulnerableTime=0;Spears.charge(player,weapon,spear,13);
        check.accept("contact cooldown prevents repeat",front.getHealth()==after);
        Spears.endCharge(player); player.setKnownMovement(Vec3.ZERO);front.setDeltaMovement(Vec3.ZERO);front.invulnerableTime=0;
        Spears.charge(player,weapon,spear,16);check.accept("stationary charge cannot damage stationary target",front.getHealth()==after);
        Spears.endCharge(player);player.setKnownMovement(new Vec3(0,0,.7));Spears.charge(player,weapon,spear,238);check.accept("exhausted charge no damage",front.getHealth()==after);
        player.setKnownMovement(Vec3.ZERO);front.discard();horse.discard();weapon.setDamageValue(used);Spears.endCharge(player);
    }
    private static Cow cow(ServerPlayer player,double distance) {
        var cow=EntityType.COW.create(player.serverLevel());cow.setNoAi(true);cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);cow.setHealth(200);
        cow.getAttribute(ModAttributes.get("dodge_chance")).setBaseValue(0);cow.moveTo(.5,-60,distance+.5);player.serverLevel().addFreshEntity(cow);return cow;
    }
}
