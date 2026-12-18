package com.xxttcrystal.cube_tale_rescue_smoke;

import static com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PlayerRescue;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.EntityAfterimageModel;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.EntityAshRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.FrozenPose;
import com.xxttcrystal.cube_tale_magic_lib.effect.ColdEffects;
import com.xxttcrystal.cube_tale_magic_lib.effect.Invulnerability;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_rescue_smoke.mixin.IceActivationProbe;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import team.creative.playerrevive.server.PlayerReviveServer;

/** Integrated server with a party member and a separate player outside the caster's team. */
public final class CoffinSmoke {
    int scene;
    private long entered;
    private int cameraScene = -1;
    private Peer guest;
    private ServerPlayer stranger;
    private FrostGuard soldier;
    private Mob mob;
    private IceStatue statue;
    private Vec3 spot;
    private boolean sawSnow, sawHit, checkedPose, sawActivation;
    private static int breaks, totems;
    private final Set<String> shots = new HashSet<>();

    public static void sound(SoundEvent sound) {
        if (sound == SoundEvents.TOTEM_USE) totems++;
        if (sound == Blocks.ICE.defaultBlockState().getSoundType().getBreakSound()) breaks++;
    }

    private static void ready(ServerPlayer p) {
        SpellCaster.refresh(p, CharacterSkills.available(p));
        Mana.set(p, Mana.max(p));
    }

    private static boolean cast(ServerPlayer p) {
        ready(p);
        return SpellCaster.cast(p, COFFIN, CastSource.PLAYER).succeeded();
    }

    private static List<IceStatue> statues(ServerPlayer p) {
        return p.level().getEntitiesOfClass(IceStatue.class, p.getBoundingBox().inflate(12));
    }

    private void shatter(ServerPlayer p, ServerPlayer breaker, BiConsumer<Boolean,String> verify) {
        var all = statues(p);
        verify.accept(all.size() == 1 && stranger.getUUID().equals(all.getFirst().soul()), "sealed outsider " + scene);
        statue = all.getFirst();
        spot = statue.position();
        verify.accept(!cast(p) && Mana.get(p) == Mana.max(p), "no duplicate seal " + scene);
        statue.hurt(breaker.damageSources().indirectMagic(breaker, breaker), 1100);
        verify.accept(!statue.isAlive(), "caster side breaks ice " + scene);
    }

    private void returned(ServerPlayer p, GameType expected, BiConsumer<Boolean,String> verify) {
        verify.accept(stranger.gameMode.getGameModeForPlayer() == expected && stranger.getCamera() == stranger,
                "camera and game type " + expected);
        verify.accept(stranger.level() == p.level() && stranger.distanceToSqr(spot) < .12 && stranger.isAlive(),
                "returned to the statue " + scene);
        verify.accept(Math.abs(stranger.getHealth() - stranger.getMaxHealth()*.5) < .01, "half health " + scene);
        move(stranger, 5, 6, 180, 0);
    }

