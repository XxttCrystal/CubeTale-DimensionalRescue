package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import org.lwjgl.stb.STBImageWrite;

import com.xxttcrystal.cube_tale_dimensional_rescue.fun.*;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;

import static com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperSkills.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** Record a real private-desktop client. Only the camera and stage are fixtures, effects run through gameplay. */
final class FunFilm implements SoundEventListener {
    static final boolean MELEE="melee".equals(System.getProperty("cubetale.funFilm"));
    private final Minecraft mc;
    private volatile int played;
    private final BiConsumer<Boolean,String> check;
    private final Path out;
    private final ExecutorService encoder = Executors.newFixedThreadPool(3);
    private final ArrayDeque<Future<?>> jobs = new ArrayDeque<>();
    private final List<String> cues = new ArrayList<>();
    private final List<Mob> pack = new ArrayList<>();
    private final List<String> stats = new ArrayList<>();
    private final List<Arrow> shots = new ArrayList<>();
    private Mob focus;
    private int serial;
    private double total, peak, beforeCut, expectedCut, lastPaid;
    // Let the existing bell field expire before filming the same cast from three closer angles.
    private static final int EXTRA=1406, TAKE=80, END=MELEE?340:EXTRA+3*TAKE;
    private static final Vec3 HOME = new Vec3(.5,-60,.5);
    private Peer friend;
    private Entity lens;
    private int tick, frames, cut;
    private int previous = -1;
    private final int filter = STBImageWrite.stbi_write_force_png_filter.get(0);

    FunFilm(Minecraft mc, BiConsumer<Boolean,String> check) throws Exception {
        this.mc = mc;
        this.check = check;
        out = mc.gameDirectory.toPath().resolve((MELEE?"melee-":"knell-") + System.currentTimeMillis());
        Files.createDirectories(out);
        mc.getSoundManager().addListener(this);
        mc.options.hideGui = true;
        // Fixed horizontal filtering is lossless and avoids trying all five PNG filters for every frame.
        STBImageWrite.stbi_write_force_png_filter.put(0, 1);

    }

    @Override public void onPlaySound(SoundInstance sound, WeighedSoundEvents event, float range) {
        var name = sound.getSound().getLocation();
        if (tick<45 || sound.getSource()==SoundSource.MUSIC || sound.getSource()==SoundSource.RECORDS
                || !name.getNamespace().equals("minecraft") || name.getPath().startsWith("music/")) return;
        var camera = mc.gameRenderer.getMainCamera();
        var delta = new Vec3(sound.getX(),sound.getY(),sound.getZ()).subtract(camera.getPosition());
        boolean spatial = sound.getAttenuation() != SoundInstance.Attenuation.NONE;
        double pan = !spatial || delta.lengthSqr()<1e-6 ? 0 : -camera.getLeftVector().dot(delta.normalize().toVector3f());
        cues.add(tick + "," + sound.getLocation().getPath() + "," + name.getPath() + "," + sound.getVolume() + ","
                + sound.getPitch() + "," + (spatial ? delta.length() : 0) + "," + range + "," + pan);
    }

    void capture() {
        if (tick < 45 || tick >= END || tick>=1336 && tick<EXTRA) return;
        int stamp = Math.round(1000 * (tick + mc.getTimer().getGameTimeDeltaPartialTick(false)));
        // Retain sub-tick samples of both edges before and after the single crossing flash.
        int interval=MELEE?90:tick>=927 && tick<=964 || tick>=EXTRA ? 180 : 495;
        if (previous>=0 && stamp-previous<interval) return;
        previous=stamp;
        frames++;
        var image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        var target = out.resolve("%07d.png".formatted(stamp));
        jobs.add(encoder.submit(() -> { try (image) { image.writeToFile(target); } return null; }));
        if (jobs.size()>18) {
            try { jobs.removeFirst().get(); }
            catch (Exception e) { throw new IllegalStateException(e); }
        }
    }

