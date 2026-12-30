package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ScoreSound {
    private ScoreSound() {}
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, DimensionalRescue.MOD_ID);
    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> VOICES = new LinkedHashMap<>();

    static void register(IEventBus bus) {
        for (String voice : List.of("light", "dark", "ascend", "descend", "fan", "chord", "finale", "cadenza"))
            VOICES.put(voice, SOUNDS.register("lanmao." + voice, SoundEvent::createVariableRangeEvent));
        SOUNDS.register(bus);
    }

    public static final DeferredHolder<SoundEvent, SoundEvent> THEME =
            SOUNDS.register("lanmao.ladys_game", SoundEvent::createVariableRangeEvent);

    public static SoundEvent voice(String name) { return VOICES.get(name).get(); }

    static void play(ServerPlayer p, String name, float gain, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(0.8), p.getZ(), voice(name), SoundSource.PLAYERS, gain, pitch);
    }

    static void pluck(ServerPlayer p, boolean dark) {
        play(p, dark ? "dark" : "light", Lanmao.burst(p) ? .36f : .65f, 1);
    }
    static void beat(ServerPlayer p, int count) {
        boolean dark = Lanmao.dark(p);
        play(p, count == 1 ? "fan" : dark ? "dark" : "light", .49f, 1);
    }
}