    boolean tick(ServerPlayer p, ServerPlayer ally, BiConsumer<Boolean,String> check) {
        long t = p.level().getGameTime() - entered;
        switch (scene) {
            case 0 -> {
                guest = peer(p, "IceGuest");
                stranger = guest.player();
                move(stranger, 8, 8, 180, 0);
                move(ally, -7, 7, 180, 0);
                check.accept(!SpellRelations.isAlly(p, stranger), "unrelated guest");
                check.accept(SpellCaster.cast(p, COMMAND, CastSource.PLAYER).succeeded(), "spawn guard");
                soldier = p.level().getEntitiesOfClass(FrostGuard.class,p.getBoundingBox().inflate(5)).getFirst();
                move(p, -5, -2, 0, 0);
            }
            case 1 -> {
                if (t < 33) return false;
                soldier.hurt(p.damageSources().generic(), 5);
            }
            case 2 -> {
                if (t < 16) return false;
                soldier.invulnerableTime = 0;
                soldier.hurt(p.damageSources().genericKill(), 5000);
                check.accept(soldier.isDeadOrDying(), "guard death");
            }
            case 3 -> {
                if (t < 40) return false;
                check.accept(sawHit && sawSnow && EntityAshRenderer.activeCount() == 0, "guard hit, snow and cleanup");
                move(ally, -.86, 2, 180, 0);
                mob = dummy(p, .96, 2);
                ally.addEffect(new MobEffectInstance(ColdEffects.FROZEN, 150));
                mob.addEffect(new MobEffectInstance(ColdEffects.FROZEN, 150));
                breaks = 0;
            }
            case 4 -> {
                if (t < 23) return false;
                mob.addEffect(new MobEffectInstance(ColdEffects.FROZEN, 120));
                mob.hurt(p.damageSources().generic(), 1);
                ally.hurt(p.damageSources().generic(), 1);
            }
            case 5 -> {
                if (t < 18) return false;
                check.accept(checkedPose && breaks == 0, "frozen pose and no shatter on refresh");
                mob.removeEffect(ColdEffects.FROZEN);
                ally.removeEffect(ColdEffects.FROZEN);
            }
            case 6 -> {
                if (t < 24) return false;
                check.accept(breaks == 2, "one break sound per thaw " + breaks);
                mob.discard();
                move(ally, -7, 7, 180, 0);
                move(p, 0, 0, 0, 3);
                p.setHealth(p.getMaxHealth());
                p.setAbsorptionAmount(0);
                p.removeEffect(Invulnerability.EFFECT);
                p.removeEffect(IceEffects.SHIELD);
                p.setItemInHand(InteractionHand.OFF_HAND, Items.TOTEM_OF_UNDYING.getDefaultInstance());
                p.addItem(RescueItems.FROST_TOTEM.toStack());
            }
            case 7 -> {
                if (t < 14) return false;
                p.removeEffect(IceEffects.SHIELD);
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().generic(), 300);
                check.accept(p.isAlive() && p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                        && p.getInventory().countItem(RescueItems.FROST_TOTEM.get()) == 0, "backpack totem first");
                check.accept(p.getHealth() == 7 && p.getAbsorptionAmount() == 12 && p.hasEffect(ColdEffects.FROZEN),
                        "custom recovery and self freeze preserved");
            }
            case 8 -> {
                if (t < 76) return false;
                check.accept(sawActivation && totems == 1 && breaks == 3, "one vanilla animation, sound and timed thaw");
                p.setItemInHand(InteractionHand.OFF_HAND, Items.AIR.getDefaultInstance());
                stranger.setGameMode(GameType.ADVENTURE);
                stranger.setGameMode(GameType.SPECTATOR);
                stranger.addTag("spec");
                check.accept(!cast(p) && Mana.get(p) == Mana.max(p), "spec spectator excluded");
                stranger.removeTag("spec");
                check.accept(cast(p), "spectator eligible");
                stranger.addTag("spec");
            }
            case 9 -> {
                if (t < 9) return false;
                check.accept(!SpellCaster.isCasting(p) && statues(p).isEmpty() && Mana.get(p) == Mana.max(p),
                        "spec during chant cancels without cost");
                stranger.removeTag("spec");
                check.accept(cast(p), "reselect after tag removal");
            }
            case 10 -> {
                if (t < 56) return false;
                statue = statues(p).getFirst();
                stranger.addTag("spec");
                check.accept(!statue.hurt(p.damageSources().indirectMagic(p,p),1100), "spec prevents last-tick rescue");
            }
            case 11 -> {
                if (t < 6) return false;
                check.accept(statue.isRemoved() && stranger.isSpectator(), "spec dissipates sealed statue");
                stranger.removeTag("spec");
                var nether = Objects.requireNonNull(p.server.getLevel(Level.NETHER));
                stranger.teleportTo(nether, .5, 80, .5, 0, 0);
                check.accept(stranger.level() == nether && cast(p), "cross-dimension adventure spectator");
            }
            case 12 -> {
                if (t < 60) return false;
                shatter(p, ally, check);
            }
            case 13 -> {
                if (t < 10) return false;
                returned(p, GameType.ADVENTURE, check);
                stranger.setGameMode(GameType.SURVIVAL);
                stranger.setGameMode(GameType.SPECTATOR);
                stranger.setCamera(ally);
                check.accept(cast(p), "survival spectator observing player");
            }
            case 14 -> {
                if (t < 56) return false;
                shatter(p, p, check);
            }
            case 15 -> {
                if (t < 10) return false;
                returned(p, GameType.SURVIVAL, check);
                PlayerReviveServer.startBleeding(stranger, p.damageSources().generic());
                check.accept(PlayerRescue.downed(stranger) && !cast(p), "downed excluded");
                PlayerReviveServer.kill(stranger);
                stranger.addTag("spec");
                check.accept(!stranger.isAlive() && !cast(p), "tagged death excluded");
                stranger.removeTag("spec");
                ally.setGameMode(GameType.SPECTATOR);
                var picked = new HashSet<UUID>();
                for (int i = 0; i < 32 && picked.size() < 2; i++) {
                    if (!cast(p)) throw new AssertionError("empty candidate pool");
                    picked.add(SpellCaster.activeCast(p).orElseThrow().data().getUUID("soul"));
                    SpellCaster.cancel(p);
                }
                check.accept(picked.equals(Set.of(ally.getUUID(), stranger.getUUID())), "both eligible UUIDs drawn");
                ally.setGameMode(GameType.SURVIVAL);
                check.accept(cast(p), "dead outsider selected");
                ally.setGameMode(GameType.SPECTATOR);
            }
            case 16 -> {
                if (t < 59) return false;
                ally.setGameMode(GameType.SURVIVAL);
                shatter(p, p, check);
            }
            case 17 -> {
                if (t < 10) return false;
                var replacement = stranger.connection.player;
                check.accept(replacement != stranger, "dead player uses vanilla respawn");
                stranger = replacement;
                returned(p, GameType.SURVIVAL, check);
                stranger.setGameMode(GameType.CREATIVE);
                stranger.setGameMode(GameType.SPECTATOR);
                check.accept(cast(p), "non-survival origin");
            }
            case 18 -> {
                if (t < 57) return false;
                shatter(p, p, check);
            }
            case 19 -> {
                if (t < 9) return false;
                returned(p, GameType.SURVIVAL, check);
                p.server.getPlayerList().remove(stranger);
                guest.embedded().finishAndReleaseAll();
                return true;
            }
            default -> throw new AssertionError(scene);
        }
        scene++;
        entered = p.level().getGameTime();
        return false;
    }

    List<String> client(Minecraft mc, BiConsumer<Boolean,String> check) {
        if (scene == 0) return List.of();
        long t = mc.level.getGameTime() - entered;
        if (cameraScene != scene) {
            cameraScene = scene;
            mc.options.hideGui = scene != 7 && scene != 8;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.gui.getChat().clearMessages(false);
            if (scene == 1) camera(mc, 1.3,1.48,4.7,0,1.12,1.1);
            if (scene == 4) camera(mc, 1.5,1.54,-2.7,0,1,2);
            if (scene == 7) mc.setCameraEntity(mc.player);
            if (scene == 9) camera(mc, 3.8,2.62,5.3,0,1.25,1.95);
        }
        if (scene == 2 && mc.level.getEntity(soldier.getId()) instanceof FrostGuard g && g.hurtTime > 0)
            sawHit = true;
        if (scene == 3 && EntityAshRenderer.activeCount() > 0) sawSnow = true;
        if (scene == 5 && !checkedPose && mc.level.getEntity(mob.getId()) instanceof LivingEntity entity && entity.hurtTime > 0) {
            check.accept(FrozenPose.frozen(entity) && LivingEntityRenderer.getOverlayCoords(entity, 0) == OverlayTexture.NO_OVERLAY,
                    "frozen damage has no red overlay");
            var first = EntityAfterimageModel.captureAsh(entity, .5f).orElseThrow();
            float old = entity.yBodyRot, head = entity.yHeadRot;
            entity.yBodyRot += 78;
            entity.yHeadRot -= 57;
            var last = EntityAfterimageModel.captureAsh(entity, .5f).orElseThrow();
            entity.yBodyRot = old;
            entity.yHeadRot = head;
            check.accept(first.bounds().equals(last.bounds()) && first.vertexCount() == last.vertexCount(),
                    "model and shard bounds unchanged under forced rotation");
            checkedPose = true;
        }
        if (scene == 8 && !sawActivation) {
            var item = ((IceActivationProbe)mc.gameRenderer).smoke$activationItem();
            sawActivation = item != null && item.is(RescueItems.FROST_TOTEM);
        }
        if (scene == 8 && t >= 25 && mc.getCameraEntity() == mc.player)
            camera(mc, .8,1.6,4,0,1,0);
        int when = switch (scene) {
            case 1 -> 24;
            case 2, 6 -> 4;
            case 3 -> 8;
            case 4 -> 17;
            case 5 -> 5;
            case 8 -> 12;
            case 12 -> 56;
            default -> -1;
        };
        var name = "coffin-scene-" + scene;
        return when >= 0 && t >= when && shots.add(name) ? List.of(name) : List.of();
    }
}