    boolean advance() throws Exception {
        // Server ticks drive all combat. Use client ticks plus their partials for smooth, monotone pans.
        // Resynchronise at hard cuts only so a single busy server tick never jumps the camera mid-shot.
        if (tick < 30) tick = played;
        else tick++;
        if (!MELEE && cut+1 < CUTS.length && tick == CUTS[cut+1].at && Math.abs(tick-played)>1)
            tick = Math.max(tick-1, played);
        if (tick>=30 && tick<END) {
            if (MELEE) meleeFrame();
            else frame();
        }
        if (tick<END || played<END) return false;
        while (!jobs.isEmpty()) jobs.removeFirst().get();
        Files.write(out.resolve("cues.csv"),cues);
        Files.write(out.resolve("values.csv"),stats);
        if (MELEE) {
            check.accept(frames>660,"native melee frames "+frames+" in "+out.getFileName());
            check.accept(cues.stream().anyMatch(s->s.contains(",entity.player.attack.")),"melee impact audio");
            return true;
        }
        check.accept(cues.stream().anyMatch(s->s.contains(",block.amethyst_block.break,")),"wall impact audio");
        check.accept(frames>1100,"native frames "+frames+" in "+out.getFileName());
        var bells=cues.stream().filter(s->s.contains(",block.bell.use,"))
                .map(s->Integer.parseInt(s.substring(0,s.indexOf(',')))).toList();
        check.accept(bells.stream().anyMatch(t->t>=985 && t<1013),"audible bell spawn "+bells);
        check.accept(bells.stream().filter(t->t>=1013 && t<1280).count()>=6,"all six bell swings audible");
        check.accept(bells.stream().anyMatch(t->t>=1280),"audible final bell");
        check.accept(cues.stream().anyMatch(s->s.contains(",entity.player.attack.strong,")),"skill hit confirmation sound");
        return true;
    }

    void close() {
        mc.getSoundManager().removeListener(this);
        if (mc.player!=null) mc.setCameraEntity(mc.player);
        mc.options.hideGui=false;
        encoder.shutdown();
        STBImageWrite.stbi_write_force_png_filter.put(0, filter);
    }

