package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client.LanmaoMusic;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.*;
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

import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.LanmaoSkills.*;
import static com.xxttcrystal.cube_tale_rescue_smoke.IceActiveSmoke.*;

/** Record a real private-desktop client. Only the camera and stage are fixtures, effects run through gameplay. */
final class LanmaoFilm implements SoundEventListener {
    private final Minecraft mc;
    private volatile int played;
    private final BiConsumer<Boolean,String> check;
    private final Path out;
    private final ExecutorService encoder = Executors.newFixedThreadPool(3);
    private final ArrayDeque<Future<?>> jobs = new ArrayDeque<>();
    private final List<String> cues = new ArrayList<>();
    private final List<Mob> band = new ArrayList<>();
    private Peer friend;
    private Entity lens;
    private int tick, frames, cut;
    private int previous = -1;
    private final int filter = STBImageWrite.stbi_write_force_png_filter.get(0);

    LanmaoFilm(Minecraft mc, BiConsumer<Boolean,String> check) throws Exception {
        this.mc = mc;
        this.check = check;
        out = mc.gameDirectory.toPath().resolve("take-" + System.currentTimeMillis());
        Files.createDirectories(out);
        mc.getSoundManager().addListener(this);
        mc.options.hideGui = true;
        // Fixed horizontal filtering is lossless and avoids trying all five PNG filters for every frame.
        STBImageWrite.stbi_write_force_png_filter.put(0, 1);
        check.accept(!LanmaoMusic.selected(),"performance score with optional BGM off");
    }

    @Override public void onPlaySound(SoundInstance sound, WeighedSoundEvents event, float range) {
        var name = sound.getSound().getLocation();
        if (tick < 45 || !DimensionalRescue.MOD_ID.equals(name.getNamespace()) || !name.getPath().startsWith("lanmao/")) return;
        var camera = mc.gameRenderer.getMainCamera();
        var delta = new Vec3(sound.getX(),sound.getY(),sound.getZ()).subtract(camera.getPosition());
        boolean spatial = sound.getAttenuation() != SoundInstance.Attenuation.NONE;
        double pan = !spatial || delta.lengthSqr()<1e-6 ? 0 : -camera.getLeftVector().dot(delta.normalize().toVector3f());
        cues.add(tick + "," + sound.getLocation().getPath() + "," + name.getPath() + "," + sound.getVolume() + ","
                + sound.getPitch() + "," + (spatial ? delta.length() : 0) + "," + range + "," + pan);
    }

