package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.MusicNote;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.client.ScorePen.*;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class MusicNoteRenderer extends EntityRenderer<MusicNote> {
    private MusicNoteRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(MusicNote.TYPE.get(), MusicNoteRenderer::new);
    }
    @Override public ResourceLocation getTextureLocation(MusicNote entity) {
        return DimensionalRescue.id("textures/gui/spell/lanmao_creation.png");
    }

    @Override public void render(MusicNote note, float yaw, float part, PoseStack pose, MultiBufferSource buffers, int light) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        Vec3 pos = note.getPosition(part), eye = camera.getPosition();
        double distance = pos.distanceTo(eye);
        boolean first = note.getOwner() == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        double alpha = first ? Math.clamp((distance - .82) / 2.15, 0, 1)
                : Math.clamp((distance - .46) / .78, 0, 1);
        if (alpha < .02) return;
        var pen = new ScorePen(buffers.getBuffer(FX), pose.last().pose(), pos, eye,
                new Vec3(camera.getLeftVector()).scale(-1), new Vec3(camera.getUpVector()));
        var shade = tone(note.finale(), note.dark());
        double radius = note.giant() ? .97 : .32;
        double age = note.tickCount + part + note.getId() % 37;
        int lines = note.giant() ? 5 : 1;
        if (distance < 42) for (int line = 0; line < lines; line++) {
            double offset = lines == 1 ? 0 : (line - 2) * .105;
            Vec3 a = pos.add(0, offset, 0);
            for (int i = 0; i < (note.giant() ? 6 : 4) && note.trail(i) != null; i++) {
                Vec3 b = note.trail(i).add(0, offset + .055 * Math.sin(i * .71 + age * .28), 0);
                double fade = alpha * (1 - i / (note.giant() ? 6d : 4d));
                if (a.distanceToSqr(eye) > .55 && b.distanceToSqr(eye) > .55)
                    pen.gleaming(a, b, .026, line % 2 == 0 ? shade : gleam(note.finale()), fade * .82);
                a = b;
            }
        }
        pen.orb(pos, radius, age, note.finale(), note.dark(), alpha);
        if (note.giant()) {
            for (int i = 0; i < 3; i++) {
                double angle = age * .16 + Math.TAU * i / 3;
                Vec3 b = pos.add(pen.up.scale(1.13 * Math.sin(angle))).add(pen.right.scale(1.13 * Math.cos(angle)));
                pen.note(b, .17, -.18, shade, outline(note.dark()), gleam(note.finale()), alpha);
            }
        }
    }
}
