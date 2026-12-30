package com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Ampoule;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Ampoule.Hit;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Ampoule.Shot;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/** The network supplies only the authoritative endpoint. All liquid, light and splash geometry is local. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class AmpouleEffects {
    private AmpouleEffects() {}
    private static final int BLACK = 0x030102;
    private static final int OXBLOOD = 0x530514;
    private static final int DARK_RED = 0xA20D1C;
    static final int GREEN = 0x43C851;
    static final int LIME = 0xADFA35;
    static final int PALE_LIME = 0xF0FFAE;
    private record Burst(Shot shot, Vec3 origin, long tick) {}
    private static final ArrayDeque<Burst> bursts = new ArrayDeque<>();
    private static final Map<Integer,Burst> reloads = new HashMap<>();
    private static ClientLevel level;
    private static boolean blocked;
    private static long request;
    private static final RenderType LIQUID = RenderType.create("ampoule", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 131072, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).createCompositeState(false));

    static void refreshed(int shooter) {
        reloads.remove(shooter);
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.getId() == shooter) request = 0;
    }

    public static void receive(Shot shot) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        reset(mc.level);
        var b = new Burst(shot, MedicalRenderer.shotOrigin(shot), level.getGameTime());
        if (bursts.size() >= 64) bursts.removeFirst();
        bursts.add(b);
        reloads.put(shot.shooter(), b);
        if (mc.player != null && mc.player.getId() == shot.shooter())
            request = shot.readyTick();
    }

    static float reload(int id, float partial) {
        var b = reloads.get(id);
        return b == null ? 0 : Math.clamp((level.getGameTime() - b.tick + partial) / (b.shot.overdrive() ? 9f : 22f), 0f, 1f);
    }

    private static void reset(ClientLevel next) {
        if (level == next) return;
        level = next;
        bursts.clear();
        reloads.clear();
        request = 0;
        blocked = false;
    }

    private static void trigger(Minecraft mc) {
        if (mc.player == null || mc.screen != null || mc.getOverlay() != null || blocked
                || !Ampoule.gun(mc.player.getMainHandItem()) || !Characters.selectedId(mc.player).filter(Characters.BINGTANG::equals).isPresent()
                || mc.player.isUsingItem() || mc.player.isSpectator() || level.getGameTime() < request) return;
        request = level.getGameTime() + 2;
        PacketDistributor.sendToServer(Ampoule.Trigger.FIRE);
    }

    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        var mc = Minecraft.getInstance();
        if (!e.isAttack() || mc.player == null || !Ampoule.gun(mc.player.getMainHandItem())) return;
        e.setSwingHand(false);
        e.setCanceled(true);
        reset(mc.level);
        trigger(mc);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        reset(mc.level);
        if (level == null) return;
        long now = level.getGameTime();
        bursts.removeIf(b -> now - b.tick >= 11);
        reloads.values().removeIf(b -> now - b.tick >= 23);
        if (mc.screen != null || mc.getOverlay() != null) { blocked = true; return; }
        if (!mc.options.keyAttack.isDown()) blocked = false;
        else trigger(mc);
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || bursts.isEmpty()
                || level == null || level != Minecraft.getInstance().level) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var out = buffers.getBuffer(LIQUID);
        var camera = e.getCamera();
        float part = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 right = new Vec3(camera.getLeftVector()).scale(-1), up = new Vec3(camera.getUpVector());
        var brush = new Brush(out, e.getPoseStack().last().pose(), right, up);
        for (var b : bursts) {
            var s = b.shot;
            var start = b.origin.subtract(camera.getPosition());
            brush.paint(start, s.end().subtract(camera.getPosition()), s, level.getGameTime() - b.tick + part);
        }
        buffers.endBatch(LIQUID);
    }

    private record Brush(VertexConsumer out, Matrix4f pose, Vec3 right, Vec3 up) {
        void point(Vec3 p, int color) {
            out.addVertex(pose, (float)p.x, (float)p.y, (float)p.z).setColor(color);
        }
        void line(Vec3 a, Vec3 b, double width, int rgb, double alpha) {
            if (alpha <= 0 || width <= 0) return;
            Vec3 n = a.cross(b).normalize();
            if (n.lengthSqr() < .01) n = right;
            n = n.scale(width * .5);
            int color = (Math.clamp((int)(255*alpha),0,255)<<24) | rgb;
            point(a.add(n),color); point(a.subtract(n),color); point(b.subtract(n),color); point(b.add(n),color);
        }
        // Each half interpolates from the opaque centre through the rim to a transparent edge.
        void beam(Vec3 a, Vec3 b, double radius, int edge, int band, int core, double fade) {
            Vec3 normal = a.cross(b).normalize();
            if (normal.lengthSqr() < .01) normal = right;
            int solid = (int)(255 * fade) << 24;
            int mid = (int)(240 * fade) << 24;
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 n = normal.scale(radius * sign);
                Vec3 inner = n.scale(.27), middle = n.scale(.53), rim = n.scale(.73);
                strip(a,b,Vec3.ZERO,inner,solid|core,solid|core);
                strip(a,b,inner,middle,solid|core,solid|band);
                strip(a,b,middle,rim,solid|band,mid|edge);
                strip(a,b,rim,n,mid|edge,edge);
            }
        }
        void strip(Vec3 a, Vec3 b, Vec3 inner, Vec3 outer, int inside, int outside) {
            point(a.add(inner),inside); point(a.add(outer),outside);
            point(b.add(outer),outside); point(b.add(inner),inside);
        }
        Vec3 radial(double angle) { return right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))); }
        void ring(Vec3 c, double r, double width, int rgb, double alpha, double phase) {
            for (int i=0;i<32;i++) {
                if ((i%8)==7) continue;
                line(c.add(radial(i*Math.PI/16 + phase).scale(r)),c.add(radial((i+1)*Math.PI/16 + phase).scale(r)),width,rgb,alpha);
            }
        }
        void paint(Vec3 start, Vec3 end, Shot shot, float age) {
            double t = age / 6.0, fade = Math.max(0,1-t*t);
            boolean heal = shot.hit()==Hit.ALLY;
            int edge = heal ? LIME : DARK_RED;
            int band = heal ? 0xDFFF81 : OXBLOOD;
            int core = heal ? PALE_LIME : BLACK;
            Vec3 delta = end.subtract(start), dir = delta.normalize();
            if (fade > 0 && delta.lengthSqr() > .001) {
                // Narrow liquid core, layered translucent meniscus and broken highlights.
                beam(start,end,.066*fade,edge,band,core,fade);
                var tangent = dir.cross(up).normalize();
                var normal = tangent.cross(dir);
                int count = Math.min(72,(int)(delta.length()*3));
                for (int i=0;i<count;i++) {
                    double u = (i+.9*t)/count;
                    double angle = i*1.57+age*.66;
                    Vec3 offset = tangent.scale(Math.cos(angle)).add(normal.scale(Math.sin(angle))).scale(.045+.062*t);
                    Vec3 tip = start.add(delta.scale(u)).add(offset);
                    line(tip,tip.add(dir.scale(.05+.10*(i%3))),.012,edge,fade*.91);
                }
                ring(start,.014+.009*age,.008,edge,fade,age*.25);
            }
            if (shot.hit() == Hit.MISS) return;
            double f = Math.max(0,1-age/10.0);
            int tint = heal ? LIME : DARK_RED;
            if (heal) {
                ring(end,.12+age*.047,.032,tint,f,age*.13);
                for (int i=0;i<6;i++) {
                    Vec3 c = i==0 ? end : end.add(radial(i*2.51).scale(.3+.03*age)).add(up.scale(age*.035));
                    double r = i==0 ? .19 : .055 + .009*(i%3);
                    for (Vec3 axis : new Vec3[]{right,up}) {
                        line(c.subtract(axis.scale(r)), c.add(axis.scale(r)), r*.8,GREEN,f);
                        line(c.subtract(axis.scale(r*.87)), c.add(axis.scale(r*.87)), r*.5,PALE_LIME,f*1.5);
                    }
                }
            } else if (shot.hit()==Hit.ENEMY) {
                ring(end,.09+.054*age,.023,edge,fade,.25);
                for(int i=0;i<8;i++) {
                    Vec3 axis = radial(i*Math.PI/4+.32);
                    Vec3 tip = end.add(axis.scale((i%2==0?.48:.24)*(.5+fade*.5)));
                    line(end,tip,.055,edge,fade);
                    line(end,tip,.024,core,fade);
                }
            }
            for (int i=0;i<(heal?9:19);i++) {
                Vec3 v = radial(i*2.4).scale(.04+.012*(i%6)).add(dir.scale(-.045-.02*(i%4)));
                Vec3 p = end.add(v.scale(age+.4)).add(0,(heal?.036:-.005*age)*age,0);
                line(p,p.add(v.scale(f*1.3)),.039*f,i%4==0?core:tint,f);
            }
        }
    }
}
