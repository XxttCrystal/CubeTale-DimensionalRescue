package com.xxttcrystal.cube_tale_dimensional_rescue.monster;

import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class MonsterVariantsConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    static final ModConfigSpec.DoubleValue PANIC = probability("creeperPanic", 0.05);
    static final ModConfigSpec.DoubleValue SPEED = probability("creeperSpeed", 0.04);
    static final ModConfigSpec.DoubleValue BOW = probability("zombieBow", 0.03);
    static final ModConfigSpec.DoubleValue CROSSBOW = probability("zombieCrossbow", 0.0025);
    static final ModConfigSpec.DoubleValue KNIGHT = probability("zombieKnight", 0.005);
    static final ModConfigSpec.DoubleValue PEARL = probability("babyZombiePearl", 0.02);
    static final ModConfigSpec.DoubleValue SWORD = probability("skeletonSword", 0.03);
    static final ModConfigSpec.DoubleValue JOCKEY = probability("spiderJockey", 0.05);
    private static final ModConfigSpec.DoubleValue EASY = BUILDER.defineInRange("easyMultiplier", 0.5, 0, 10);
    private static final ModConfigSpec.DoubleValue NORMAL = BUILDER.defineInRange("normalMultiplier", 1.0, 0, 10);
    private static final ModConfigSpec.DoubleValue HARD = BUILDER.defineInRange("hardMultiplier", 1.5, 0, 10);
    private static final ModConfigSpec.DoubleValue LOCAL = BUILDER.defineInRange("matureRegionMultiplier", 8.0, 1, 20);
    static final ModConfigSpec.IntValue MIN_SPEED_SECONDS = BUILDER.defineInRange("minSpeedSeconds", 120, 1, 3600);
    static final ModConfigSpec.IntValue MAX_SPEED_SECONDS = BUILDER.defineInRange("maxSpeedSeconds", 540, 1, 3600);
    static final ModConfigSpec.IntValue MIN_PEARLS = BUILDER.defineInRange("minPearls", 1, 1, 16);
    static final ModConfigSpec.IntValue MAX_PEARLS = BUILDER.defineInRange("maxPearls", 3, 1, 16);
    static final ModConfigSpec.IntValue MIN_ENCHANTMENTS = BUILDER.defineInRange("minCrossbowEnchantments", 2, 2, 4);
    static final ModConfigSpec.IntValue MAX_ENCHANTMENTS = BUILDER.defineInRange("maxCrossbowEnchantments", 4, 2, 4);
    public static final ModConfigSpec SPEC = BUILDER.build();

    private MonsterVariantsConfig() {}

    private static ModConfigSpec.DoubleValue probability(String key, double value) {
        return BUILDER.comment("Base probability in a fresh region on Normal, as a fraction.").defineInRange(key, value, 0, 1);
    }

    static double multiplier(Difficulty difficulty) {
        return switch (difficulty) {
            case PEACEFUL -> 0;
            case EASY -> EASY.get();
            case NORMAL -> NORMAL.get();
            case HARD -> HARD.get();
        };
    }

    static double maturity(DifficultyInstance difficulty) {
        double minimum = 0.75 * difficulty.getDifficulty().getId();
        double maximum = switch (difficulty.getDifficulty()) {
            case PEACEFUL -> 0;
            case EASY -> 1.5;
            case NORMAL -> 4;
            case HARD -> 6.75;
        };
        return maximum == 0 ? 0 : Mth.clamp((difficulty.getEffectiveDifficulty() - minimum) / (maximum - minimum), 0, 1);
    }

    static double chance(ModConfigSpec.DoubleValue base, DifficultyInstance difficulty) {
        double maturity = maturity(difficulty);
        return Mth.clamp(base.get() * multiplier(difficulty.getDifficulty()) * (1 + (LOCAL.get() - 1) * maturity * maturity), 0, 1);
    }
}
