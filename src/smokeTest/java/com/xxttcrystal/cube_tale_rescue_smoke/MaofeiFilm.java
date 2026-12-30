package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.Maofei;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiAsh;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.Team;

import static com.xxttcrystal.cube_tale_dimensional_rescue.character.MaofeiSkills.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** Integrated client film fixture. Record only game frames and resolved, non-music sound cues. */
final class MaofeiFilm implements SoundEventListener {
    private final Minecraft mc;
    private final Consumer<Consumer<ServerPlayer>> server;
    private final BiConsumer<Boolean, String> check;
    private final Path out;
    private final ExecutorService encoder = Executors.newFixedThreadPool(3);
    private final List<Future<?>> jobs = new ArrayList<>();
    private final List<String> cues = new ArrayList<>();
    private final List<Mob> pack = new ArrayList<>();
    private IceActiveSmoke.Peer friend;
    private int tick;
    private int lastFrame = -1;
    private final boolean forms = Boolean.getBoolean("cubetale.maofeiFormFilm");

    MaofeiFilm(Minecraft mc, Consumer<Consumer<ServerPlayer>> server, BiConsumer<Boolean, String> check) throws Exception {
        this.mc = mc;
        this.server = server;
        this.check = check;
        out = mc.gameDirectory.toPath().resolve("maofei-film");
        Files.createDirectories(out);
        if (Files.exists(out.resolve("cues.csv"))) throw new IllegalStateException("Archive the previous film take first");
        mc.getSoundManager().addListener(this);
        mc.options.hideGui = true;
    }

    @Override public void onPlaySound(SoundInstance sound, WeighedSoundEvents event, float range) {
        if (tick < 50 || sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS
                || !sound.getSound().getLocation().getNamespace().equals("minecraft")) return;
        var camera = mc.gameRenderer.getMainCamera();
        var offset = new net.minecraft.world.phys.Vec3(sound.getX(), sound.getY(), sound.getZ()).subtract(camera.getPosition());
        double pan = offset.length() == 0 ? 0 : -camera.getLeftVector().dot(offset.normalize().toVector3f());
        cues.add(tick + "," + sound.getLocation().getPath() + "," + sound.getSound().getLocation().getPath()
                + "," + sound.getVolume() + "," + sound.getPitch() + "," + offset.length() + "," + range + "," + pan);
    }

    void capture() {
        if (tick < 50 || tick >= 1070) return;
        int stamp = Math.round(1000 * (tick + mc.getTimer().getGameTimeDeltaPartialTick(false)));
        if (lastFrame >= 0 && stamp - lastFrame < 455) return;
        lastFrame = stamp;
        var pixels = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        var path = out.resolve("%07d.png".formatted(stamp));
        jobs.add(encoder.submit(() -> { try (pixels) { pixels.writeToFile(path); } return null; }));
    }

    boolean advance() throws Exception {
        ++tick;
        if (forms) return formFilm();
        server.accept(this::scene);
        switch (tick) {
            case 35 -> camera(mc, 4.6, 2.9, 4.8, 0, .96, .9);
            case 90 -> camera(mc, 4.7, 5.2, -2.6, 0, .3, .8);
            case 157 -> camera(mc, -3.5, 1.8, 3.5, 0, 1, 1);
            case 214 -> camera(mc, .4, 4.8, -1, .4, .45, 3.8);
            case 291 -> camera(mc, 3.2, 1.4, 3.9, 0, 1, 0);
            case 337 -> camera(mc, 7, 3, 1.8, 0, 1.6, 4.5);
            case 369 -> camera(mc, 4.7, 3.9, -2.3, 0, 1, 2.5);
            case 402 -> camera(mc, -3.2, 5.2, -4.8, 0, 2.3, 6);
            case 496 -> camera(mc, 7.5, 3.4, 2, 0, 2.3, 8);
            case 586 -> camera(mc, -.9, 4.1, -4.8, 0, 2, 8);
            case 645 -> camera(mc, 4.9, 3.8, -3, 0, .85, 1.4);
            case 712 -> camera(mc, -5, 2.2, 1, 0, 1, 1.6);
            case 782 -> camera(mc, 4.7, 3.1, 2.2, 0, .8, 1.15);
            case 876 -> camera(mc, -4, 2, 3.2, 0, 1, 1);
            case 972 -> camera(mc, 4.4, 2.5, -3, 0, 1, 1.1);
            case 1070 -> {
                for (var job : jobs) job.get();
                Files.write(out.resolve("cues.csv"), cues);
                check.accept(jobs.size() > 700, "captured frames " + jobs.size());
                for (var id : List.of("entity.bat.takeoff", "entity.vex.charge", "entity.firework_rocket.blast", "entity.arrow.hit",
                        "item.trident.return", "entity.arrow.shoot"))
                    check.accept(cues.stream().filter(c -> c.contains("," + id + ",")).count() >= 5, "heard " + id);
                for (int start : new int[]{418, 449, 480, 511, 542, 573, 604}) {
                    check.accept(cues.stream().anyMatch(c -> c.startsWith(start + ",entity.bat.takeoff,"))
                            && cues.stream().anyMatch(c -> c.startsWith(start + ",entity.vex.charge,mob/vex/charge1,")),
                            "synchronized windup " + start);
                    check.accept(cues.stream().filter(c -> c.contains(",item.trident.return,"))
                            .mapToInt(c -> Integer.parseInt(c.substring(0, c.indexOf(','))))
                            .filter(t -> t >= start + 3 && t < start + 23).distinct().count() >= 5,
                            "sustained impacts " + start);
                }
                return true;
            }
        }
        return false;
    }