    // Each shot uses a camera-only marker, with no interaction with the user's input or actual viewport.
    private record Shot(int at, double x, double y, double z, double ax, double ay, double az,
                        double driftX, double driftY, double driftZ) {}
    private static final Shot[] CUTS = {
        new Shot(30, 4,1.7,1, 0,1.13,-3, -4.81,.14,-.54),
        new Shot(93, -1.39,2.12,1.2, 0,1.19,-3, 2.1,.3,.73),
        new Shot(129, -2.85,2.2,-7.43, 0,1.32,-3.25, 1.3,.18,1.7),
        new Shot(145, -2.34,2.18,-5.62, 0,1.32,-4.61, .3,.47,5.82),
        new Shot(155, 3.2,1.8,.82, 0,1.18,2, -.41,.54,-1.25),
        new Shot(174, .8,2.95,-8.72, 0,1.12,-.5, -2,.36,1.2),
        new Shot(193, -3.43,3.15,-4.51, 0,1.24,-3.88, .36,.88,7.21),
        new Shot(203, 3.37,1.86,4.52, 0,1.18,3.45, .64,.44,2.92),
        new Shot(209, 2.96,2.32,8.24, 0,1.4,10.75, -.53,.76,.26),
        new Shot(241, 3.12,1.62,-1.98, 0,1.17,-5, -1.61,.6,.7),
        new Shot(277, 8.05,3.65,-3.55, 0,1.76,0, .2,1,6.6),
        new Shot(333, 3.1,3.26,2.37, 0,1.56,9, -1.44,-.24,2.98),
        new Shot(357, 1.37,3.37,8.14, 0,1.93,8.68, .44,.44,2.3),
        new Shot(377, 10,5.4,2.1, 0,1.26,0, -1.5,-.27,-4),
        new Shot(400, -3,2.41,-2, 0,1.16,-5, 1,.06,.25),
        new Shot(424, 3.85,2.58,-1.19, 0,1.53,1, -1.1,.21,-1.32),
        new Shot(456, -8.6,10.5,-4, 0,1,2, 4.3,1,-2),
        new Shot(482, 2.75,3.9,4.7, -.84,1.27,2.82, -.73,.28,.69),
        new Shot(495, 4,3.2,-5.8, -.4,1.3,1.3, 1.22,.9,1),
        new Shot(521, 9.43,6.2,-3, 3.3,1,4, 1.8,-1.5,3.4),
        new Shot(577, -4.45,2.57,-4, 0,1.17,-8, 1.8,.54,.1),
        new Shot(597, 6.3,8.3,-1.8, 0,.1,8.1, -.81,-1,1.44),
        new Shot(621, 4.82,3.32,5.17, 0,1.09,7.88, -.4,-.49,1.1),
        new Shot(656, -13,6,2, 0,1,0, .4,1.2,-5.3),
        new Shot(698, -4.98,2.94,-10, 0,1.15,-6.24, .7,1.17,-.1),
        new Shot(713, 13.45,6.22,-3, 0,1,0, -1,1.7,5),
        new Shot(787, -2.52,2,3.45, 0,1.33,6, 2.03,.05,-.71),
        new Shot(819, -6.5,5.49,-.5, 0,1,1, -.68,-1.4,3.7),
        new Shot(870, 4.12,2.19,1.8, 0,1.2,1, .6,1.21,1.4),
        new Shot(916, -6.51,3.88,-1.92, 0,1.15,1, .43,-.44,.76),
        new Shot(924, -7.96,2.48,-1.15, 0,1.26,1, .48,-.22,.75),
        new Shot(976, 6.1,4.5,-7.3, 0,1,-2, -2.3,.9,-1.4),
        new Shot(1003, 9.5,16.42,-14, 0,0,-3, -10,1.08,-2),
        new Shot(1031, 5.92,2.38,-3.3, 0,1.37,.23, -.66,.85,4.13),
        new Shot(1066, 1.37,2.45,-6.45, 0,1.28,2, -3.11,.42,-1.9),
        new Shot(1109, -5.4,2.61,3.25, 0,1.21,.5, 1.31,-.21,2.16),
        new Shot(1149, 3.92,4.3,7.3, 0,1.2,1.21, -3.8,-1.36,.91),
        new Shot(1190, -4.6,3.1,-5.9, 0,1.05,.47, -1.26,.99,3.3),
        new Shot(1231, 4,1.82,4.86, 0,1.33,1.4, -1.5,1.6,1.22),
        new Shot(1272, 9.46,19,16.47, 0,0,1.1, -5.4,2.6,2.81),
        new Shot(1295, -6.75,3.1,-5.6, 0,3.41,3, 2.53,1.28,-1.41),
        new Shot(1318, -3.24,1.5,-.21, 0,1.15,-3, .64,.12,.23),
        new Shot(EXTRA, -.37,1.84,2.46, 0,1.49,5.9, 0,0,0),
        new Shot(EXTRA+TAKE, -3.36,1.94,3.68, 0,1.45,5.7, .34,.06,-.57),
        new Shot(EXTRA+2*TAKE, 2.85,2.13,2.86, .12,1.52,5.62, -.91,-.31,-.32)
    };

    private void frame() {
        int before=cut;
        while (cut+1<CUTS.length && tick>=CUTS[cut+1].at) cut++;
        var s=CUTS[cut];
        double end=cut+1<CUTS.length ? CUTS[cut+1].at : END;
        if (end==EXTRA) end=1336;
        double u=Math.min(1,(tick-s.at)/(end-s.at));
        u=u*.35+u*u*(3-2*u)*.65;
        // Pan along the actual line of travel, keeping both ends of each close-up in frame.
        double follow=switch (s.at) {
            case 145 -> 5.88*u;
            case 193 -> 6.86*u;
            case 203 -> 5.24*Math.min(1,u*4.2);
            default -> 0;
        };
        camera(s,u,cut!=before,follow);
    }

