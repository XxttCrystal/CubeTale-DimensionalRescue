package com.xxttcrystal.cube_tale_dimensional_rescue.monster;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.ai.SpellAi;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.ai.SpellAiActions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.ai.SpellAiBehaviors;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.ai.SpellAiMovementController;
import com.xxttcrystal.cube_tale_magic_lib.spell.ai.GroundSpellAiMovement;
import com.xxttcrystal.cube_tale_magic_lib.spell.ai.SpellAiProfile;
import com.xxttcrystal.cube_tale_magic_lib.spell.ai.SpellAiProfiles;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.animal.horse.ZombieHorse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

public final class MonsterVariants {
    private static final String DATA = DimensionalRescue.MOD_ID + ":monsters";
    private static final String PANIC = "panic";
    private static final String PROCESSED = "processed";
    private static final String EQUIPMENT = "equipment";
    private static final String PEARLS = "pearls";
    private static final float VANILLA_EQUIPMENT_DROP = 0.085F;
    private static final Map<Mob, DifficultyInstance> SPAWNS = new WeakHashMap<>();

    enum Equipment { NONE, BOW, CROSSBOW, KNIGHT }

    private MonsterVariants() {}

    public static void register() {
        PearlAttack.register();
        registerProfiles();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MonsterVariants::captureSpawn);
        NeoForge.EVENT_BUS.addListener(MonsterVariants::join);
        NeoForge.EVENT_BUS.addListener(MonsterVariants::tick);
    }

    private static void registerProfiles() {
        for (var equipment : Equipment.values()) {
            for (boolean pearls : new boolean[] {false, true}) {
                if (equipment == Equipment.NONE && !pearls || equipment == Equipment.KNIGHT && pearls) continue;
                var actions = new ArrayList<SpellAiProfile.Behavior>();
                actions.add(SpellAiBehaviors.action(DimensionalRescue.id("melee"), new SpellAiActions.Melee(20))
                        .priority(20).distance(0, 4).build());
                if (equipment != Equipment.NONE) {
                    String weapon = equipment == Equipment.KNIGHT ? "trident" : equipment.name().toLowerCase(java.util.Locale.ROOT);
                    actions.add(SpellAiBehaviors.action(DimensionalRescue.id(weapon), new SpellAiActions.Item(SpellAiActions.id(weapon), 35))
                            .priority(10).distance(3, 18).build());
                }
                if (pearls) actions.add(SpellAiBehaviors.action(DimensionalRescue.id("ender_pearl"), new SpellAiActions.Item(PearlAttack.ID, 100))
                        .priority(15).distance(0, 24).build());
                SpellAiProfiles.registerDefaultProfile(profile(equipment, pearls), new SpellAiProfile(
                        SpellAiProfile.ResourceMode.COOLDOWN_ONLY, 5, 24, List.copyOf(actions), Optional.of(SpellAiProfile.Combat.DEFAULT)));
            }
        }
    }

    private static net.minecraft.resources.ResourceLocation profile(Equipment equipment, boolean pearls) {
        return DimensionalRescue.id("zombie/" + equipment.name().toLowerCase(java.util.Locale.ROOT) + (pearls ? "_pearl" : ""));
    }

    public static boolean eligible(ServerLevelAccessor level, MobSpawnType type) {
        return type == MobSpawnType.NATURAL && level instanceof ServerLevel server && server.dimension() == Level.OVERWORLD;
    }

    private static boolean zombieType(EntityType<?> type) {
        return type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED || type == EntityType.ZOMBIE_VILLAGER;
    }

    private static void captureSpawn(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        if (!event.isSpawnCancelled() && eligible(event.getLevel(), event.getSpawnType()) &&
                (mob.getType() == EntityType.CREEPER || mob.getType() == EntityType.SPIDER || mob.getType() == EntityType.SKELETON || zombieType(mob.getType()))) {
            SPAWNS.put(mob, event.getDifficulty());
        }
    }

    private static void join(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || !(event.getEntity() instanceof Mob mob)) return;
        if (event.loadedFromDisk()) SPAWNS.remove(mob);
        if (mob instanceof Creeper creeper && panicTrait(creeper)) installPanic(creeper);
        if (mob instanceof Zombie zombie && zombieType(mob.getType())) {
            var data = read(zombie);
            if (data.getBoolean(PEARLS) || data.contains(EQUIPMENT)) installCombat(zombie, data.getString(EQUIPMENT).equals(Equipment.KNIGHT.name()));
        }
    }

    private static void tick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        if (!SPAWNS.isEmpty()) {
            var difficulty = SPAWNS.remove(mob);
            if (difficulty != null && eligible(level, mob.getSpawnType())) applySpawn(level, mob, difficulty);
        }
        if (mob instanceof Zombie zombie && zombie.getOffhandItem().is(Items.ENDER_PEARL) && read(zombie).getBoolean(PEARLS)) {
            PearlAttack.track(zombie, level);
        }
    }

    static void applySpawn(ServerLevel level, Mob mob, DifficultyInstance difficulty) {
        var data = data(mob);
        if (data.getBoolean(PROCESSED)) return;
        data.putBoolean(PROCESSED, true);
        RandomSource random = mob.getRandom();
        if (mob.getType() == EntityType.CREEPER && mob instanceof Creeper creeper) {
            if (random.nextDouble() < MonsterVariantsConfig.chance(MonsterVariantsConfig.PANIC, difficulty)) {
                data.putBoolean(PANIC, true);
                installPanic(creeper);
            }
            if (random.nextDouble() < MonsterVariantsConfig.chance(MonsterVariantsConfig.SPEED, difficulty)) {
                double stronger = Math.min(0.95, (0.25 + 0.5 * MonsterVariantsConfig.maturity(difficulty)) * MonsterVariantsConfig.multiplier(difficulty.getDifficulty()));
                int duration = between(random, MonsterVariantsConfig.MIN_SPEED_SECONDS.get(), MonsterVariantsConfig.MAX_SPEED_SECONDS.get());
                creeper.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration * 20, random.nextDouble() < stronger ? 1 : 0));
            }
        } else if (mob instanceof Zombie zombie && zombieType(mob.getType())) {
            equipZombie(level, zombie, difficulty, data);
        } else if (mob.getType() == EntityType.SKELETON && mob instanceof Skeleton skeleton) {
            equipSkeleton(skeleton, difficulty);
        } else if (mob.getType() == EntityType.SPIDER && mob instanceof Spider spider) {
            for (Entity passenger : spider.getPassengers()) {
                if (passenger.getType() == EntityType.SKELETON && passenger instanceof Skeleton skeleton) equipSkeleton(skeleton, difficulty);
            }
        }
    }

    private static void equipZombie(ServerLevel level, Zombie zombie, DifficultyInstance difficulty, CompoundTag data) {
        Equipment equipment = rollEquipment(zombie.getRandom().nextDouble(), difficulty);
        if (equipment == Equipment.KNIGHT && !mountKnight(level, zombie, difficulty)) equipment = Equipment.NONE;
        switch (equipment) {
            case BOW -> {
                equip(zombie, EquipmentSlot.MAINHAND, Items.BOW);
                equip(zombie, EquipmentSlot.HEAD, Items.CHAINMAIL_HELMET);
            }
            case CROSSBOW -> {
                equip(zombie, EquipmentSlot.MAINHAND, crossbow(level, zombie.getRandom()));
                equip(zombie, EquipmentSlot.HEAD, Items.DIAMOND_HELMET);
                equip(zombie, EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE);
                equip(zombie, EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS);
                equip(zombie, EquipmentSlot.FEET, Items.DIAMOND_BOOTS);
            }
            case KNIGHT -> {
                var trident = new ItemStack(Items.TRIDENT);
                trident.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOYALTY), 3);
                equip(zombie, EquipmentSlot.MAINHAND, trident);
                zombie.setCanPickUpLoot(false);
            }
            case NONE -> {}
        }
        boolean pearls = zombie.isBaby() && zombie.getRandom().nextDouble() < MonsterVariantsConfig.chance(MonsterVariantsConfig.PEARL, difficulty);
        if (pearls) {
            int count = between(zombie.getRandom(), MonsterVariantsConfig.MIN_PEARLS.get(), MonsterVariantsConfig.MAX_PEARLS.get());
            equip(zombie, EquipmentSlot.OFFHAND, new ItemStack(Items.ENDER_PEARL, count));
            data.putBoolean(PEARLS, true);
        }
        if (equipment == Equipment.NONE && !pearls) return;
        if (equipment != Equipment.NONE) data.putString(EQUIPMENT, equipment.name());
        if (SpellAi.profileOverride(zombie).isEmpty()) SpellAi.setProfile(zombie, profile(equipment, pearls));
        installCombat(zombie, equipment == Equipment.KNIGHT);
    }

    static Equipment rollEquipment(double roll, DifficultyInstance difficulty) {
        double bow = MonsterVariantsConfig.chance(MonsterVariantsConfig.BOW, difficulty);
        double crossbow = MonsterVariantsConfig.chance(MonsterVariantsConfig.CROSSBOW, difficulty);
        double knight = MonsterVariantsConfig.chance(MonsterVariantsConfig.KNIGHT, difficulty);
        double total = Math.max(1, bow + crossbow + knight);
        roll *= total;
        if (roll < bow) return Equipment.BOW;
        if (roll < bow + crossbow) return Equipment.CROSSBOW;
        if (roll < bow + crossbow + knight) return Equipment.KNIGHT;
        return Equipment.NONE;
    }

    private static void installCombat(Zombie zombie, boolean knight) {
        if (SpellAi.profileOverride(zombie).filter(id -> id.getNamespace().equals(DimensionalRescue.MOD_ID) && id.getPath().startsWith("zombie/")).isPresent()) {
            zombie.removeAllGoals(goal -> goal instanceof MeleeAttackGoal || goal instanceof RangedAttackGoal);
            if (knight) SpellAi.setMovementFactory(zombie, entity -> new KnightMovement((Zombie) entity));
        }
    }

    private static final class KnightMovement implements SpellAiMovementController {
        private final Zombie rider;
        private Mob mover;
        private GroundSpellAiMovement movement;

        KnightMovement(Zombie rider) { this.rider = rider; }

        @Override public Result apply(Order order) {
            Mob next = rider.getControlledVehicle() instanceof ZombieHorse horse ? horse : rider;
            if (next != mover) {
                stop();
                mover = next;
                movement = new GroundSpellAiMovement(next);
            }
            return movement.apply(order);
        }

        @Override public void stop() { if (movement != null) movement.stop(); }
    }

    private static void equipSkeleton(Skeleton skeleton, DifficultyInstance difficulty) {
        var data = data(skeleton);
        if (data.getBoolean("swordRolled")) return;
        data.putBoolean("swordRolled", true);
        if (skeleton.getRandom().nextDouble() < MonsterVariantsConfig.chance(MonsterVariantsConfig.SWORD, difficulty)) {
            equip(skeleton, EquipmentSlot.MAINHAND, Items.IRON_SWORD);
            skeleton.reassessWeaponGoal();
        }
    }

    static boolean mountKnight(ServerLevel level, Zombie zombie, DifficultyInstance difficulty) {
        if (zombie.getType() != EntityType.ZOMBIE || zombie.isBaby() || zombie.isPassenger() || !zombie.canControlVehicle()) return false;
        var feet = zombie.blockPosition();
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, feet.getX(), feet.getZ());
        if (Math.abs(feet.getY() - surface) > 1 || !level.canSeeSky(feet)
                || !RescueTerrain.safe(zombie, zombie.position())) return false;
        var horse = EntityType.ZOMBIE_HORSE.create(level);
        if (horse == null) return false;
        horse.moveTo(zombie.getX(), zombie.getY(), zombie.getZ(), zombie.getYRot(), 0);
        if (!RescueTerrain.safe(horse, horse.position())) return false;
        EventHooks.finalizeMobSpawn(horse, level, difficulty, MobSpawnType.JOCKEY, null);
        if (horse.getSpawnType() != MobSpawnType.JOCKEY || !zombie.startRiding(horse, true)) return false;
        if (horse.getControllingPassenger() != zombie || !level.noCollision(zombie, zombie.getBoundingBox().move(horse.getPassengerRidingPosition(zombie).subtract(zombie.position())))
                || !level.addFreshEntity(horse)) {
            zombie.stopRiding();
            return false;
        }
        return true;
    }

    private static ItemStack crossbow(ServerLevel level, RandomSource random) {
        var stack = new ItemStack(Items.CROSSBOW);
        var candidates = new ArrayList<>(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                .filter(holder -> holder.key().location().getNamespace().equals("minecraft") && !holder.is(EnchantmentTags.CURSE)
                        && holder.value().isPrimaryItem(stack)).toList());
        var installed = new ArrayList<Holder<Enchantment>>();
        int count = between(random, MonsterVariantsConfig.MIN_ENCHANTMENTS.get(), MonsterVariantsConfig.MAX_ENCHANTMENTS.get());
        while (!candidates.isEmpty() && installed.size() < count) {
            var choice = candidates.remove(random.nextInt(candidates.size()));
            stack.enchant(choice, between(random, choice.value().getMinLevel(), choice.value().getMaxLevel()));
            installed.add(choice);
            candidates.removeIf(other -> !Enchantment.areCompatible(choice, other));
        }
        return stack;
    }

    private static int between(RandomSource random, int first, int second) {
        return Math.min(first, second) + random.nextInt(Math.abs(first - second) + 1);
    }

    private static void equip(Mob mob, EquipmentSlot slot, Item item) { equip(mob, slot, new ItemStack(item)); }
    private static void equip(Mob mob, EquipmentSlot slot, ItemStack stack) {
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, VANILLA_EQUIPMENT_DROP);
    }

    private static void installPanic(Creeper creeper) {
        creeper.removeAllGoals(CreeperPanicGoal.class::isInstance);
        creeper.goalSelector.addGoal(0, new CreeperPanicGoal(creeper));
    }

    static boolean panicTrait(Creeper creeper) { return read(creeper).getBoolean(PANIC); }

    public static boolean blocksSwell(Creeper creeper) {
        return !creeper.level().isClientSide && !creeper.isIgnited() && !creeper.isNoAi() && panicTrait(creeper) && CreeperPanicGoal.lowHealth(creeper);
    }

    public static int spiderJockeyRoll(int vanilla, RandomSource random, DifficultyInstance difficulty) {
        double chance = MonsterVariantsConfig.chance(MonsterVariantsConfig.JOCKEY, difficulty);
        if (chance < 0.01) return vanilla == 0 && random.nextDouble() >= chance / 0.01 ? 1 : vanilla;
        return vanilla == 0 || random.nextDouble() < (chance - 0.01) / 0.99 ? 0 : vanilla;
    }

    static CompoundTag read(Entity entity) { return entity.getPersistentData().getCompound(DATA); }
    static CompoundTag data(Entity entity) {
        var root = entity.getPersistentData();
        if (!root.contains(DATA)) root.put(DATA, new CompoundTag());
        return root.getCompound(DATA);
    }
}
