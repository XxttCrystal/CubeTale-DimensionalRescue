package com.xxttcrystal.cube_tale_dimensional_rescue;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.monster.MonsterVariants;
import com.xxttcrystal.cube_tale_dimensional_rescue.monster.MonsterVariantsConfig;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.BlackDragonSpells;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(DimensionalRescue.MOD_ID)
public final class DimensionalRescue {
    public static final String MOD_ID = "cube_tale_dimensional_rescue";

    public DimensionalRescue(IEventBus bus, ModContainer container) {
        com.xxttcrystal.cube_tale_dimensional_rescue.worldgen.SkyWorld.register(bus);
        RescueItems.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.roll.RollDodge.register(bus);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Styx.register(bus, container);
            com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.StartupSettings.register(container);
            com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client.LanmaoMusic.register(container);
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverCombat::melee);
        bus.addListener(com.xxttcrystal.cube_tale_dimensional_rescue.character.DragonEntrancePayload::register);
        bus.addListener(com.xxttcrystal.cube_tale_dimensional_rescue.item.TransformerEdit::register);
        com.xxttcrystal.cube_tale_dimensional_rescue.medical.Strategies.register(bus);
        Characters.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.one36.One36.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.register(bus);
        BlackDragonSpells.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldRotation.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicSalvo.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.StillClarity.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades.register(bus);
        CharacterSelection.register(bus);
        StariverPassives.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.character.Ampoule.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.character.Bingtang.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.character.IcePassives.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao.register(bus);
        com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156.register(bus);
        BlackDragonBoss.register(bus);
        container.registerConfig(ModConfig.Type.SERVER, MonsterVariantsConfig.SPEC);
        MonsterVariants.register();
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, path); }
}
