package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.white.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.item.ItemEntity;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.DragonPose;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import static com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** In-world capture. The marker is local and never changes the shooter's aim. */
final class DragonReview {
    private final Minecraft mc;
    private final Consumer<Consumer<ServerPlayer>> server;
    private final BiConsumer<Boolean,String> check;
    private int tick;
    private final java.util.Set<String> sounds = java.util.concurrent.ConcurrentHashMap.newKeySet();

    void hear(String path) {
        if (tick>=190 && tick<237) sounds.add(path);
    }
    private float recoil, after;
    private double baseSpeed,baseFov;
    private void motion(String label,boolean charging) {
        double speed=mc.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        double fov=mc.player.getFieldOfViewModifier();
        if(baseSpeed==0) { baseSpeed=speed; baseFov=fov; }
        double factor=speed/baseSpeed;
        check.accept(Math.abs(factor-(charging?.1:1))<1e-5 && Math.abs(fov-baseFov)<1e-5,
                label+" speed "+speed+" factor "+factor+" FOV "+fov);
    }
    private float lastSpin=-1;
    private int spinTicks;
    private void longDraw() throws Exception {
        var spin=com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Styx.class
                .getDeclaredMethod("spin",net.minecraft.world.entity.LivingEntity.class,float.class);
        spin.setAccessible(true);
        for(float part:new float[]{0,.25f,.5f,.75f}) {
            float now=(float)spin.invoke(null,mc.player,part);
            if(now<=lastSpin)throw new AssertionError("backwards spin "+lastSpin+" to "+now);
            lastSpin=now;
        }
        if (mc.player.getTicksUsingItem()==20) spinTicks++;
    }
    void sampleRoll(float roll) {
        if(tick>=191 && tick<=205)recoil=Math.max(recoil,Math.abs(roll));
        if(tick>=212 && tick<236)after=Math.max(after,Math.abs(roll));
    }
    private final java.util.concurrent.ExecutorService encoder = new java.util.concurrent.ThreadPoolExecutor(
            2, 2, 0L, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.ArrayBlockingQueue<>(10),
            new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
    private final java.util.List<java.util.concurrent.Future<?>> frames = new java.util.ArrayList<>();
    private final boolean sync;
    private final ParticleStatus density;

    DragonReview(Minecraft game, Consumer<Consumer<ServerPlayer>> server,
                 BiConsumer<Boolean,String> check) {
        this.mc = game;
        this.server = server;
        this.check = check;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.fov().set(70);
        mc.options.bobView().set(false);
        density = mc.options.particles().get();
        sync = mc.options.enableVsync().get();
        mc.options.enableVsync().set(false);
        mc.options.hideGui = false;
        mc.player.getInventory().selected = 0;
    }

    private void reset(ServerPlayer p) {
        SpellCaster.refresh(p, CharacterSkills.available(p));
        Mana.set(p, Mana.max(p));
        move(p,0,0,0,0);
    }

    boolean step() throws Exception {
        ++tick;
        switch (tick) {
            case 35,58,122,191,526,645,696,807 -> {
                try { check.accept(true,new BowContactCheck().measure(mc.player,tick)); }
                catch (ReflectiveOperationException | RuntimeException | AssertionError e) { check.accept(false,"contact "+e); }
            }
            case 16 -> motion("before",false);
            case 112,161 -> motion("forced charge "+tick,true);
            case 215 -> motion("after forced shot",false);
            case 452 -> motion("before manual charge",false);
            case 476,537 -> motion("manual charge "+tick,true);
            case 561 -> motion("after manual shot",false);
        }
        switch (tick) {
            case 1 -> server.accept(p -> {
                p.getAttribute(ModAttributes.get("max_mana")).setBaseValue(700);
                reset(p);
                move(p,0,0,0,-5.5f);
                for(int i=-9;i<=9;i++) for(int y=-60;y<=-51;y++)
                    p.serverLevel().setBlockAndUpdate(new BlockPos(i,y,34), Blocks.DEEPSLATE_BRICKS.defaultBlockState());
            });
            case 18 -> { mc.options.hideGui = true; camera(mc,-2.2,1.3,1.15,0,1,0); }
            case 26 -> {
                mc.options.hideGui = false;
                mc.setCameraEntity(mc.player);
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
            }
            case 55 -> {
                check.accept(mc.player.getTicksUsingItem()>=20,"ordinary bow reached full draw");
                mc.options.hideGui = true;
                camera(mc,-2.45,1.55,.35,0,1.23,.38);
            }
            case 61 -> camera(mc,-1.3,1.75,2.7,0,1.36,.38);
            case 65 -> mc.setCameraEntity(mc.player);
            case 68 -> {
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(mc.player);
                camera(mc,5,3.1,13,0,2.1,13);
            }
            case 77 -> camera(mc,4.3,2.55,30,0,1.65,31);
            case 93 -> {
                mc.options.hideGui = false;
                mc.setCameraEntity(mc.player);
                check.accept(mc.player.getMainHandItem().getDamageValue()==0 && !mc.player.getMainHandItem().isDamageableItem(),"ordinary shot without wear");
                server.accept(p -> {
                    reset(p);
                    p.serverLevel().setDayTime(12200);
                    check.accept(SpellCaster.cast(p,ARROW,CastSource.PLAYER).succeeded(),"dragon charge");
                });
            }
            case 117 -> { mc.options.hideGui = true; camera(mc,-3.1,1.36,-.35,0,1.16,.6); }
            case 135 -> camera(mc,-3.7,1.98,3.33,0,.99,.72);
            case 155 -> { mc.options.hideGui = false; mc.setCameraEntity(mc.player); }
            case 166 -> { mc.options.hideGui = true; camera(mc,-1.35,4.7,-1.65,0,.3,.4); }
            case 177 -> camera(mc,-3.8,1.52,.25,0,1.12,.6);
            case 196 -> camera(mc,-12,3.25,17,0,1.55,17);
            case 204 -> camera(mc,-7.3,3.15,26.8,0,1.6,29.7);
            case 240 -> {
                System.out.println("Dragonpiercer sound events "+sounds);
                check.accept(recoil>.01 && after<.0001,"impact shake peak roll "+recoil+" then "+after);
                server.accept(p -> {
                    check.accept(!SpellCaster.isCasting(p) && SpellCaster.cooldown(p,ARROW)>0,"forced shot");
                    reset(p);
                    p.serverLevel().setDayTime(1000);
                    check.accept(SpellCaster.cast(p,NIGHT,CastSource.PLAYER).succeeded(),"night");
                });
                camera(mc,3,1.55,2,0,1,0);
            }
            case 253 -> server.accept(p -> check.accept(SpellCaster.castChain(p,PETALS,CastSource.PLAYER).succeeded(),"petals"));
            case 268 -> {
                camera(mc,9,5,4,0,2.4,4);
                server.accept(p -> {
                    move(p,0,0,0,35);
                    check.accept(SpellCaster.castChain(p,RECALL,CastSource.PLAYER).succeeded(),"storm");
                });
            }
            case 295 -> server.accept(p -> check.accept(SpellCaster.castChain(p,RECALL,CastSource.PLAYER).succeeded(),"recall"));
            case 314 -> {
                camera(mc,6.5,4,3,0,2.3,8);
                server.accept(p -> {
                    reset(p);
                    move(p,0,0,0,5);
                    dummy(p,0,8);
                });
            }
            case 320 -> server.accept(p -> check.accept(SpellCaster.cast(p,SWORDS,CastSource.PLAYER).succeeded(),"swords"));
            case 421 -> {
                mc.setCameraEntity(mc.player);
                mc.options.hideGui=false;
                mc.setScreen(new InventoryScreen(mc.player));
            }
            case 431 -> {
                mc.setScreen(null);
                mc.options.hideGui=true;
                server.accept(p -> {
                    var it = new ItemEntity(p.serverLevel(),.5,-59.72,4.5,p.getMainHandItem().copy(),0,0,0);
                    it.setNeverPickUp();
                    p.serverLevel().addFreshEntity(it);
                });
                camera(mc,-.84,.49,4.3,0,.22,4);
            }
            case 447 -> {
                mc.setCameraEntity(mc.player);
                mc.options.hideGui=false;
                mc.player.getInventory().selected=2;
                mc.options.particles().set(ParticleStatus.MINIMAL);
                server.accept(p -> {
                    reset(p);
                    p.getInventory().selected=2;
                    p.serverLevel().setDayTime(18000);
                    move(p,4,0,0,0);
                });
            }
            case 457 -> server.accept(p -> check.accept(p.getMainHandItem().isEmpty() &&
                    SpellCaster.cast(p,ARROW,CastSource.PLAYER).succeeded(),"empty hand charge"));
            case 486 -> {
                check.accept(DragonPose.active(mc.player) && mc.player.getMainHandItem().isEmpty(),"empty hand marker");
                mc.options.hideGui=true;
                camera(mc,.9,2.32,3.82,4,1.10,.6);
            }
            case 507 -> camera(mc,4.15,1.68,5.25,4,1.15,.7);
            case 519 -> camera(mc,.90,1.8,-1.52,4,1.05,.54);
            case 531 -> {
                mc.setCameraEntity(mc.player);
                mc.options.hideGui=false;
            }
            case 541 -> server.accept(p -> check.accept(SpellCaster.release(p),"release before deadline"));
            case 551 -> check.accept(!DragonPose.active(mc.player) && !mc.player.isUsingItem(),"release clears pose");
            case 580 -> {
                mc.setCameraEntity(mc.player);
                mc.options.particles().set(density);
                mc.player.getInventory().selected=0;
                server.accept(p->{
                    p.serverLevel().setDayTime(1000);
                    reset(p);
                    p.getInventory().selected=0;
                    move(p,-12,0,0,-6);
                });
            }
            case 595 -> {
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
            }
            case 596 -> {
                mc.options.hideGui=true;
                camera(mc,-14.8,1.58,-.24,-12,1.14,.28);
            }
            case 622 -> mc.setCameraEntity(mc.player);
            case 652 -> {
                mc.options.hideGui=true;
                camera(mc,-12,1.58,-2.65,-12,1.18,.25);
            }
            case 664 -> camera(mc,-14.1,1.56,.35,-12,1.48,.28);
            case 676 -> camera(mc,-13.92,2.72,-.58,-12,1.34,.29);
            case 688 -> camera(mc,-9.48,1.53,.68,-12,1.17,.32);
            case 700 -> { mc.setCameraEntity(mc.player); mc.options.hideGui=false; }
            case 704 -> {
                check.accept(spinTicks>=70,"strictly increasing render time for "+spinTicks+" full draw ticks");
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(mc.player);
            }
            case 715 -> {
                mc.options.hideGui=true;
                camera(mc,-30.0,3.35,24,-12,1.86,24);
            }
            case 733 -> {
                server.accept(p->{
                    reset(p);
                    check.accept(SpellCaster.cast(p,ARROW,CastSource.PLAYER).succeeded(),"rotating dragon charge");
                });
                camera(mc,0,1.52,-3.45,0,1,.32);
            }
            case 754 -> camera(mc,-3.45,1,.35,0,.95,.43);
            case 770 -> camera(mc,-1.75,4.55,-1.45,0,.6,.25);
            case 794 -> camera(mc,-3.65,1.25,-.4,0,1,.4);
            case 817 -> camera(mc,-3.81,1.44,.03,0,1,.53);
            case 836 -> camera(mc,-19.2,3.8,24,0,1.5,24);
            case 860 -> {
                mc.setCameraEntity(mc.player);
                mc.options.hideGui = false;
                for(var f:frames) f.get();
                return true;
            }
        }
        if (tick>=620 && tick<700) longDraw();
        if(tick>=770 && tick<=816){
            // Intentionally decouple the look direction and walking direction.
            float yaw=(float)(72*Math.sin((tick-770)*Math.PI/23));
            mc.player.setYRot(yaw);
            mc.player.setYHeadRot(yaw);
            mc.player.yBodyRot=0;
        }
        if (tick>=12 && (tick<=373 || tick>=421)) {
            var pixels = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget());
            var path = mc.gameDirectory.toPath().resolve("fx-"+tick+".png");
            frames.add(encoder.submit(() -> { try (pixels) { pixels.writeToFile(path); } return null; }));
        }
        return false;
    }

    void close() {
        mc.options.keyUse.setDown(false);
        mc.options.particles().set(density);
        mc.options.enableVsync().set(sync);
        encoder.shutdown();
    }
}
