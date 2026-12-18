package com.xxttcrystal.cube_tale_dimensional_rescue.api;

import com.mojang.authlib.GameProfile;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;

/** Read-only information available before a player joins the world. */
public record CharacterEligibility(UUID playerId, String playerName, String worldName, Difficulty difficulty,
                                   GameType gameMode, boolean hardcore, Optional<ResourceLocation> selectedId,
                                   boolean initialized, boolean skipSelection) {
    public CharacterEligibility(GameProfile profile, String worldName, Difficulty difficulty, GameType gameMode,
                                boolean hardcore, Optional<ResourceLocation> selectedId, boolean initialized, boolean dismissed) {
        this(profile.getId(), profile.getName(), worldName, difficulty, gameMode, hardcore, selectedId, initialized, dismissed || selectedId.isPresent());
    }
}