    private boolean formFilm() throws Exception {
        if (tick == 1) server.accept(p -> {
            court(p);
            p.serverLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, p.server);
            move(p, 0, 0, -20, 0);
        });
        if (tick == 35) camera(mc, 1.85, 2.45, 3.3, .18, 1.55, 0);
        int shot = (tick - 62) / 100;
        int phase = (tick - 62) % 100;
        if (tick >= 62 && shot < 4) {
            if (phase == 0) {
                server.accept(p -> {
                    move(p, 0, 0, -20, 0);
                    p.setHealth(7); // No candle footsteps in the switch comparison.
                    Maofei.refresh(p);
                });
            }
            if (phase == 10) server.accept(p -> {
                check.accept(Maofei.toggle(p), "form switch " + shot);
                check.accept(!Maofei.toggle(p), "cooldown rejects duplicate " + shot);
            });
            if (shot >= 2 && phase >= 23 && phase <= 32) server.accept(p -> move(p, (phase - 22) * .185, 0, -20, 0));
        }
        if (tick != 469) return false;
        for (var job : jobs) job.get();
        Files.write(out.resolve("cues.csv"), cues);
        check.accept(jobs.size() > 300, "captured frames " + jobs.size());
        for (int i = 0; i < 4; i++) {
            int start = 72 + 100 * i;
            String event = i % 2 == 0 ? "block.amethyst_cluster.place" : "item.axe.scrape";
            var hits = cues.stream().map(line -> line.split(",")).filter(fields -> event.equals(fields[1]))
                    .filter(fields -> Integer.parseInt(fields[0]) >= start && Integer.parseInt(fields[0]) < start + 90).toList();
            check.accept(hits.size() == 3, "three " + event + " cues in shot " + i);
            if (hits.size() != 3) continue;
            for (int j = 0; j < 3; j++) {
                check.accept(Math.abs(Integer.parseInt(hits.get(j)[0]) - start - j * 5) <= 2, "onset " + i + "/" + j);
                check.accept(Math.abs(Float.parseFloat(hits.get(j)[4]) - (.94f + .06f * j)) < .001, "pitch " + i + "/" + j);
            }
        }
        return true;
    }

    private void scene(ServerPlayer p) {
        if (tick == 1) {
            court(p);
            move(p, 0, 0, 0, 0);
            friend = peer(p, "Lantern");
            var team = p.getScoreboard().addPlayerTeam("wick");
            team.setNameTagVisibility(Team.Visibility.NEVER);
            p.getScoreboard().addPlayerToTeam(p.getScoreboardName(), team);
            p.getScoreboard().addPlayerToTeam(friend.player().getScoreboardName(), team);
            move(friend.player(), 0, 2, 180, 0);
            friend.player().setHealth(8);
            Mana.setWithOverflow(p, 1500);
            p.setHealth(p.getMaxHealth());
        }
        ServerPlayer ally = friend.player();
        if (tick < 1068) ally.doTick();
        if (tick >= 215 && tick < 290) {
            double u = (tick - 215) / 74.0;
            double x = -3.7 * Math.sin(u * Math.PI * 2);
            double z = 4 - 2 * Math.cos(u * Math.PI * 2);
            float yaw = (float)Math.toDegrees(Math.atan2(Math.cos(u * Math.PI * 2) * 3.7, Math.sin(u * Math.PI * 2) * 2));
            ally.setPos(.5 + x, -60, .5 + z);
            ally.setYRot(yaw);
            ally.setYHeadRot(yaw);
            ally.setOnGround(true);
        }
        switch (tick) {
            case 66 -> cast(p, RELAY);
            case 92, 808 -> cast(p, VIGIL);
            case 118, 833 -> {
                ally.invulnerableTime = 0;
                ally.hurt(ally.damageSources().generic(), 6);
            }
            case 152, 863 -> check.accept(SpellCaster.release(p), "release " + tick);
            case 171, 915 -> cast(p, SHARE);
            case 212, 956 -> check.accept(ally.hasEffect(Maofei.CANDLE), "shared light " + tick);
            case 290 -> move(ally, 9, -4, 0, 0);
            case 313, 783 -> {
                p.setHealth(p.getMaxHealth());
                check.accept(Maofei.toggle(p), "blade switch " + tick);
                Mana.setWithOverflow(p, 1400);
            }
            case 335 -> foe(p, 0, 8, true);
            case 352 -> cast(p, FLAME);
            case 369 -> check.accept(pack.getFirst().isOnFire(), "flame hit");
            case 371 -> {
                clear();
                foe(p, 0, 4, false);
                cast(p, SLASH);
            }
            case 392 -> {
                check.accept(pack.getFirst().getHealth() < 1000, "slash hit");
                move(p, 0, 0, 0, 11);
                check.accept(SpellCaster.castChain(p, STORM, CastSource.PLAYER).succeeded(), "open rain");
            }
            case 395 -> {
                clear();
                for (int i = -1; i <= 1; i++) {
                    foe(p, i * 2, 7, false);
                    foe(p, i * 2 + .7, 9.5, false);
                }
            }
            case 418, 449, 480, 511, 542, 573, 604 -> {
                // Refill the recording targets between waves so the last cast has the same crowd.
                pack.stream().filter(Mob::isAlive).forEach(q -> q.setHealth(q.getMaxHealth()));
                move(p, 0, 0, (tick == 449 || tick == 542) ? 13 : tick == 511 ? -13 : 0, 11);
                check.accept(SpellCaster.castChain(p, STORM, CastSource.PLAYER).succeeded(), "rain " + tick);
            }
            case 642 -> {
                check.accept(SpellCaster.chainCooldown(p, STORM) > 0, "rain energy spent");
                clear();
                move(p, 0, 0, 0, 0);
                move(ally, -1.6, 1, 150, 0);
                foe(p, 1.3, 3, false);
                foe(p, -.8, 3.7, false);
            }
            case 654 -> cast(p, ASH);
            case 702 -> check.accept(p.hasEffect(MaofeiAsh.ASH) && ally.hasEffect(Maofei.CANDLE), "ash active");
            case 717, 754 -> {
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().generic(), 8);
            }
            case 798 -> move(ally, 0, 2, 180, 0);
            case 969 -> move(ally, -1.8, 1.6, 140, 0);
            case 1007 -> {
                p.invulnerableTime = 0;
                p.hurt(p.damageSources().generic(), 200);
                check.accept(p.isAlive() && Maofei.remaining(p) > 3500, "fatal switch");
            }
            case 1068 -> {
                p.server.getPlayerList().remove(ally);
                friend.embedded().finishAndReleaseAll();
            }
        }
    }

    private void cast(ServerPlayer p, net.minecraft.core.Holder<Spell> spell) {
        var result = SpellCaster.cast(p, spell, CastSource.PLAYER);
        check.accept(result.succeeded(), spell.value().id() + " " + result);
    }

    private void clear() {
        pack.forEach(Mob::discard);
        pack.clear();
    }

    private void foe(ServerPlayer p, double x, double z, boolean mobile) {
        var q = EntityType.HUSK.create(p.serverLevel());
        q.moveTo(.5 + x, -60, .5 + z, 180, 0);
        q.setYHeadRot(180);
        q.setYBodyRot(180);
        q.setBaby(false);
        q.setSilent(true);
        q.setNoAi(!mobile);
        q.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        q.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        q.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        q.setHealth(1000);
        p.serverLevel().addFreshEntity(q);
        pack.add(q);
    }

    private void court(ServerPlayer p) {
        var level = p.serverLevel();
        level.setDayTime(12500);
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT).set(false, null);
        for (int x = -17; x <= 17; x++) for (int z = -17; z <= 17; z++) {
            int edge = Math.max(Math.abs(x), Math.abs(z));
            var pos = new BlockPos(x, -61, z + 5);
            var tile = edge == 16 || edge == 12 || (Math.abs(x) == 5 && Math.abs(z) <= 12)
                    ? Blocks.WAXED_WEATHERED_CUT_COPPER : edge == 13 ? Blocks.POLISHED_BLACKSTONE_BRICKS
                    : (x + z) % 3 == 0 ? Blocks.DEEPSLATE_BRICKS : Blocks.POLISHED_DEEPSLATE;
            level.setBlock(pos, tile.defaultBlockState(), 2);
            if (edge < 14) continue;
            if (edge == 16) {
                var hedge = Blocks.SPRUCE_LEAVES.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
                for (int h = 1; h <= (Math.floorMod(x + z, 6) < 2 ? 3 : 2); h++) level.setBlock(pos.above(h), hedge, 2);
            }
            if (edge == 14) level.setBlock(pos.above(), Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState(), 2);
            if (edge != 14 || (Math.abs(x) + Math.abs(z)) % 4 != 2) continue;
            for (int h = 1; h <= 4; h++)
                level.setBlock(pos.above(h), (h == 1 || h == 4 ? Blocks.CHISELED_POLISHED_BLACKSTONE
                        : Blocks.STRIPPED_DARK_OAK_LOG).defaultBlockState(), 2);
            level.setBlock(pos.above(5), Blocks.LANTERN.defaultBlockState(), 2);
        }
        for (int x : new int[]{-6,6}) for (int z = -5; z <= 15; z += 5) {
            var pos = new BlockPos(x, -60, z);
            level.setBlock(pos, Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 2);
            level.setBlock(pos.above(), Blocks.LANTERN.defaultBlockState(), 2);
        }
    }

    void close() {
        mc.getSoundManager().removeListener(this);
        mc.options.hideGui = false;
        encoder.shutdown();
    }
}
