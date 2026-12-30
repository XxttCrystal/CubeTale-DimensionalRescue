package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ForcedEffects;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import static com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue.id;

public final class MaofeiRelay {
    private MaofeiRelay() {}
    public static final DeferredHolder<MobEffect, MobEffect> RESIST = Maofei.EFFECTS.register("lantern_resistance", () ->
            new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFDC81) {}
                    .addAttributeModifier(ModAttributes.get("effect_resistance"), id("lantern_resistance"), .3,
                            AttributeModifier.Operation.ADD_VALUE));
    private record Queue(List<UUID> targets, long start) {}
    private static final Supplier<AttachmentType<Queue>> QUEUE = Maofei.TYPES.register("lantern_targets",
            () -> AttachmentType.builder(() -> new Queue(List.of(), 0L)).build());

    static void register() {
        NeoForge.EVENT_BUS.addListener(MaofeiRelay::tick);
        ForcedEffects.registerImmunity((target, effect) -> target.hasEffect(RESIST) && basic(effect));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (MobEffectEvent.Applicable e) -> {
            if (e.getEntity().hasEffect(RESIST) && basic(e.getEffectInstance()))
                e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        });
    }

    private static boolean basic(MobEffectInstance effect) {
        var type = effect.getEffect();
        if (type.value().getCategory() != MobEffectCategory.HARMFUL || type.value().isInstantenous()) return false;
        var key = type.unwrapKey().orElseThrow().location();
        return key.getNamespace().equals("minecraft") && switch (key.getPath()) {
            case "bad_omen", "raid_omen", "trial_omen", "infested", "oozing", "weaving", "wind_charged" -> false;
            default -> true;
        };
    }

    static List<? extends Player> targets(LivingEntity p) {
        return p.level().players().stream().filter(q -> IceCombat.ally(p, q) && !PlayerRescue.downed(q))
                .sorted(Comparator.comparingDouble(q -> q.getHealth() / q.getMaxHealth())).limit(5).toList();
    }

    static void clear(ServerPlayer p) { p.removeData(QUEUE); }

    static void start(ServerPlayer p) {
        var queue = new Queue(targets(p).stream().map(Player::getUUID).toList(), p.level().getGameTime());
        p.setData(QUEUE, queue);
        heal(p, queue, 0);
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Queue queue = p.getExistingDataOrNull(QUEUE);
        if (queue == null) return;
        if (!Maofei.owner(p) || !p.isAlive()) { clear(p); return; }
        long age = p.level().getGameTime() - queue.start;
        if (age > 0 && age % 4 == 0) heal(p, queue, (int)(age / 4));
    }

    private static void heal(ServerPlayer p, Queue queue, int index) {
        if (index + 1 >= queue.targets.size()) clear(p);
        if (index >= queue.targets.size()) return;
        var ally = p.serverLevel().getPlayerByUUID(queue.targets.get(index));
        if (!(ally instanceof ServerPlayer q) || !IceCombat.ally(p, q) || PlayerRescue.downed(q)) return;
        Vitality.healFrom(p, q, 8);
        Maofei.inspire(p, q, 200);
        q.addEffect(new MobEffectInstance(RESIST, 360, 0, false, false, true), p);
        for (var effect : List.copyOf(q.getActiveEffects()))
            if (basic(effect)) q.removeEffect(effect.getEffect());
        p.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, q.getX(), q.getY(.6), q.getZ(), 10, .3, .5, .3, .01);
        MaofeiFire.circle(p, q.position(), .7, false);
    }
}