    private void camera(Shot s,double u,boolean hard,double follow) {
        var at=new Vec3(s.x+u*s.driftX,s.y+u*s.driftY,s.z+u*s.driftZ);
        var aim=new Vec3(s.ax,s.ay,s.az+follow).subtract(at);
        hard=hard || lens==null;
        if (lens==null) lens=EntityType.MARKER.create(mc.level);
        lens.setOldPosAndRot();
        lens.setPos(at.add(.5,-60,.5));
        float yaw=(float)-Math.toDegrees(Math.atan2(aim.x,aim.z));
        lens.setYRot(hard?yaw:lens.getYRot()+Mth.wrapDegrees(yaw-lens.getYRot()));
        lens.setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));
        if (hard) lens.setOldPosAndRot();
        if (mc.getCameraEntity()!=lens) mc.setCameraEntity(lens);
    }

    void server(ServerPlayer p) {
        if (p==null || played>=END) return;
        int t=played+1;
        if (friend!=null) friend.player().doTick();
        if (MELEE) meleeScene(p,t);
        else scene(p,t);
        stats.add(t+","+Fun10156.spirit(p)+","+Fun10156.energy(p)+","+p.getHealth()+","+Math.round(Mana.get(p))
                +","+serial+","+DeathKnell.echo(p)+","+total+","+peak+","+lastPaid);
        played=t;
    }

    // Six real views of the selected starter. The first two swings are deliberate misses.
    private static final Shot[] MELEE_CAMERAS={
        new Shot(30,-2.68,1.75,2.87, 0,1.29,-.99, 1.84,.29,.21),
        new Shot(94,0,0,0, 0,0,0, 0,0,0),
        new Shot(142,-2.21,2.94,-4.29, 0,1.04,-.19, 1.46,.23,-.52),
        new Shot(192,4.15,1.75,.42, 0,1.12,-.11, -.12,.89,1.33),
        new Shot(242,0,0,0, 0,0,0, 0,0,0),
        new Shot(290,2.86,2.48,-3.38, 0,1.08,-.24, .84,-.76,1.19)
    };
    private volatile int enemy=-1;
    private int hits;

    private void meleeScene(ServerPlayer p,int t) {
        if (t==1) {
            court(p);
            move(p,0,-1.25,0,3);
            outfit(p,false);
            check.accept(Fun10156.owner(p) && p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE),"selected Fun with Eclipse");
        } else if (t==36) {
            p.server.tickRateManager().setTickRate(7);
        } else if (t==89) {
            focus=foe(p,0,1.08);
            enemy=focus.getId();
        } else if (t==238) {
            p.setMainArm(net.minecraft.world.entity.HumanoidArm.LEFT);
        } else if (t==END) {
            p.server.tickRateManager().setTickRate(20);
            p.setMainArm(net.minecraft.world.entity.HumanoidArm.RIGHT);
            check.accept(hits==10,"ten separate melee hits "+hits);
            check.accept(p.getMainHandItem().getDamageValue()==0,"unbreakable after melee sequence");
            check.accept(p.level().getEntitiesOfClass(ScytheWave.class,p.getBoundingBox().inflate(24)).isEmpty(),
                    "no bonus projectile");
        }
    }

    void meleeHit(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        if (MELEE && e.getEntity()==focus && e.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) {
            hits++;
            check.accept(e.getNewDamage()>0,"hit "+hits+" dealt "+e.getNewDamage()+" at "+played);
        }
    }

    private void meleeFrame() {
        int before=cut;
        while (cut+1<MELEE_CAMERAS.length && tick>=MELEE_CAMERAS[cut+1].at) cut++;
        boolean first=cut==1 || cut==4;
        if (tick==83) {
            mc.getToasts().clear();
            mc.gui.getChat().clearMessages(false);
        }
        mc.options.hideGui=!first;
        if (tick==30 || before!=cut) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.fov().set(first?70:47);
        }
        if (first) {
            if (mc.getCameraEntity()!=mc.player) mc.setCameraEntity(mc.player);
        } else {
            var shot=MELEE_CAMERAS[cut];
            int end=cut+1<MELEE_CAMERAS.length ? MELEE_CAMERAS[cut+1].at : END;
            camera(shot,(double)(tick-shot.at)/(end-shot.at),before!=cut,0);
        }
        switch (tick) {
            case 57,79 -> {
                mc.player.resetAttackStrengthTicker();
                net.neoforged.neoforge.common.CommonHooks.onEmptyLeftClick(mc.player);
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
            case 105,127,153,175,203,225,253,275,301,323 -> {
                var victim=Objects.requireNonNull(mc.level.getEntity(enemy));
                boolean left=mc.player.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
                check.accept(left==(cut>=4) && mc.player.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE),
                        "Eclipse "+(left?"left":"right")+" "+(first?"first":"third")+" at "+tick);
                mc.gameMode.attack(mc.player,victim);
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
        }
    }

    private void scene(ServerPlayer p,int t) {
        switch (t) {
            case 1 -> {
                court(p);
                check.accept(Fun10156.owner(p),"Fun10156 selected");
                move(p,0,-3,0,0);
                outfit(p,false);
                check.accept(p.getMainHandItem().is(RescueItems.ECLIPSE_SCYTHE),"Eclipse from selection");
                // Preserve the stage's 20 points before the passive, including Eclipse's +9.
                p.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(11);
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(850);
                p.setHealth(6);
                ready(p);
            }
            case 100 -> {
                p.invulnerableTime=0;
                p.hurt(p.damageSources().generic(),1000);
                check.accept(p.isAlive() && Fun10156.reprieve(p)>0 && Fun10156.spirit(p)==0,"lethal rescue");
            }
            case 126 -> {
                ready(p);
                move(p,0,-5,0,0);
                focus=foe(p,0,2);
                foe(p,0,5);
                foe(p,0,8);
            }
            case 146 -> wave(p,false);
            case 182 -> check.accept(focus.getHealth()<900 && pack.getLast().getHealth()==900,"normal stops");
            case 194 -> {
                for (int x=-1;x<=1;x++) for (int h=0;h<3;h++)
                    p.serverLevel().setBlockAndUpdate(new BlockPos(x,-60+h,11),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                wave(p,true);
            }
            case 234 -> {
                check.accept(pack.getLast().getHealth()<900,"piercing wave");
                for (int x=-1;x<=1;x++) for (int h=0;h<3;h++)
                    p.serverLevel().removeBlock(new BlockPos(x,-60+h,11),false);
            }
            case 239 -> {
                clear();
                ready(p);
                wall(p,true);
                focus=foe(p,0,12);
            }
            case 259 -> chain(p,RECALL,null,false);
            case 274 -> {
                p.connection.teleport(.5,-59.7,-4.5,0,8);
                p.setOnGround(false);
                p.getAbilities().flying=true;
                p.onUpdateAbilities();
            }
            case 330 -> check.accept(p.getZ()>5 && Fun10156.phased(p),"ghost crossed solid wall");
            case 341,347,353,359,365,371 -> wave(p,false);
            case 389 -> {
                check.accept(focus.getHealth()<900,"spectral hit");
                chain(p,RECALL,null,false);
                check.accept(Fun10156.spirit(p)>0 && p.getZ()<0,"return to double and refund");
            }
            case 421 -> {
                clear();
                wall(p,false);
                move(p,0,-4,0,2);
                ready(p);
                focus=foe(p,0,1);
                for (int side:new int[]{1,-1}) {
                    attracted(p,side*6.8,1.75);
                    attracted(p,side*4.5,8);
                }
            }
            case 434 -> {
                p.swing(InteractionHand.MAIN_HAND,true);
                var result=SpellCaster.cast(p,SOUL,CastSource.PLAYER,SpellTarget.EntityTarget.of(focus));
                check.accept(result.succeeded(),"soul capture "+result.failure());
            }
            case 489 -> check.accept(pack.getLast().distanceToSqr(HOME.add(0,0,1))<48,"nearby enemies pulled");
            case 492 -> wave(p,true);
            case 515 -> check.accept(focus.getHealth()<900,"damage transferred to owner");
            case 526 -> focus.teleportTo(9.5,-60,8.5);
            case 540 -> check.accept(focus.getX()<6 && focus.getHealth()<880,"tether breaks and pulls back");
            case 573 -> {
                clear();
                ready(p);
                move(p,0,-8,0,0);
                friend=peer(p,"Ferryman");
                var team=p.getScoreboard().addPlayerTeam("passengers");
                team.setNameTagVisibility(Team.Visibility.NEVER);
                p.getScoreboard().addPlayerToTeam(p.getScoreboardName(),team);
                p.getScoreboard().addPlayerToTeam(friend.player().getScoreboardName(),team);
                move(friend.player(),-1.7,-8,0,0);
                outfit(friend.player(),true);
                foe(p,1.8,-7.1);
                foe(p,1.7,-9);
                foe(p,0,9);
                foe(p,-2,9.4);
            }
            case 598,704 -> chain(p,RETURN,null,false);
            case 632 -> check.accept(p.getZ()>7 && friend.player().getZ()>7,"ally crosses");
            case 670 -> chain(p,RETURN,null,false);
            case 686 -> check.accept(p.getZ()<0 && friend.player().getZ()<0,"both return");
            case 697 -> {
                ready(p);
                move(p,0,-8,0,0);
            }
            case 752 -> chain(p,RETURN,null,true);
            case 771 -> check.accept(p.getZ()<0 && friend.player().getZ()>0,"only caster returns");
            case 784 -> {
                clear();
                p.server.getPlayerList().remove(friend.player());
                friend.embedded().finishAndReleaseAll();
                friend=null;
                p.removeEffect(MobEffects.DAMAGE_BOOST);
                p.removeEffect(MobEffects.DIG_SPEED);
                ready(p);
                move(p,0,-4,0,0);
                focus=foe(p,0,1);
                // Keep the executed mob's death particles out of the close-up of the hood.
                foe(p,0,-1.45).setHealth(28);
            }
            case 795 -> chain(p,SWAP,SpellTarget.EntityTarget.of(focus),false);
            case 813 -> check.accept(!pack.getLast().isAlive(),"death line executes");
            case 848,898 -> chain(p,SWAP,null,false);
            case 932 -> chain(p,SWAP,null,true);
            case 954 -> check.accept(focus.getHealth()<660,"mirror attacks");
            case 972 -> {
                clear();
                ready(p);
                move(p,0,-3,0,0);
                focus=foe(p,-1.45,1);
                foe(p,1.5,1.5);
                foe(p,-.6,4.1);
                foe(p,1.25,3.75);
                for (int i=-2;i<=2;i++) foe(p,i*3.6,8+Math.cos(i)).setHealth(155);
            }
            case 990 -> chain(p,TOLLS,null,false);
            case 1286 -> {
                double hp=focus.getHealth();
                chain(p,TOLLS,new SpellTarget.PositionTarget(HOME.add(0,0,3)),false);
                serial=7;
                lastPaid=hp-focus.getHealth();
                check.accept(Math.abs(lastPaid-(total+peak))<.02 && total>0,
                        "last toll "+(total+peak)+", paid "+lastPaid);
            }
        }
        if (t>=EXTRA) switch ((t-EXTRA)%TAKE) {
            case 0 -> {
                clear();
                ready(p);
                move(p,0,-4,0,0);
                focus=foe(p,0,1);
            }
            case 6 -> chain(p,SWAP,SpellTarget.EntityTarget.of(focus),false);
            case 39 -> {
                beforeCut=focus.getHealth();
                expectedCut=2*Math.max(0,4*p.getAttributeValue(Attributes.ATTACK_DAMAGE)
                        *ModAttributes.value(p,"spell_power")*ModAttributes.value(p,"dark_power"));
                chain(p,SWAP,null,true);
            }
            case 73 -> check.accept(expectedCut>0 && Math.abs(beforeCut-focus.getHealth()-expectedCut)<.02,
                    "close-up simultaneous blades "+(beforeCut-focus.getHealth())+" / "+expectedCut);
        }
        if (t>=277 && t<=328) {
            double f=(t-276)/52d;
            double height=Math.min(1,4*f);
            Vec3 next=HOME.add(0,.3+height,-5+10*f*f*(3-2*f));
            p.setDeltaMovement(Vec3.ZERO);
            p.move(MoverType.SELF,next.subtract(p.position()));
            p.connection.teleport(p.getX(),p.getY(),p.getZ(),0,10);
        }
        if (t>=463 && t<=489) {
            double u=(t-463)/26d;
            focus.teleportTo(.5-2.8*u,-60,1.5+4.6*u);
        }
        if (t>=815 && t<=843) {
            double u=(t-815)/28d;
            move(p,2*u*u*(3-2*u),-4,18*(float)u,0);
        }
        if (t>=1013 && t<=1244) {
            int beat=(t-1013)/42;
            int step=(t-1013)%42;
            if (step==0) volley(p);
            if (step==7) {
                int loss=new int[]{20,40,30,70,50,60}[beat];
                var victim=pack.get(beat%4);
                victim.setHealth(victim.getHealth()-loss);
            }
            if (step==21) {
                chain(p,TOLLS,null,false);
                double echo=DeathKnell.echo(p);
                check.accept(echo>0,"echo "+(beat+1)+" = "+echo);
                check.accept(shots.stream().allMatch(Entity::isRemoved),"cleared volley "+(beat+1));
                total+=echo;
                peak=Math.max(peak,echo);
                serial=beat+1;
            }
        }
    }

    private void ready(ServerPlayer p) {
        Fun10156.refresh(p);
        Mana.set(p,Mana.max(p));
        SpellCaster.clearCooldowns(p);
    }

    private void chain(ServerPlayer p, Holder<SpellChain> spell, SpellTarget target, boolean sneaking) {
        p.setShiftKeyDown(sneaking);
        p.swing(InteractionHand.MAIN_HAND,true);
        var result=SpellCaster.castChain(p,spell,CastSource.PLAYER,target);
        p.setShiftKeyDown(false);
        check.accept(result.succeeded(),(played+1)+" "+spell.value().id()+" "+result.failure());
    }

    private void wave(ServerPlayer p,boolean wide) {
        p.setShiftKeyDown(wide);
        p.swing(InteractionHand.MAIN_HAND,true);
        boolean ok=FunReview.wave(p);
        p.setShiftKeyDown(false);
        check.accept(ok,"wave at "+(played+1));
    }

    private void volley(ServerPlayer p) {
        shots.clear();
        for (int i=-2;i<=2;i++) {
            Arrow a=new Arrow(p.serverLevel(),focus,Items.ARROW.getDefaultInstance(),null);
            a.setPos(HOME.add(i*.92,2.42-.09*Math.abs(i),4.72));
            a.setDeltaMovement(0,-.035,-.68);
            a.setNoGravity(true);
            p.serverLevel().addFreshEntity(a);
            shots.add(a);
        }
    }

    private static void outfit(ServerPlayer p, boolean guest) {
        p.setItemSlot(EquipmentSlot.HEAD,(guest ? Items.DIAMOND_HELMET : Items.NETHERITE_HELMET).getDefaultInstance());
        p.setItemSlot(EquipmentSlot.CHEST,(guest ? Items.DIAMOND_CHESTPLATE : Items.NETHERITE_CHESTPLATE).getDefaultInstance());
        p.setItemSlot(EquipmentSlot.LEGS,(guest ? Items.DIAMOND_LEGGINGS : Items.NETHERITE_LEGGINGS).getDefaultInstance());
        p.setItemSlot(EquipmentSlot.FEET,(guest ? Items.DIAMOND_BOOTS : Items.NETHERITE_BOOTS).getDefaultInstance());
    }
    private Mob foe(ServerPlayer p,double x,double z) {
        var q=EntityType.PILLAGER.create(p.serverLevel());
        q.moveTo(.5+x,-60,.5+z,180,0);
        q.setYHeadRot(180);
        q.setYBodyRot(180);
        q.setNoAi(true);
        q.setSilent(true);
        q.getAttribute(Attributes.MAX_HEALTH).setBaseValue(900);
        q.setHealth(900);
        q.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        p.serverLevel().addFreshEntity(q);
        pack.add(q);
        return q;
    }
    private void attracted(ServerPlayer p,double x,double z) {
        var q=foe(p,x,z);
        q.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        q.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        q.setNoAi(false);
    }
    private void clear() {
        pack.forEach(Entity::discard);
        pack.clear();
    }
    private void wall(ServerPlayer p,boolean show) {
        for (int x=-3;x<=3;x++) for (int h=0;h<=4;h++) {
            var tile=h==4 ? (Math.abs(x)==3?Blocks.SOUL_LANTERN:Blocks.AIR)
                    : h==3 || Math.abs(x)==3 ? Blocks.CHISELED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS;
            p.serverLevel().setBlock(new BlockPos(x,-60+h,0),(show?tile:Blocks.AIR).defaultBlockState(),2);
        }
    }
    private void court(ServerPlayer p) {
        var level=p.serverLevel();
        level.setDayTime(15300);
        level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(false,null);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,null);
        for (int x=-23;x<=23;x++) for (int z=-23;z<=23;z++) {
            var pos=new BlockPos(x,-61,z);
            double r=Math.hypot(x,z);
            int side=Math.max(Math.abs(x),Math.abs(z));
            int along=Math.min(Math.abs(x),Math.abs(z));
            boolean ray=along==0 || along==side;
            var tile= r>15.5 ? Blocks.DEEPSLATE_TILES : r<4.25 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS;
            if (Math.abs(r-4.5)<.45 || Math.abs(r-13)<.49 || Math.abs(r-16)<.5) tile=Blocks.WAXED_OXIDIZED_CUT_COPPER;
            if (ray && (Math.abs(r-7)<1 || Math.abs(r-13)<1)) tile=Blocks.GILDED_BLACKSTONE;
            if ((Math.abs(r-9)<.6 || r>17) && ray) tile=Blocks.SEA_LANTERN;
            if (Math.abs(r-10.5)<.55 || along==1 && side>14) tile=Blocks.POLISHED_BLACKSTONE;
            level.setBlock(pos,tile.defaultBlockState(),2);
            if (side!=20) continue;
            int k=along%5;
            int height=k==0?10:1;
            for(int h=1;h<=height;h++) {
                var material=h==1 || h==2 || h==8 ? Blocks.CHISELED_POLISHED_BLACKSTONE
                        : h==10?Blocks.SOUL_LANTERN:h==7?Blocks.WAXED_EXPOSED_COPPER:Blocks.POLISHED_BASALT;
                level.setBlock(pos.above(h),material.defaultBlockState(),2);
            }
            if(k!=0) {
                if(k==1 || k==4) level.setBlock(pos.above(7),Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),2);
                level.setBlock(pos.above(8),Blocks.DEEPSLATE_TILES.defaultBlockState(),2);
                level.setBlock(pos.above(9),Blocks.WAXED_OXIDIZED_CUT_COPPER.defaultBlockState(),2);
            }
        }
        for(int i=0;i<16;i++) {
            double a=i*Math.PI/8;
            var pos=new BlockPos((int)Math.round(16*Math.cos(a)),-60,(int)Math.round(16*Math.sin(a)));
            level.setBlock(pos,Blocks.CHISELED_DEEPSLATE.defaultBlockState(),2);
            level.setBlock(pos.above(),Blocks.GILDED_BLACKSTONE.defaultBlockState(),2);
            level.setBlock(pos.above(2),(i%2==0?Blocks.SOUL_LANTERN:Blocks.LANTERN).defaultBlockState(),2);
        }
    }
}