    void capture() {
        if (tick < 45 || tick >= 1500) return;
        int stamp = Math.round(1000 * (tick + mc.getTimer().getGameTimeDeltaPartialTick(false)));
        if (previous>=0 && stamp-previous<435) return;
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
        if (cut+1 < CUTS.length && tick == CUTS[cut+1].at && Math.abs(tick-played)>1)
            tick = Math.max(tick-1, played);
        if (tick>=30 && tick<1500) frame();
        if (tick<1500 || played<1500) return false;
        while (!jobs.isEmpty()) jobs.removeFirst().get();
        Files.write(out.resolve("cues.csv"),cues);
        check.accept(frames>1450,"captured "+frames+" native frames in "+out.getFileName());
        for (var id:List.of("light","dark","ascend","descend","fan","chord","finale","cadenza"))
            check.accept(cues.stream().anyMatch(s->s.contains(",lanmao."+id+",")),"heard "+id);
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
        new Shot(30, 2.98,1.54,1.85, -.18,1.11,.16, -2.47,.35,1.48),
        new Shot(108, 2.13,1.95,4.94, 0,1.31,2.26, -1.24,.22,1.58),
        new Shot(152, 2.4,1.46,1.75, 0,1,.1, -2.2,.74,1.7),
        new Shot(188, 1.48,1.66,4.1, 0,1.32,1.12, .72,.55,1.26),
        new Shot(221, 3.94,4.05,11.62, 0,.96,3.44, -6.02,-1.5,-.5),
        new Shot(279, -.56,3.18,-3.25, 0,1.13,5.62, -2.72,.6,1.36),
        new Shot(334, 4.7,2.25,2.24, 0,1,1.18, .2,-.62,2.02),
        new Shot(360, 2.67,2.2,8.72, 0,1.4,4.36, -.38,.36,2.52),
        new Shot(395, -6.4,3,8, 0,1.2,10.25, 1.5,-.52,-1.6),
        new Shot(420, 6,6.3,-4, 0,1.32,2.22, -6.62,2,-.3),
        new Shot(492, 3.82,2.85,4.48, 0,1.02,.62, -3.54,.85,.55),
        new Shot(558, 2.91,1.94,2.66, -.5,1.15,-.15, -1.97,.48,.99),
        new Shot(605, 4.16,2.24,-1.52, .5,1.26,2.0, -.94,.86,-.97),
        new Shot(639, -4.4,4.39,10.3, 0,1.3,4.07, 3.15,-1.76,.33),
        new Shot(675, -3.76,2.2,4.1, .1,1.14,2.1, .16,.17,1.81),
        new Shot(713, 5.05,4.67,-2.54, .2,1.24,2.83, -2.74,1,-1.52),
        new Shot(760, 2.61,2.1,2.75, .18,1,.05, -2.18,-.45,1.36),
        new Shot(803, -4.26,3.7,-4.22, 0,1.06,1.53, 5.68,2.84,-.5),
        new Shot(848, 4.7,3.72,7.6, 0,1.12,2.75, -2.2,-1.26,-.24),
        new Shot(900, -6.95,7.7,8.35, 0,.96,.9, 3.47,2.25,2.65),
        new Shot(932, 3.4,2.4,1.8, 0,1,0, -2.2,-.72,1.74),
        new Shot(967, 1.68,2.38,8.4, .2,1.41,4.0, 1.47,.64,.21),
        new Shot(1004, -4.23,4.2,-2.3, 0,1.25,4.21, -.8,.62,2.38),
        new Shot(1041, -6.85,5.31,1.44, 0,1.4,3.7, 1.35,-1.1,-3.26),
        new Shot(1090, 1.8,5.1,5.2, 0,1,.86, -3.73,-1.06,.54),
        new Shot(1150, 2.32,1.42,3.61, .3,1,.25, -2.7,.56,.17),
        new Shot(1205, 5.71,5.13,-3.87, 0,1.22,2.42, -1.35,1.12,-1.56),
        new Shot(1254, -4.79,3.72,8.68, .0,1.48,3.82, 2.25,-.67,-.81),
        new Shot(1291, 4.56,2.42,6.84, -.1,1.3,3.34, .42,.45,1.03),
        new Shot(1336, -5.25,6.7,-4.1, 0,1.51,2.87, 4.86,1.6,-2.06),
        new Shot(1380, 2.9,1.82,2.63, .13,1.09,.15, -2.55,.49,.84),
        new Shot(1418, -5.2,3.65,-4.65, 0,1.2,1.8, -.72,3,-1.83),
        new Shot(1464, 1.5,2.8,4.85, .05,1,.09, -.93,-.54,-.77)
    };

    private void frame() {
        int before=cut;
        while (cut+1<CUTS.length && tick>=CUTS[cut+1].at) cut++;
        var s=CUTS[cut];
        double end=cut+1<CUTS.length ? CUTS[cut+1].at : 1500;
        double u=(tick-s.at)/(end-s.at);
        u=u*.35+u*u*(3-2*u)*.65;
        var at=new Vec3(s.x+u*s.driftX,s.y+u*s.driftY,s.z+u*s.driftZ);
        var aim=new Vec3(s.ax,s.ay,s.az).subtract(at);
        boolean hard=lens==null || cut!=before;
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
        if (p == null || played >= 1500) return;
        play(p, played + 1);
        played++;
    }

