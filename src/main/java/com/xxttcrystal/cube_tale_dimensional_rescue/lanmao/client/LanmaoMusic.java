package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.ScoreSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;

/** The vanilla music player owns the one stream, including pause, reload, volume, and repeat. */
public final class LanmaoMusic {
    private LanmaoMusic() {}
    public static final String KEY = "options." + DimensionalRescue.MOD_ID + ".lanmao_music";
    private static final Music THEME = new Music(ScoreSound.THEME, 0, 0, true);
    private static ModConfigSpec.BooleanValue enabled;

    public static void register(ModContainer container) {
        var builder = new ModConfigSpec.Builder();
        enabled = builder.comment("Loop Lanmao's theme instead of background music in the same dimension.")
                .define("lanmaoMusic", false);
        container.registerConfig(ModConfig.Type.CLIENT, builder.build(), DimensionalRescue.MOD_ID + "-music.toml");
        NeoForge.EVENT_BUS.addListener(LanmaoMusic::settings);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, SelectMusicEvent.class, LanmaoMusic::select);
    }

    private static void settings(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof SoundOptionsScreen)) return;
        for (var listener : event.getListenersList()) {
            if (listener instanceof OptionsList list) {
                list.addBig(OptionInstance.createBoolean(KEY,
                        OptionInstance.cachedConstantTooltip(Component.translatable(KEY + ".tooltip")), enabled.get(),
                        value -> {
                            enabled.set(value);
                            enabled.save();
                        }));
                break;
            }
        }
    }

    public static boolean selected() {
        var p = Minecraft.getInstance().player;
        return p != null && enabled.get() && Lanmao.present(p);
    }

    private static void select(SelectMusicEvent event) {
        var playing = event.getPlayingMusic();
        boolean theme = playing != null && playing.getLocation().equals(ScoreSound.THEME.getId());
        if (!selected()) {
            // Reset the music player's delay once on departure, even in biomes that do not replace a track.
            if (theme || ScoreScene.playingScore()) event.setMusic(null);
            return;
        }
        var options = Minecraft.getInstance().options;
        if (options.getSoundSourceVolume(SoundSource.MUSIC) <= 0 ||
                options.getSoundSourceVolume(SoundSource.MASTER) <= 0) {
            event.setMusic(null);
            return;
        }
        event.setMusic(THEME);
    }
}
