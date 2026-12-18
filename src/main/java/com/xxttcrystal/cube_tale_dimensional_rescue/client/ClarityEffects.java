package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.StillClarity;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldCue;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.BladeTrailRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.EntityAfterimageModel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class ClarityEffects {
    private static final int JADE = 0x9AE3C7, PALE = 0xD4F9E5;
    private static final double TURN = Math.PI * 2;
    private static final RenderType GLYPHS = RenderType.text(TextureAtlas.LOCATION_PARTICLES);
    private static final List<ResourceLocation> RUNES = IntStream.range(0, 26)
            .mapToObj(index -> ResourceLocation.withDefaultNamespace("sga_" + (char)('a' + index))).toList();
    private record Flash(Vec3 from, Vec3 to, long tick, int seed, EntityAfterimageModel.Snapshot model) {}
    private static final ArrayDeque<Flash> FLASHES = new ArrayDeque<>();
    private static ClientLevel scene;

    private static void scene(ClientLevel level) {
        if (scene != level) { FLASHES.clear(); scene = level; }
    }
    public static void flash(ThreefoldCue cue) {
        var level = Minecraft.getInstance().level;
        scene(level);
        if (level == null) return;
        var model = level.getEntity(cue.caster()) instanceof Player player ? EntityAfterimageModel.capture(player, 1).orElse(null) : null;
        if (FLASHES.size() >= 32) FLASHES.removeFirst();
        FLASHES.add(new Flash(cue.origin(), cue.end(), level.getGameTime(), cue.caster(), model));
    }

    private record Pen(Matrix4f matrix, MultiBufferSource.BufferSource buffers, TextureAtlas atlas, Vec3 right, Vec3 up) {
        void rune(Vec3 point, double size, int index, int tint, double alpha) {
            if (alpha <= .015) return;
            var sprite = atlas.getSprite(RUNES.get(Math.floorMod(index, 26)));
            int argb = ((int)(255 * Math.min(1, alpha)) << 24) | tint;
            var out = buffers.getBuffer(GLYPHS);
            Vec3 across = right.scale(size), high = up.scale(size);
            vertex(out, point.subtract(across).subtract(high), sprite.getU0(), sprite.getV1(), argb);
            vertex(out, point.add(across).subtract(high), sprite.getU1(), sprite.getV1(), argb);
            vertex(out, point.add(across).add(high), sprite.getU1(), sprite.getV0(), argb);
            vertex(out, point.subtract(across).add(high), sprite.getU0(), sprite.getV0(), argb);
        }
        void vertex(VertexConsumer out, Vec3 point, float texU, float texV, int argb) {
            out.addVertex(matrix, (float)point.x, (float)point.y, (float)point.z).setColor(argb).setUv(texU, texV).setLight(LightTexture.FULL_BRIGHT);
        }
    }
    private static Vec3 orbit(Vec3 base, double theta, double radius, double height) {
        return base.add(Math.cos(theta)*radius, height, Math.sin(theta)*radius);
    }
    private static void ward(Pen pen, Vec3 base, double time, int seed, float opacity) {
        for (int layer = 0; layer < 3; layer++) {
            double direction = layer == 1 ? -1 : 1;
            double angle = time * direction * (.052 + layer*.006) + seed + layer*1.8;
            double radius = layer == 1 ? 1.14 : .92, height = .30 + layer*.64;
            for (int index = 0; index < 12; index++) {
                double phase = angle + TURN*index/12;
                pen.rune(orbit(base, phase, radius, height + .08*Math.sin(phase)), .083, seed+index*7+layer*3, index%3==0?PALE:JADE, opacity);
            }
            for (int strand = 0; strand < 2; strand++) {
                var sections = new ArrayList<BladeTrailRenderer.Section>(15);
                for (int sample = 0; sample <= 14; sample++) {
                    float age = sample/14f;
                    double phase = angle + strand*Math.PI - age*direction*2.5;
                    Vec3 center = orbit(base, phase, radius+.04, height-.14+.08*Math.sin(phase)+age*.05);
                    sections.add(new BladeTrailRenderer.Section(center, center.add(0, .012+.044*Math.sin(age*Math.PI), 0), age));
                }
                BladeTrailRenderer.draw(pen.buffers.getBuffer(BladeTrailRenderer.renderType()), pen.matrix, sections, 0x9D57B99C, 0xFFB8EED7, opacity);
            }
        }
        for (int index = 0; index < 7; index++) {
            double head = (time/37 + index/7.0) % 1;
            for (int tail = 3; tail >= 0; tail--) {
                double progress = head - tail*.036;
                if (progress < 0) continue;
                double phase = index*2.4+seed+progress*2.2;
                pen.rune(orbit(base, phase, 1.33-progress*.17, .08+progress*2.25), .086-tail*.015,
                        (int)Math.floor(time/5-tail*.3)+index*3, tail==0?PALE:JADE, opacity*Math.sin(progress*Math.PI)/(1+tail));
            }
        }
    }
    @SubscribeEvent public static void world(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance(); scene(mc.level);
        if (scene == null || mc.player == null || !(mc.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES) instanceof TextureAtlas atlas)) return;
        long now = scene.getGameTime(); float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        var matrix = event.getPoseStack().last().pose(); var buffers = mc.renderBuffers().bufferSource();
        var right = event.getCamera().getLeftVector(); var up = event.getCamera().getUpVector();
        var pen = new Pen(matrix, buffers, atlas, new Vec3(-right.x,-right.y,-right.z), new Vec3(up.x, up.y, up.z));
        boolean rendered = false;
        for (var player : scene.players()) {
            long remaining = StillClarity.remaining(player);
            if (remaining <= 0 || player.distanceToSqr(camera)>48*48 || player.isInvisibleTo(mc.player)
                    || player == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) continue;
            float opacity = (float)Math.min(1, Math.min(61-remaining+partial, remaining-partial)/5);
            ward(pen, player.getPosition(partial).subtract(camera), StillClarity.DURATION-remaining+partial, player.getId(), opacity);
            rendered = true;
        }
        FLASHES.removeIf(flash -> now-flash.tick()>=13);
        for (var flash : FLASHES) {
            double age = (now-flash.tick()+partial)/13, fade = 1-age;
            for (int end = 0; end < 2; end++) {
                Vec3 center = (end == 0 ? flash.from() : flash.to()).subtract(camera);
                for (int index = 0; index < 28; index++) {
                    double height = (index%3)*.62+.3+(index%5-1)*age*.30;
                    double angle = index*2.4+flash.seed()+age*.35;
                    pen.rune(orbit(center, angle, .70+(1-fade*fade)*(1.1+index%4*.24), height), .095*fade+.025, index*7+flash.seed(), JADE, fade);
                }
            }
            if (flash.model()!=null) {
                for (int index = 0; index < 6; index++) {
                    Vec3 point = flash.from().lerp(flash.to(), index/6.0).subtract(camera);
                    if (point.add(0,1.5,0).lengthSqr()>.75)
                        flash.model().draw(buffers.getBuffer(flash.model().renderType()), matrix, point, JADE, (float)(fade*(.23+.035*index)));
                }
                buffers.endBatch(flash.model().renderType());
            }
            rendered = true;
        }
        if (rendered) { buffers.endBatch(GLYPHS); buffers.endBatch(BladeTrailRenderer.renderType()); }
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getCameraEntity()!=mc.player || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
        long remaining = StillClarity.remaining(mc.player);
        if (remaining<=0) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time=StillClarity.DURATION-remaining+partial;
        float opacity=(float)Math.min(1, Math.min(time+1, remaining-partial)/7);
        GuiGraphics gui=event.getGuiGraphics();
        int width=gui.guiWidth(), height=gui.guiHeight();
        for (int motif=0; motif<10; motif++) {
            double phase=TURN*motif/10 + time*.008;
            double cosine=Math.cos(phase), sine=Math.sin(phase);
            double horizontal=width*.5+(width*.5-10)*Math.copySign(Math.pow(Math.abs(cosine),.52),cosine);
            double vertical=height*.5+(height*.5-9)*Math.copySign(Math.pow(Math.abs(sine),.52),sine);
            var pose=gui.pose(); pose.pushPose(); pose.translate(horizontal,vertical,0);
            pose.mulPose(Axis.ZP.rotation((float)Math.atan2(height*cosine*Math.pow(Math.max(.01,Math.abs(sine)),-.48),-width*sine*Math.pow(Math.max(.01,Math.abs(cosine)),-.48))));
            int jade=((int)(155*opacity)<<24)|JADE, light=((int)(208*opacity)<<24)|PALE;
            gui.fill(-21,2,-5,3,jade); gui.fill(-13,0,-1,1,light); gui.fill(-30,4,-16,5,jade);
            if ((motif&1)==0) {
                gui.fill(-2,-1,2,1,light); gui.fill(1,-4,3,-1,light); gui.fill(3,-6,8,-4,light);
                gui.fill(8,-4,10,0,light); gui.fill(5,0,9,2,light); gui.fill(4,-2,6,0,jade);
                gui.fill(9,1,15,2,jade); gui.fill(14,-1,18,1,jade); gui.fill(17,-3,25,-2,jade);
            }
            pose.popPose();
        }
    }
    private ClarityEffects() {}
}
