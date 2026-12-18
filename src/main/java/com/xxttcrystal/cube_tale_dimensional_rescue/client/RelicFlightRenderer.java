package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicFrames;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.RelicFrames.Style;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.PixelLightning;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.BladeTrailRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.PixelLightningRenderer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid=DimensionalRescue.MOD_ID,value=Dist.CLIENT)
public final class RelicFlightRenderer {
    private static final RenderType JADE = RenderType.entityTranslucentEmissive(DimensionalRescue.id("textures/item/gale_sword.png"));
    private static final RenderType STEEL = RenderType.entityTranslucentEmissive(DimensionalRescue.id("textures/item/storm_spear.png"));
    private static final PixelLightning SPEAR_LIGHTNING = new PixelLightning(java.util.List.of(
            new PixelLightning.Layer(0xF4FAFF, 1, 0),
            new PixelLightning.Layer(0x70C8FF, .78f, 0),
            new PixelLightning.Layer(0x458CFF, .34f, .5)));
    private static final LinkedHashMap<Key,Track> TRACKS = new LinkedHashMap<>();
    private static ClientLevel scene;
    private record Key(int owner,long cast,int index) {}
    private record Pose(Vec3 point,Vec3 heading) {}
    private static final class Track {
        RelicFrames.Frame frame;
        Vec3 heading= new Vec3(0,-1,0);
        long last,attack;
        final ArrayDeque<Pose> history=new ArrayDeque<>();
    }
    private RelicFlightRenderer() {}
    private static void bind(ClientLevel level) { if (scene!=level) { TRACKS.clear(); scene=level; } }
    public static void accept(RelicFrames packet) {
        bind(Minecraft.getInstance().level);
        if (scene==null) return;
        for (var frame : packet.frames()) {
            var key=new Key(packet.caster(),packet.cast(),frame.index());
            var track=TRACKS.get(key);
            if (track==null) {
                if (TRACKS.size()>=512) TRACKS.pollFirstEntry();
                track=new Track(); TRACKS.put(key,track);
            }
            if (frame.style()==Style.CHASE && (track.frame==null || track.frame.style()!=Style.CHASE)) track.attack=scene.getGameTime();
            track.frame=frame; track.last=scene.getGameTime();
            Vec3 movement=frame.end().subtract(frame.start());
            if (movement.lengthSqr()>1e-6) track.heading=movement.normalize();
            track.history.addFirst(new Pose(frame.start(),track.heading));
            if (track.history.size()>5) track.history.removeLast();
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        bind(Minecraft.getInstance().level);
        if (scene!=null) TRACKS.values().removeIf(track -> scene.getGameTime()-track.last>=4);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || scene==null || scene!=Minecraft.getInstance().level || TRACKS.isEmpty()) return;
        var matrix=event.getPoseStack().last().pose();
        var camera=event.getCamera().getPosition();
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (var entry : TRACKS.entrySet()) {
            var track = entry.getValue();
            var frame=track.frame;
            float age=scene.getGameTime()-track.last+partial;
            float fade=Math.clamp((4-age)/3,0,1);
            if (frame.style()!=Style.SPEAR && frame.style()!=Style.STUCK)
                fade *= Math.clamp((80-(scene.getGameTime()-entry.getKey().cast()+partial))/8,0,1);
            Vec3 point=frame.start().lerp(frame.end(),Math.clamp(age,0,1)).subtract(camera);
            if (point.lengthSqr()>96*96 || fade<=0) continue;
            if (frame.style()==Style.LIGHTNING) {
                var out=buffers.getBuffer(PixelLightningRenderer.renderType());
                PixelLightningRenderer.draw(out,matrix,camera,java.util.List.of(frame.start(),frame.end()),SPEAR_LIGHTNING,fade);
                continue;
            }
            boolean spear=frame.style()==Style.SPEAR || frame.style()==Style.STUCK, chase=frame.style()==Style.CHASE;
            var type=spear ? STEEL : JADE;
            var blade=new Pose(point,track.heading);
            sprite(buffers.getBuffer(type),matrix,blade,spear,fade*(spear?.91f:.72f));
            if (spear) continue;
            var trail=new ArrayList<BladeTrailRenderer.Section>();
            trail.add(section(blade,0));
            int index=0;
            for (var sample : track.history) {
                var ghost=new Pose(sample.point().subtract(camera),sample.heading());
                float tail=++index/(float)track.history.size();
                trail.add(section(ghost,tail));
                if (chase && index%2==1) sprite(buffers.getBuffer(JADE),matrix,ghost,false,fade*.33f*(1-tail*.85f));
            }
            if (BladeTrailRenderer.ready()) {
                var out=buffers.getBuffer(BladeTrailRenderer.renderType());
                BladeTrailRenderer.draw(out,matrix,trail,0x8057AA98,0xC8ABF7D6,fade*(chase?.85f:.5f));
                if (chase) slash(out,matrix,point,track.heading,scene.getGameTime()-track.attack+partial,fade);
            }
        }
        buffers.endBatch(JADE); buffers.endBatch(STEEL); buffers.endBatch(BladeTrailRenderer.renderType());
        buffers.endBatch(PixelLightningRenderer.renderType());
    }
    private static BladeTrailRenderer.Section section(Pose blade,float tail) {
        var edge=side(blade.heading()).scale(.11);
        var root=blade.point().subtract(blade.heading().scale(.4));
        return new BladeTrailRenderer.Section(root.subtract(edge),root.add(edge),tail);
    }
    private static void slash(VertexConsumer out,Matrix4f matrix,Vec3 point,Vec3 direction,float age,float fade) {
        if (age>=5) return;
        Vec3 side=side(direction);
        var arc=new ArrayList<BladeTrailRenderer.Section>();
        for (int index=0;index<=10;index++) {
            float tail=index/10f;
            double angle=-1.22+2.25*Math.clamp((age+.75)/3,0,1)*(1-tail);
            var ray=direction.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
            arc.add(new BladeTrailRenderer.Section(point.add(ray.scale(.25)),point.add(ray.scale(.95)),tail));
        }
        BladeTrailRenderer.draw(out,matrix,arc,0x908DD7BB,0xFFEAFFF6,fade*(1-age/5));
    }
    private static Vec3 side(Vec3 direction) {
        Vec3 side=direction.cross(new Vec3(0,1,0));
        return side.lengthSqr()<.001 ? new Vec3(1,0,0) : side.normalize();
    }
    private static void sprite(VertexConsumer out,Matrix4f matrix,Pose blade,boolean spear,float alpha) {
        Vec3 direction=blade.heading(), normal=blade.point().scale(-1).normalize();
        Vec3 across=direction.cross(normal);
        across=across.lengthSqr()<.001 ? side(direction) : across.normalize();
        double half=spear ? .83 : .52;
        Vec3 right=direction.add(across).scale(half/Math.sqrt(2)), up=direction.subtract(across).scale(half/Math.sqrt(2));
        Vec3 centre=blade.point();
        if (spear) centre=centre.subtract(direction.scale(half));
        normal=right.cross(up).normalize();
        vertex(out,matrix,centre.subtract(right).add(up),0,0,normal,alpha);
        vertex(out,matrix,centre.subtract(right).subtract(up),0,1,normal,alpha);
        vertex(out,matrix,centre.add(right).subtract(up),1,1,normal,alpha);
        vertex(out,matrix,centre.add(right).add(up),1,0,normal,alpha);
    }
    private static void vertex(VertexConsumer out,Matrix4f matrix,Vec3 point,float texU,float texV,Vec3 normal,float alpha) {
        out.addVertex(matrix,(float)point.x,(float)point.y,(float)point.z).setColor(255,255,255,(int)(255*alpha)).setUv(texU,texV)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal((float)normal.x,(float)normal.y,(float)normal.z);
    }
}