    private void play(ServerPlayer p, int tick) {
        if (tick==1) {
            stage(p);
            move(p,0,0,0,2);
            friend=peer(p,"Viola");
            var team=p.getScoreboard().addPlayerTeam("quartet");
            team.setNameTagVisibility(Team.Visibility.NEVER);
            p.getScoreboard().addPlayerToTeam(p.getScoreboardName(),team);
            p.getScoreboard().addPlayerToTeam(friend.player().getScoreboardName(),team);
            move(friend.player(),.0,9,180,0);
            friend.player().getAttribute(Attributes.MAX_HEALTH).setBaseValue(120);
            friend.player().setHealth(8);
        }
        var ally=friend.player();
        ally.doTick();
        // Fifteen seconds into the demo, prepare the low-resource version for comparison.
        switch (tick) {
            case 70,126 -> use(p,false);
            case 151 -> {
                move(ally,5,6,164,0);
                foe(p,0,8);
            }
            case 163,341,595,770,937,1138 -> use(p,true);
            case 192 -> use(p,false);
            case 209 -> {
                for (int i=-2;i<=2;i++) if (i!=0) foe(p,2.2*i,10);
            }
            case 230,288,645,737,834,1266,1426 -> {
                if (tick==288) tune(p,318);
                cast(p,CREATE);
            }
            case 318,610,780,873,1031 -> use(p,false);
            case 334 -> {
                clear();
                move(ally,0,7,180,0);
                foe(p,0,5);
                foe(p,0,10);
                foe(p,0,13);
            }
            case 362,680,975,1300 -> cast(p,GATHER);
            case 412,1033 -> {
                clear();
                move(ally,-4,-4,31,0);
                ally.setHealth(20);
                for (int n=0;n<8;n++) {
                    double a=n*Math.TAU/8-.27;
                    foe(p,7.9*Math.sin(a),7.9*Math.cos(a));
                }
            }
            case 430,1045,1350 -> cast(p,ASCENT);
            case 552,1133,1415 -> {
                var channel = SpellCaster.activeCast(p).orElseThrow();
                check.accept(channel.spell()==ASCENT.get() && SpellCaster.cancel(p, channel.castId()), "channel closure "+tick);
                if (tick==1133) check.accept(SpellCaster.chainStatus(p).filter(s->s.chain().is(CURTAIN.getId())).isPresent(),
                        "ending Ascent keeps Curtain ready for the second press");
            }
            case 555,796,1148 -> {
                clear();
                move(ally,-3,6,147,0);
                ally.setHealth(15);
                for (int i=-2;i<=2;i++) foe(p,i*2.15,9.5);
                foe(p,.0,6.4);
                tune(p,1000);
            }
            case 570,1180 -> cast(p,POLYPHONY);
            case 810,1230 -> {
                var result=SpellCaster.castChain(p,CURTAIN,CastSource.PLAYER);
                check.accept(result.succeeded(),"curtain "+tick+" "+result);
            }
            case 1344 -> {
                clear();
                for (int i=0;i<8;i++) foe(p,7.7*Math.sin(i*.8),7.7*Math.cos(i*.8));
            }
            case 1432 -> check.accept(Lanmao.restTicks(p)>0 && Lanmao.melody(p)==0,"curtain completed and resource spent");
        }
        if (tick>=557 && tick<=604) {
            double t=Math.clamp((tick-568)/36d,0,1);
            move(p, -1.72*(1-t*t*(3-2*t)), -.35*Math.sin(t*Math.PI), 0, 2);
        }
        if (tick>=1236 && tick<1428 && tick%4==0) {
            if (tick%8==0) {
                double yaw=17*Math.sin((tick-1236)*.054);
                if (tick>1412) yaw=0;
                p.connection.teleport(p.getX(),p.getY(),p.getZ(),(float)yaw,tick>1412?-14:2);
                p.setYHeadRot((float)yaw);
            }
            use(p,false);
        }
    }

    private void tune(ServerPlayer p,int units) {
        p.setData(Lanmao.MELODY,units);
        Lanmao.restore(p);
    }

