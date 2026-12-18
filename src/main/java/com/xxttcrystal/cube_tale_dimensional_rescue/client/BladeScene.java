package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.BladeCue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.StariverBlades;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.CameraShake;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.joml.Matrix4f;
import java.util.*;

@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class BladeScene {
    private static final class Clip {
        final BladeCue begin; Vec3 from,to,feet,centre; boolean dead; long blink=-100,finish=-100;
        EntityAfterimageModel.Snapshot ghost; EntityAfterimageModel.AshSnapshot body;
        final BladePath path;
        final BladeEffects effects;
        Clip(BladeCue cue, Clip previous){
            begin=cue;
            centre=cue.to();
            path=stage()==0 && previous!=null && previous.stage()==-1 ? previous.path : new BladePath(stage()<=0);
            effects=new BladeEffects(stage(),path);
        }
        BladeMotion.Frame frame(Player player,float partial){
            return BladeMotion.get(stage()).at(poseTime(player,partial),path.sample(player,partial,0).movement(),left(player));
        }
        double age(float partial){return level.getGameTime()-begin.start()+partial;}
        double poseTime(LivingEntity entity, float partial) {
            if (stage() != -1) return age(partial);
            // The chant uses the server's progress, including stance speedups.
            return BladeMotion.WARMUP * ClientSpellState.marker(entity).filter(marker -> marker.spell() == StariverBlades.DANCE.get())
                    .map(marker -> marker.ratioAt(level.getGameTime(), partial))
                    .orElse(Math.min(1, age(partial) / StariverBlades.DANCE_WARMUP));
        }
        int stage(){return begin.stage();}
        double length(){return switch(stage()){case -1->StariverBlades.DANCE_WARMUP;case 0->200;case 4->49;default->34;};}
    }
    private static ClientLevel level;
    private static final Map<Integer,Clip> CLIPS=new HashMap<>();
    private record Corpse(int id,UUID uuid) { Corpse(Entity entity){this(entity.getId(),entity.getUUID());} }
    private static final Map<Corpse,Long> HIDDEN=new HashMap<>();
    static {DeathPresentation.register(entity->!HIDDEN.isEmpty() && entity.level()==level && !entity.isAlive() && HIDDEN.containsKey(new Corpse(entity)));}
    private static final int[] ECHO_COLORS={BladeEffects.JADE,BladeEffects.BLUE,BladeEffects.VIOLET,0xFF4059};
    private static final CameraShake SHAKE=new CameraShake(7,1.1f,.85f,.6f,List.of(new CameraShake.Key(0,0),new CameraShake.Key(8,0),new CameraShake.Key(9,.55f),new CameraShake.Key(13,0),new CameraShake.Key(24,.2f),new CameraShake.Key(47,.52f),new CameraShake.Key(48,1),new CameraShake.Key(55,0)));
    private static void world(){var current=Minecraft.getInstance().level;if(current!=level){CLIPS.clear();HIDDEN.clear();level=current;}}
    public static void receive(BladeCue cue){
        world();if(level==null)return;
        if(cue.kind()==BladeCue.Kind.START){
            var clip=new Clip(cue,CLIPS.get(cue.caster()));CLIPS.put(cue.caster(),clip);
            if(cue.stage()>0 && level.getEntity(cue.caster()) instanceof LivingEntity caster)clip.ghost=EntityAfterimageModel.capture(caster,0).orElse(null);
            if(cue.stage()==4 && level.getEntity(cue.target()) instanceof LivingEntity target && target.isAlive())clip.body=EntityAfterimageModel.captureAsh(target,1).orElse(null);
            return;
        }
        var clip=CLIPS.get(cue.caster());if(clip==null||clip.begin.start()!=cue.start())return;
        switch(cue.kind()){
            case CANCEL -> CLIPS.remove(cue.caster());
            case BLINK -> {clip.path.reset();clip.from=cue.from();clip.to=cue.to();clip.blink=level.getGameTime();if(clip.ghost==null && level.getEntity(cue.caster()) instanceof LivingEntity caster)clip.ghost=EntityAfterimageModel.capture(caster,1).orElse(null);}
            case DEAD -> {clip.dead=true;clip.feet=cue.from();clip.centre=cue.to();if(clip.body!=null && level.getEntity(cue.target()) instanceof LivingEntity victim) HIDDEN.put(new Corpse(victim),level.getGameTime()+220);}
            case FINAL -> {clip.centre=cue.to();clip.finish=level.getGameTime();}
            default -> {}
        }
    }
    private static boolean chanting(Clip clip) {
        if (clip.stage() != -1) return false;
        var caster = level.getEntity(clip.begin.caster());
        return caster != null && ClientSpellState.marker(caster).filter(marker -> marker.spell() == StariverBlades.DANCE.get()).isPresent();
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        world();
        if(level==null)return;
        CLIPS.values().removeIf(clip->clip.age(0)>clip.length()+8 && !chanting(clip));
        HIDDEN.values().removeIf(until->level.getGameTime()>until);
        for(var clip:CLIPS.values()){
            if(level.getEntity(clip.begin.caster()) instanceof Player player)clip.path.capture(player);
        }
    }
    private static Clip find(LivingEntity entity,float partial){var clip=CLIPS.get(entity.getId());return entity.level()==level && clip!=null&&(clip.age(partial)<=clip.length() || chanting(clip)) && entity.isAlive()?clip:null;}
    public static boolean posing(LivingEntity entity){return entity instanceof Player && find(entity,0)!=null;}
    public static boolean dancing(Player player, float partial) {
        var clip = find(player,partial);
        return clip != null && clip.stage() <= 0;
    }
    private static boolean left(LivingEntity entity){return entity.getMainArm()==HumanoidArm.LEFT;}
    public static void pose(HumanoidModel<?> model,LivingEntity entity,float partial){
        var clip=find(entity,partial);
        if(clip!=null && entity instanceof Player player)clip.frame(player,partial).pose(model);
    }
    public static boolean hands(LivingEntity entity,PoseStack pose,MultiBufferSource buffers,int light,float partial){
        var clip=find(entity,partial);if(clip==null||!(entity instanceof Player player))return false;
        var frame=clip.frame(player,partial);
        for(int hand=0;hand<2;hand++)frame.sword(player,pose,buffers,light,hand);
        return true;
    }
    @SubscribeEvent public static void first(RenderHandEvent event){
        var mc=Minecraft.getInstance();var player=mc.player;if(player==null)return;var clip=find(player,event.getPartialTick());if(clip==null)return;
        if(mc.getCameraEntity()!=player){event.setCanceled(true);return;}
        // Both arms and both visual swords are submitted by the main pass.
        event.setCanceled(true);if(event.getHand()!=InteractionHand.MAIN_HAND)return;
        var pose=event.getPoseStack();var buffers=event.getMultiBufferSource();int light=event.getPackedLight();
        pose.pushPose();pose.translate(0,-.27,-.69);pose.scale(-.74f,-.74f,.74f);
        var frame=clip.frame(player,event.getPartialTick());
        double tick=clip.poseTime(player,event.getPartialTick());
        if(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer){
            var model=renderer.getModel();for(int hand=0;hand<2;hand++){
                boolean mirrored=left(player),right=(hand==0)!=mirrored;var arm=right?model.rightArm:model.leftArm;var sleeve=right?model.rightSleeve:model.leftSleeve;
                var old=arm.storePose();var oldSleeve=sleeve.storePose();frame.arm(arm,hand);sleeve.copyFrom(arm);
                var skin=buffers.getBuffer(RenderType.entityTranslucent(player.getSkin().texture()));arm.render(pose,skin,light,OverlayTexture.NO_OVERLAY);sleeve.render(pose,skin,light,OverlayTexture.NO_OVERLAY);
                RollAuraLayer.renderArm(pose,buffers,player,arm,sleeve);arm.loadPose(old);sleeve.loadPose(oldSleeve);
            }
        }
        for(int hand=0;hand<2;hand++)frame.sword(player,pose,buffers,light,hand);
        clip.effects.draw(player,tick,event.getPartialTick(),left(player),Vec3.ZERO,pose.last().pose(),buffers,true);
        pose.popPose();
    }
    // Screen-space thickness is confined to the cuts on the locked target.
    private static void cut(Vec3 point,Vec3 axis,double length,double width,int color,float alpha,Matrix4f matrix,MultiBufferSource.BufferSource buffers){
        Vec3 facing=new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector());
        Vec3 across=axis.cross(facing).normalize().scale(width);
        var strips=new ArrayList<BladeTrailRenderer.Section>(13);
        // A cut brightens in the middle, unlike a trail whose old end fades.
        for(int side : new int[]{-1,1}){
            strips.clear();
            for(int i=0;i<=12;i++){
                double u=i/12.;
                Vec3 middle=point.add(axis.scale(length*(1-2*u)));
                Vec3 edge=across.scale(side*Math.sin(u*Math.PI));
                strips.add(new BladeTrailRenderer.Section(middle.add(edge),middle,0));
            }
            BladeTrailRenderer.draw(buffers.getBuffer(BladeTrailRenderer.renderType()),matrix,strips,0x4A000000|color,0xFF000000|color,alpha);
        }
    }
    private static void contactFlash(Clip clip,double time,float partial,Player player,Vec3 camera,Matrix4f matrix,MultiBufferSource.BufferSource buffers){
        if(!(level.getEntity(clip.begin.target()) instanceof LivingEntity target))return;
        int index=(int)Math.floor((time-8)/6);
        if(index<0 || index>=4)return;
        double tick=8+index*6,age=time-tick;
        if(age>=4)return;
        var motion=BladeMotion.get(clip.stage());
        var origin=clip.path.sample(player,partial,age);
        var centre=target.getPosition(partial).add(0,target.getBbHeight()*.5,0);
        var point=centre.subtract(camera);
        point=point.subtract(point.normalize().scale(Math.min(.7,target.getBbWidth()*.55)));
        boolean left=left(player);
        Vec3 tangent=motion.at(tick+.27,0,left).relativeTip(0).subtract(motion.at(tick-.27,0,left).relativeTip(0));
        float alpha=(float)Math.pow(1-age/4,2);
        cut(point,origin.rotate(tangent.normalize()),(index==3?1.25:.75)+age*.1,.056,BladeEffects.GOLD,alpha,matrix,buffers);
        if(index==3 && clip.stage()==3){
            for(int h=0;h<2;h++){
                var dir=origin.rotate(motion.at(tick+h*.15,0,left).blade(h).direction());
                cut(point.add(0,h==0?.09:-.09,0),dir,2.15,.08,h==0?BladeEffects.JADE:BladeEffects.BLUE,alpha,matrix,buffers);
            }
        }
    }
    private static void terminal(Clip clip,double time,float partial,Vec3 camera,Matrix4f matrix,MultiBufferSource.BufferSource buffers){
        Entity victim=level.getEntity(clip.begin.target());
        if(!clip.dead && victim instanceof LivingEntity target)clip.centre=target.getPosition(partial).add(0,target.getBbHeight()*.5,0);
        var view=Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 across=new Vec3(view.getLookVector()),right=new Vec3(view.getLeftVector()).scale(-1);
        double depth=victim==null?.42:Math.min(.8,victim.getBbWidth()*.55+.08);
        Vec3 point=clip.centre.subtract(camera).subtract(across.scale(depth));
        // Don't let the echo fan collapse into a dot when viewed along the blink.
        Vec3 travel=clip.begin.from().subtract(clip.centre).multiply(1,0,1).normalize();
        if(travel.dot(right)<0)travel=travel.scale(-1);
        Vec3 direction=travel.lerp(right,.72).normalize();
        if(time>=9&&time<16){
            float alpha=(float)(1-(time-9)/7);
            cut(point.add(0,.1,0),direction,2.6,.105,BladeEffects.VIOLET,alpha,matrix,buffers);
            cut(point.add(0,-.11,0),direction.add(0,.08,0).normalize(),2.4,.085,BladeEffects.BLUE,alpha,matrix,buffers);
        }
        if(time>=13&&time<24){
            cut(point,new Vec3(0,1,0),.11,.075,0xFF6386,.8f,matrix,buffers);
        }
        // Four groups of eight. Keep the exact 32-in-25 distribution used by
        // the server, including different directions for simultaneous echoes.
        for(int i=0;i<32;i++){
            double age=time-24-((i+1)*25-1)/32;
            double life=i==31?9:4.15;
            if(age<0 || age>=life)continue;
            int group=i/8,j=i%8;
            double angle=Math.toRadians(switch(group){case 0->-57;case 1->51;case 2->-13;default->107;}
                    +(j-3.5)*(group%2==0?6:-6));
            Vec3 axis=direction.scale(Math.cos(angle)).add(0,Math.sin(angle),0)
                    .add(across.scale(.49*Math.sin(Math.toRadians(i*79)))).normalize();
            Vec3 normal=direction.scale(-Math.sin(angle)).add(0,Math.cos(angle),0);
            double u=age/life;
            float fade=(float)Math.pow(1-u,1.38);
            if(i==31){
                cut(point,direction,2.7+u*.68,.19,0xD8E69F,fade,matrix,buffers);
                cut(point,direction.scale(.4).add(0,1,0).normalize(),1.45+u*.63,.12,0xFF5080,fade,matrix,buffers);
                for(int ray=0;ray<12;ray++){
                    double theta=ray*Math.PI/6;
                    Vec3 out=direction.scale(Math.cos(theta)).add(0,Math.sin(theta),0);
                    cut(point.add(out.scale(.35+u*1.44)),out,(1-u)*.34,.044,ray%2==0?BladeEffects.JADE:BladeEffects.GOLD,fade,matrix,buffers);
                }
            }else{
                Vec3 middle=point.add(normal.scale((j-3.5)*.09)).add(axis.scale((u-.26)*.875));
                cut(middle,axis,1.12+.82*u,.092,ECHO_COLORS[group],fade,matrix,buffers);
                cut(middle.add(axis.scale((j%2==0?1:-1)*(1.12+u*.69))),axis,.19,.035,BladeEffects.GOLD,fade,matrix,buffers);
                if(j==0){
                    var fan=new ArrayList<BladeTrailRenderer.Section>(31);
                    for(int k=0;k<=30;k++){
                        double f=k/30.,phi=angle+Math.toRadians((f-.5)*154+(group%2==0?-1:1)*(u*65-27));
                        var radial=direction.scale(Math.sin(phi)).add(0,Math.cos(phi),0).add(across.scale(.21*Math.sin(phi*2))).scale(group%2==0?-1:1);
                        var tip=point.add(radial.scale((13+u*9)/16));
                        fan.add(new BladeTrailRenderer.Section(tip.subtract(radial.scale(.175*Math.sin(f*Math.PI))),tip,0));
                    }
                    BladeTrailRenderer.draw(buffers.getBuffer(BladeTrailRenderer.renderType()),matrix,fan,0x43000000|ECHO_COLORS[group],0xFF000000|ECHO_COLORS[group],fade);
                }
            }
        }
        if(clip.dead && clip.body!=null && time<=49){for(var part:clip.body.parts()){var type=part.model().renderType();part.model().draw(buffers.getBuffer(type),matrix,clip.feet.subtract(camera),0xFF5C57,1);buffers.endBatch(type);}}
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || CLIPS.isEmpty()||!BladeTrailRenderer.ready())return;
        var mc=Minecraft.getInstance();var buffers=mc.renderBuffers().bufferSource();float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var camera=event.getCamera().getPosition();var matrix=event.getPoseStack().last().pose();
        for(var clip:CLIPS.values()){
            double time=clip.age(partial);
            int stage=clip.stage();
            if(level.getEntity(clip.begin.caster()) instanceof Player player && player.isAlive() && !player.isInvisibleTo(mc.player)){
                clip.effects.draw(player,clip.poseTime(player,partial),partial,left(player),camera,matrix,buffers,false);
                if(stage>0 && stage<4)contactFlash(clip,time,partial,player,camera,matrix,buffers);
            }
            if(stage<0)continue;
            double age=level.getGameTime()+partial-clip.blink;
            if(clip.ghost!=null&&age>=0&&age<6){var type=clip.ghost.renderType();for(double f:new double[]{0,.44,.72})clip.ghost.draw(buffers.getBuffer(type),matrix,clip.from.lerp(clip.to,f).subtract(camera),0xB1EFD8,(float)((1-age/6)*(.44-f*.3)));buffers.endBatch(type);}
            if(stage==4)terminal(clip,time,partial,camera,matrix,buffers);
        }
        buffers.endBatch(BladeTrailRenderer.renderType());
    }
    public static double screenStrength(boolean participant,double distance,double screenScale) {
        return (participant?1:Mth.clamp(1-distance/16,0,1))*Mth.clamp(screenScale,0,1);
    }
    private static double proximity(Clip clip){var mc=Minecraft.getInstance();if(mc.player==null)return 0;int viewer=mc.player.getId();return screenStrength(mc.getCameraEntity()==mc.player && (viewer==clip.begin.caster()||viewer==clip.begin.target()),mc.gameRenderer.getMainCamera().getPosition().distanceTo(clip.centre),mc.options.screenEffectScale().get());}
    @SubscribeEvent public static void shake(ViewportEvent.ComputeCameraAngles event){
        CameraShake.Offset strongest=CameraShake.Offset.ZERO;double max=0;
        for(var clip:CLIPS.values())if(clip.stage()==4){var offset=SHAKE.sample(clip.age((float)event.getPartialTick()),clip.begin.caster(),proximity(clip));double size=Math.abs(offset.pitch())+Math.abs(offset.yaw())+Math.abs(offset.roll());if(size>max){max=size;strongest=offset;}}
        if(max>0)CameraShakeRenderer.apply(event,strongest);
    }
    @SubscribeEvent public static void flash(RenderGuiEvent.Post event){double peak=0;for(var clip:CLIPS.values())if(clip.stage()==4&&clip.finish>=0){double age=level.getGameTime()-clip.finish+event.getPartialTick().getGameTimeDeltaPartialTick(false);peak=Math.max(peak,(1-age/5)*proximity(clip)*.45);}
        if(peak>0){var gui=event.getGuiGraphics();gui.fill(RenderType.guiOverlay(),0,0,gui.guiWidth(),gui.guiHeight(),1000,(int)(peak*255)<<24|0xD7FFE7);}
    }
}
