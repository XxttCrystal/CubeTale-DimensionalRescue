package com.xxttcrystal.cube_tale_dimensional_rescue.white;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastEndReason;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellRelations;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetSelector;
import com.xxttcrystal.cube_tale_magic_lib.spell.SpellPipeline;
import java.util.ArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Rendering uses the team visibility switch. Friendly support instead follows combat alliances. */
final class VeilTargets {
    private VeilTargets() {}

    static void register(IEventBus bus) {
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> TargetSelector.registerLockFilter(VeilTargets::allows)));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingChangeTargetEvent event) -> {
            var target = event.getNewAboutToBeSetTarget();
            if (target instanceof Player && event.getEntity() instanceof Mob mob && !TargetSelector.canLock(mob, target))
                event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((LivingEvent.LivingVisibilityEvent event) -> {
            if (event.getLookingEntity() instanceof Mob mob && !TargetSelector.canLock(mob, event.getEntity()))
                event.modifyVisibility(0);
        });
        NeoForge.EVENT_BUS.addListener(VeilTargets::checkBrain);
    }

    static boolean allows(LivingEntity caster, Entity target) {
        return !(target instanceof Player player) || !WhitePassives.veiled(player) || SpellRelations.isAlly(caster, player);
    }

    /** Once per entry. Long-range casts and the Wither's independent heads can outlive the usual aggro radius. */
    static void breakLocks(ServerPlayer player) {
        var casters = new ArrayList<LivingEntity>();
        for (var entity : player.serverLevel().getAllEntities()) {
            if (!(entity instanceof LivingEntity actor) || actor == player) continue;
            if (actor instanceof Mob mob && !TargetSelector.canLock(mob, player)) {
                forget(mob, player);
                if (mob instanceof WitherBoss wither) {
                    for (int head = 0; head < 3; head++)
                        if (wither.getAlternativeTarget(head) == player.getId()) wither.setAlternativeTarget(head, 0);
                }
            }
            if (SpellCaster.isCasting(actor)) casters.add(actor);
        }
        // End hooks can create/remove entities. Run them outside the level iteration.
        for (var actor : casters) {
            SpellCaster.activeCast(actor).filter(ctx -> ctx.targetEntity() == player && !TargetSelector.canLock(actor, player))
                    .ifPresent(ctx -> SpellPipeline.end(ctx, CastEndReason.INTERRUPTED_TARGET));
        }
    }

    // Some behaviours write brain memories directly, bypassing Mob.setTarget and StartAttacking.
    private static void checkBrain(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
        var brain = mob.getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                && brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) instanceof Player target
                && !TargetSelector.canLock(mob, target)) forget(mob, target);
    }

    private static void forget(Mob mob, Player player) {
        var brain = mob.getBrain();
        boolean aiming = mob.getTarget() == player;
        boolean attacking = brain.isMemoryValue(MemoryModuleType.ATTACK_TARGET, player);
        if (aiming) mob.setTarget(null);
        if (attacking) brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
        boolean pursuing = brain.hasMemoryValue(MemoryModuleType.WALK_TARGET)
                && brain.getMemory(MemoryModuleType.WALK_TARGET).orElseThrow().getTarget() instanceof EntityTracker walk
                && walk.getEntity() == player;
        if (pursuing) brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        if (brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET)
                && brain.getMemory(MemoryModuleType.LOOK_TARGET).orElse(null) instanceof EntityTracker look
                && look.getEntity() == player) brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
        if (aiming || attacking || pursuing) mob.getNavigation().stop();
    }
}
