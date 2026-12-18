package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.monster.MonsterVariants;
import com.xxttcrystal.cube_tale_dimensional_rescue.monster.MonsterVariantsConfig;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.ZombieHorse;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@Mod("cube_tale_rescue_smoke")
@GameTestHolder("cube_tale_rescue_smoke")
@PrefixGameTestTemplate(false)
public final class MonsterSmoke {
    public MonsterSmoke(IEventBus bus) {
        if (Boolean.getBoolean("cubetale.characterSmoke")) CharacterSmokeFixtures.register(bus);
        if (Boolean.getBoolean("cubetale.stariverWeapons")) StariverTestSkills.register(bus);
    }
    private static final DifficultyInstance FRESH = new DifficultyInstance(Difficulty.NORMAL, 0, 0, 0);
    private static final DifficultyInstance MATURE = new DifficultyInstance(Difficulty.NORMAL, 2_000_000, 3_600_000, 1);

    @SuppressWarnings("unchecked")
    private static ModConfigSpec.DoubleValue rate(String field) {
        try {
            var member = MonsterVariantsConfig.class.getDeclaredField(field);
            member.setAccessible(true);
            return (ModConfigSpec.DoubleValue) member.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static Object call(Class<?> owner, String method, Class<?>[] types, Object... arguments) {
        try {
            var member = owner.getDeclaredMethod(method, types);
            member.setAccessible(true);
            return member.invoke(null, arguments);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static double chance(String field, DifficultyInstance difficulty) {
        return (double) call(MonsterVariantsConfig.class, "chance", new Class<?>[] {ModConfigSpec.DoubleValue.class, DifficultyInstance.class}, rate(field), difficulty);
    }

    private static String equipment(double roll) {
        return call(MonsterVariants.class, "rollEquipment", new Class<?>[] {double.class, DifficultyInstance.class}, roll, FRESH).toString();
    }

    private static boolean panic(net.minecraft.world.entity.monster.Creeper creeper) {
        return (boolean) call(MonsterVariants.class, "panicTrait", new Class<?>[] {net.minecraft.world.entity.monster.Creeper.class}, creeper);
    }

    private static void apply(GameTestHelper helper, Mob mob, DifficultyInstance difficulty) {
        call(MonsterVariants.class, "applySpawn", new Class<?>[] {net.minecraft.server.level.ServerLevel.class, Mob.class, DifficultyInstance.class}, helper.getLevel(), mob, difficulty);
    }

    private static boolean mount(GameTestHelper helper, net.minecraft.world.entity.monster.Zombie zombie) {
        return (boolean) call(MonsterVariants.class, "mountKnight", new Class<?>[] {net.minecraft.server.level.ServerLevel.class, net.minecraft.world.entity.monster.Zombie.class, DifficultyInstance.class}, helper.getLevel(), zombie, FRESH);
    }

    @GameTest(template = "monster_arena")
    public static void probabilityAndSource(GameTestHelper test) {
        for (var difficulty : List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD)) {
            var fresh = new DifficultyInstance(difficulty, 0, 0, 0);
            var middle = new DifficultyInstance(difficulty, 1_000_000, 1_800_000, 0.5F);
            var mature = new DifficultyInstance(difficulty, 2_000_000, 3_600_000, 1);
            double first = chance("PANIC", fresh);
            double midway = chance("PANIC", middle);
            double last = chance("PANIC", mature);
            test.assertTrue(first < midway && midway < last && Math.abs(last / first - 8) < 0.0001, "regional curve " + difficulty);
        }
        test.assertTrue(Math.abs(chance("PANIC", FRESH) - 0.05) < 0.0001, "fresh normal");
        test.assertTrue(Math.abs(chance("PANIC", MATURE) - 0.40) < 0.0001, "mature normal");
        test.assertTrue(equipment(0.01).equals("BOW"), "bow band");
        test.assertTrue(equipment(0.031).equals("CROSSBOW"), "crossbow band");
        test.assertTrue(equipment(0.035).equals("KNIGHT"), "knight band");
        test.assertTrue(!MonsterVariants.eligible(test.getLevel(), MobSpawnType.SPAWNER) && !MonsterVariants.eligible(test.getLevel(), MobSpawnType.COMMAND)
                && !MonsterVariants.eligible(test.getLevel(), MobSpawnType.CONVERSION), "non-natural sources");
        floor(test);
        var panicRate = rate("PANIC");
        double before = panicRate.get();
        panicRate.set(1.0);
        var wild = spawn(test, EntityType.CREEPER, 3, 1, 3, MobSpawnType.NATURAL);
        var egg = spawn(test, EntityType.CREEPER, 9, 1, 3, MobSpawnType.SPAWN_EGG);
        test.runAtTickTime(3, () -> {
            panicRate.set(before);
            test.assertTrue(panic(wild) && !panic(egg), "live spawn event and egg exclusion");
            test.succeed();
        });
    }

    @GameTest(template = "monster_arena", timeoutTicks = 100)
    public static void panicAndRecovery(GameTestHelper test) {
        floor(test);
        var creeper = test.spawn(EntityType.CREEPER, 10, 1, 8);
        var attacker = test.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(6, 1, 8));
        forced(rate("PANIC"), () -> forced(rate("SPEED"), () -> apply(test, creeper, MATURE)));
        var effect = creeper.getEffect(MobEffects.MOVEMENT_SPEED);
        test.assertTrue(effect != null && effect.getDuration() >= 2400 && effect.getDuration() <= 10800, "speed and duration");
        double speed = creeper.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double initialDistance = creeper.distanceTo(attacker);
        creeper.setLastHurtByMob(attacker);
        creeper.setHealth(creeper.getMaxHealth() / 2);
        test.runAtTickTime(15, () -> {
            test.assertTrue(Math.abs(creeper.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 1.75) < 0.001, "panic speed stacks");
            test.assertTrue(creeper.distanceTo(attacker) > initialDistance + 0.5 && creeper.getSwellDir() < 0, "panic flees and defuses");
            var loaded = EntityType.CREEPER.create(test.getLevel());
            loaded.load(creeper.saveWithoutId(new CompoundTag()));
            test.assertTrue(panic(loaded) && Math.abs(loaded.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < 0.001, "panic trait saves without duplicate modifier");
            creeper.setHealth(creeper.getMaxHealth());
        });
        test.runAtTickTime(22, () -> {
            test.assertTrue(Math.abs(creeper.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < 0.001, "recovery removes multiplier");
            creeper.setHealth(1);
            creeper.ignite();
            creeper.setSwellDir(1);
            test.assertTrue(creeper.getSwellDir() > 0, "manual ignition permitted");
            test.succeed();
        });
    }

    @GameTest(template = "monster_arena", timeoutTicks = 180)
    public static void bowAndCrossbow(GameTestHelper test) {
        floor(test);
        var bow = test.spawn(EntityType.ZOMBIE, 3, 1, 4);
        var crossbow = test.spawn(EntityType.ZOMBIE, 3, 1, 13);
        var firstTarget = test.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(15, 1, 4));
        var secondTarget = test.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(15, 1, 13));
        forcedEquipment(rate("BOW"), () -> apply(test, bow, FRESH));
        forcedEquipment(rate("CROSSBOW"), () -> apply(test, crossbow, FRESH));
        test.assertTrue(bow.getMainHandItem().is(Items.BOW) && bow.getItemBySlot(EquipmentSlot.HEAD).is(Items.CHAINMAIL_HELMET), "bow equipment");
        var saved = bow.saveWithoutId(new CompoundTag());
        var loaded = EntityType.ZOMBIE.create(test.getLevel());
        loaded.load(saved);
        loaded.getMainHandItem().setDamageValue(7);
        forcedEquipment(rate("CROSSBOW"), () -> apply(test, loaded, FRESH));
        test.assertTrue(loaded.getMainHandItem().is(Items.BOW) && loaded.getMainHandItem().getDamageValue() == 7,
                "saved variant keeps its gear without rerolling");
        test.assertTrue(Math.abs(saved.getList("HandDropChances", 5).getFloat(0) - 0.085F) < 0.001F
                && Math.abs(saved.getList("ArmorDropChances", 5).getFloat(3) - 0.085F) < 0.001F, "vanilla equipment drop rates");
        var weapon = crossbow.getMainHandItem();
        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            test.assertTrue(crossbow.getItemBySlot(slot).getItem().toString().startsWith("minecraft:diamond_"), "diamond armor " + slot);
        }
        var choices = List.copyOf(weapon.get(DataComponents.ENCHANTMENTS).keySet());
        test.assertTrue(weapon.is(Items.CROSSBOW) && choices.size() >= 2 && choices.size() <= 4, "multiple crossbow enchantments");
        for (int left = 0; left < choices.size(); left++) {
            for (int right = left + 1; right < choices.size(); right++) {
                test.assertTrue(Enchantment.areCompatible(choices.get(left), choices.get(right)), "compatible enchantments");
            }
        }
        bow.targetSelector.removeAllGoals(goal -> true);
        crossbow.targetSelector.removeAllGoals(goal -> true);
        bow.setTarget(firstTarget);
        crossbow.setTarget(secondTarget);
        test.succeedWhen(() -> test.assertTrue(bow.getMainHandItem().getDamageValue() > 0 && (weapon.getDamageValue() > 0
                || test.getLevel().getEntitiesOfClass(Arrow.class, test.getBounds(), arrow -> arrow.getOwner() == crossbow).size() > 0), "bow and crossbow fired"));
    }

    @GameTest(template = "monster_arena", timeoutTicks = 230)
    public static void mountedTrident(GameTestHelper test) {
        floor(test);
        for (int x = 3; x <= 5; x++) for (int z = 7; z <= 9; z++) {
            for (int y = 1; y <= 18; y++) test.setBlock(x, y, z, Blocks.AIR);
        }
        var zombie = test.spawn(EntityType.ZOMBIE, 4, 1, 8);
        var target = test.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(25, 1, 8));
        forcedEquipment(rate("KNIGHT"), () -> apply(test, zombie, FRESH));
        var feet = zombie.blockPosition();
        test.assertTrue(zombie.getVehicle() instanceof ZombieHorse && zombie.getControlledVehicle() == zombie.getVehicle(),
                "real controllable zombie horse (y=" + feet.getY() + ", height=" + test.getLevel().getHeight(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, feet.getX(), feet.getZ())
                        + ", sky=" + test.getLevel().canSeeSky(feet) + ", item=" + zombie.getMainHandItem() + ")");
        var horse = zombie.getVehicle();
        var loyalty = test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOYALTY);
        test.assertTrue(zombie.getMainHandItem().is(Items.TRIDENT) && zombie.getMainHandItem().getEnchantments().getLevel(loyalty) == 3, "loyalty trident");
        var covered = test.spawn(EntityType.ZOMBIE, 9, 1, 2);
        test.setBlock(9, 4, 2, Blocks.STONE);
        test.assertTrue(!mount(test, covered), "covered spawn rejected");
        var wet = test.spawn(EntityType.ZOMBIE, 12, 1, 2);
        test.setBlock(12, 1, 2, Blocks.WATER);
        test.assertTrue(!mount(test, wet), "wet spawn rejected");
        for (int x = 26; x <= 30; x++) for (int z = 2; z <= 15; z++) for (int y = 1; y <= 6; y++) test.setBlock(x, y, z, Blocks.STONE);
        zombie.targetSelector.removeAllGoals(goal -> true);
        zombie.setTarget(target);
        var start = horse.position();
        test.startSequence().thenWaitUntil(() -> {
            test.assertTrue(test.getLevel().getEntitiesOfClass(ThrownTrident.class, test.getBounds(), spear -> spear.getOwner() == zombie).size() == 1,
                    "rider threw its real trident");
            test.assertTrue(horse.position().distanceToSqr(start) > 1 && zombie.getMainHandItem().isEmpty(), "mount moves and weapon left hand");
            zombie.setTarget(null);
        }).thenWaitUntil(() -> test.assertTrue(zombie.getMainHandItem().is(Items.TRIDENT) && zombie.getMainHandItem().getDamageValue() > 0,
                "loyalty returns the same worn trident")).thenSucceed();
    }

    @GameTest(template = "monster_arena", timeoutTicks = 70)
    public static void pearlPursuit(GameTestHelper test) {
        floor(test);
        var zombie = test.spawn(EntityType.ZOMBIE, 4, 1, 8);
        zombie.setBaby(true);
        var target = test.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(19, 1, 8));
        forcedEquipment(null, () -> forced(rate("PEARL"), () -> apply(test, zombie, FRESH)));
        int count = zombie.getOffhandItem().getCount();
        test.assertTrue(count >= 1 && count <= 3 && zombie.getOffhandItem().is(Items.ENDER_PEARL), "pearl spawn supply");
        zombie.targetSelector.removeAllGoals(goal -> true);
        zombie.setTarget(target);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(test.getLevel().getEntitiesOfClass(ThrownEnderpearl.class, test.getBounds(), pearl -> pearl.getOwner() == zombie).size() == 1
                && zombie.getOffhandItem().getCount() == count - 1, "one real pearl consumed")).thenWaitUntil(() ->
                test.assertTrue(zombie.distanceTo(target) < 5 && test.getLevel().getEntitiesOfClass(ThrownEnderpearl.class, test.getBounds(), pearl -> pearl.getOwner() == zombie).isEmpty(), "pearl safely closes the distance")).thenSucceed();
    }

    @GameTest(template = "monster_arena", timeoutTicks = 70)
    public static void unsafePearlLanding(GameTestHelper test) {
        floor(test);
        var zombie = test.spawn(EntityType.ZOMBIE, 4, 1, 8);
        zombie.setBaby(true);
        var target = test.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(19, 1, 8));
        forcedEquipment(null, () -> forced(rate("PEARL"), () -> apply(test, zombie, FRESH)));
        int count = zombie.getOffhandItem().getCount();
        var start = zombie.position();
        zombie.targetSelector.removeAllGoals(goal -> true);
        zombie.setTarget(target);
        test.startSequence().thenWaitUntil(() -> {
            var pearls = test.getLevel().getEntitiesOfClass(ThrownEnderpearl.class, test.getBounds(), pearl -> pearl.getOwner() == zombie);
            test.assertTrue(pearls.size() == 1, "waiting for pearl");
            var data = pearls.getFirst().getPersistentData().getCompound("cube_tale_dimensional_rescue:monsters");
            var planned = BlockPos.containing(data.getDouble("landingX"), data.getDouble("landingY"), data.getDouble("landingZ"));
            test.getLevel().setBlockAndUpdate(planned.below(), Blocks.MAGMA_BLOCK.defaultBlockState());
            zombie.setTarget(null);
        }).thenWaitUntil(() -> {
            test.assertTrue(test.getLevel().getEntitiesOfClass(ThrownEnderpearl.class, test.getBounds(), pearl -> pearl.getOwner() == zombie).isEmpty(), "waiting for impact");
            test.assertTrue(zombie.position().distanceToSqr(start) < 25 && zombie.getOffhandItem().getCount() == count - 1,
                    "unsafe landing cancels teleport without refunding a thrown pearl");
        }).thenSucceed();
    }

    @GameTest(template = "monster_arena", timeoutTicks = 90)
    public static void daylightAndJockey(GameTestHelper test) {
        floor(test);
        test.getLevel().setDayTime(6000);
        for (int y = 1; y <= 18; y++) test.setBlock(5, y, 3, Blocks.AIR);
        var zombie = test.spawn(EntityType.ZOMBIE, 5, 1, 3);
        zombie.setNoAi(true);
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
        var skeleton = test.spawn(EntityType.SKELETON, 3, 1, 12);
        var victim = test.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 1, 12));
        skeleton.targetSelector.removeAllGoals(goal -> true);
        forced(rate("SWORD"), () -> apply(test, skeleton, FRESH));
        skeleton.setTarget(victim);
        var spider = new Mob[1];
        forced(rate("JOCKEY"), () -> spider[0] = spawn(test, EntityType.SPIDER, 20, 1, 6, MobSpawnType.NATURAL));
        test.assertTrue(spider[0].getPassengers().size() == 1 && spider[0].getFirstPassenger().getType() == EntityType.SKELETON, "vanilla skeleton jockey generated");
        test.runAtTickTime(35, () -> {
            test.assertTrue(test.getLevel().isDay() && test.getLevel().canSeeSky(zombie.blockPosition().above()), "direct daylight fixture");
            test.assertTrue(!zombie.isOnFire() && zombie.getItemBySlot(EquipmentSlot.HEAD).getDamageValue() == 0, "daylight did not ignite or wear helmet");
            test.assertTrue(skeleton.getMainHandItem().is(Items.IRON_SWORD) && victim.getHealth() < victim.getMaxHealth(), "iron sword melee hit");
            zombie.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        });
        test.runAtTickTime(54, () -> {
            test.assertTrue(!zombie.isOnFire(), "unhelmeted day protection");
            zombie.igniteForSeconds(3);
        });
        test.runAtTickTime(76, () -> {
            test.assertTrue(zombie.isOnFire() && zombie.getHealth() < zombie.getMaxHealth(), "normal fire still damages");
            test.succeed();
        });
    }

    private static void floor(GameTestHelper test) {
        for (int x = 0; x < 32; x++) for (int z = 0; z < 18; z++) test.setBlock(x, 0, z, Blocks.STONE);
    }

    private static <M extends Mob> M spawn(GameTestHelper test, EntityType<M> type, int x, int y, int z, MobSpawnType reason) {
        var mob = type.create(test.getLevel());
        var point = test.absoluteVec(new Vec3(x + 0.5, y, z + 0.5));
        mob.moveTo(point.x, point.y, point.z, 0, 0);
        EventHooks.finalizeMobSpawn(mob, test.getLevel(), FRESH, reason, null);
        test.getLevel().tryAddFreshEntityWithPassengers(mob);
        return mob;
    }

    private static void forced(ModConfigSpec.DoubleValue value, Runnable task) {
        double previous = value.get();
        value.set(1.0);
        try { task.run(); } finally { value.set(previous); }
    }

    private static void forcedEquipment(ModConfigSpec.DoubleValue chosen, Runnable task) {
        var values = List.of(rate("BOW"), rate("CROSSBOW"), rate("KNIGHT"));
        var previous = values.stream().map(ModConfigSpec.DoubleValue::get).toList();
        try {
            for (var value : values) value.set(value == chosen ? 1.0 : 0.0);
            task.run();
        } finally {
            for (int index = 0; index < values.size(); index++) values.get(index).set(previous.get(index));
        }
    }
}