    private void use(ServerPlayer p,boolean shift) {
        p.setShiftKeyDown(shift);
        var result=p.getMainHandItem().use(p.level(),p,InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
        if (!shift) p.swing(InteractionHand.MAIN_HAND,true);
        check.accept(result.getResult().consumesAction(),"Liufeng "+(played + 1)+" cooldown "+Lanmao.weaponTicks(p,shift));
    }

    private void cast(ServerPlayer p, Holder<Spell> spell) {
        var result=SpellCaster.cast(p,spell,CastSource.PLAYER);
        check.accept(result.succeeded(),spell.value().id()+" "+(played + 1)+" "+result);
    }

    private void clear() {
        band.forEach(Mob::discard);
        band.clear();
    }

    private void foe(ServerPlayer p, double x, double z) {
        var mob=EntityType.HUSK.create(p.serverLevel());
        float yaw=(float)Math.toDegrees(Math.atan2(x,-z));
        mob.moveTo(.5+x,-60,.5+z,yaw,0);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setBaby(false);
        mob.setSilent(true);
        mob.setNoAi(true);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        mob.setHealth(1000);
        p.serverLevel().addFreshEntity(mob);
        band.add(mob);
    }

    /** An open-air recital stage. No structure, blocks or entities are added to a real save. */
    private void stage(ServerPlayer p) {
        var level=p.serverLevel();
        level.setDayTime(12640);
        level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(false,null);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,null);
        for (int x=-21;x<=21;x++) for (int z=-21;z<=21;z++) {
            double r=Math.hypot(x,z);
            if (r>21.4) continue;
            var pos=new BlockPos(x,-61,z);
            var tile= r<2.9 || r>11.1 && r<13.7 ? Blocks.POLISHED_BLACKSTONE_BRICKS
                    : r<3.6 || r>10.55 && r<11.1 || r>15.7 && r<16.6 ? Blocks.WAXED_EXPOSED_CUT_COPPER
                    : r>14 && r<14.9 || r>18.6 ? Blocks.DEEPSLATE_TILES
                    : Math.floorMod(x-z,5)==0 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS;
            boolean lamp = (r>3.55 && r<4.1 && (x==0||z==0)) || r>10.45 && r<11.25
                    && (Math.abs(x)%5==0 || Math.abs(z)%5==0) || r>15.6 && r<16.5 && (x==0 || z==0);
            level.setBlock(pos,lamp?Blocks.OCHRE_FROGLIGHT.defaultBlockState():tile.defaultBlockState(),2);
            if (r>19.3) for (int y=1;y<=3;y++) level.setBlock(pos.above(y),
                    (y==3 ? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS).defaultBlockState(),2);
            if (r>18.1 && r<19.5) level.setBlock(pos.above(), Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState(),2);
        }
        for (int i=0;i<20;i++) {
            double a=i*Math.TAU/20;
            int x=(int)Math.round(Math.cos(a)*18), z=(int)Math.round(Math.sin(a)*18);
            var origin=new BlockPos(x,-60,z);
            for (int j=0;j<8;j++) {
                var block= j==0 || j==6 ? Blocks.CHISELED_POLISHED_BLACKSTONE
                        : j==1 || j==5 ? Blocks.WAXED_CUT_COPPER : j==7 ? Blocks.OCHRE_FROGLIGHT : Blocks.QUARTZ_PILLAR;
                level.setBlock(origin.above(j),block.defaultBlockState(),2);
            }
            level.setBlock(origin.above(8),Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState(),2);
            var lamp=new BlockPos((int)Math.round(14*Math.cos(a)),-60,(int)Math.round(14*Math.sin(a)));
            level.setBlock(lamp,Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),2);
            level.setBlock(lamp.above(),Blocks.LANTERN.defaultBlockState(),2);
        }
        // Pipe-organ backdrop and stepped velvet drapes.
        for (int x=-14;x<=14;x++) {
            int height=9+(int)(2.2*Math.cos(x*.61));
            int z=-17+Math.max(0,Math.abs(x)-7);
            var pos=new BlockPos(x,-60,z);
            for (int y=0;y<=height;y++) {
                var panel=(x%3==0 ? Blocks.RED_NETHER_BRICKS : x%2==0 ? Blocks.RED_WOOL : Blocks.NETHER_WART_BLOCK);
                level.setBlock(pos.above(y), (y==height || y==0 ? Blocks.WAXED_CUT_COPPER : panel).defaultBlockState(),2);
            }
            if (Math.abs(x)<=7) {
                int pipe=3+Math.abs(4-Math.abs(x))*2;
                for (int y=0;y<=pipe;y++) level.setBlock(pos.south().above(y),
                        (y==0 || y==pipe ? Blocks.WAXED_CUT_COPPER : y==pipe-1 ? Blocks.SHROOMLIGHT
                                : x%2==0 ? Blocks.QUARTZ_PILLAR : Blocks.POLISHED_BASALT).defaultBlockState(),2);
            }
        }
    }
}
