package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.DragonPose;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import java.io.IOException;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** FangKnife mesh and hand transforms. Origin in the wrap, +Y toward the tip, +X toward the edge. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class FangKnife {
    private static final RenderType SURFACE = RenderType.entityCutoutNoCull(DimensionalRescue.id("textures/fang/knife.png"));

    private FangKnife() {}

    private static boolean matches(ItemStack stack) {
        return stack.is(RescueItems.FANG_KNIFE);
    }

    // GUI and spell knives share the 16px baked sprite. Only physical item views need the mesh.
    public static boolean render(ItemStack item, ItemDisplayContext view, boolean left, PoseStack stack,
                                 MultiBufferSource out, int light, int overlay) {
        if (!matches(item) || view == ItemDisplayContext.GUI || view == ItemDisplayContext.NONE) return false;
        Matrix4f pose = new Matrix4f(stack.last().pose());
        switch (view) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> itemOnly(pose, left);
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> thirdPerson(pose, left);
            case GROUND -> pose.rotateZ(-1.32f).scale(.00136f).translate(0, -76, 0);
            case FIXED -> pose.rotateY(Mth.PI).rotateZ(-.82f).scale(.0024f).translate(0, -76, 0);
            default -> { return false; }
        }
        return draw(item, pose, out, light, overlay);
    }

    private static final class Mesh {
        private static final float[] VERTICES = load();

        // Big-endian triangles, three vertices of XYZ / UV / normal each.
        private static float[] load() {
            try (var in = FangKnife.class.getResourceAsStream("/assets/cube_tale_dimensional_rescue/fang/knife.bin")) {
                if (in == null) throw new IOException("Missing Fang mesh");
                byte[] bytes = in.readAllBytes();
                if (bytes.length == 0 || bytes.length % 96 != 0) throw new IOException("Invalid Fang triangle stream");
                float[] data = new float[bytes.length / Float.BYTES];
                ByteBuffer.wrap(bytes).asFloatBuffer().get(data);
                return data;
            } catch (IOException ex) {
                com.mojang.logging.LogUtils.getLogger().error("Fang knife unavailable, using item sprite", ex);
                return new float[0];
            }
        }
    }

    private static boolean draw(ItemStack item, Matrix4f pose, MultiBufferSource out, int light, int overlay) {
        float[] data = Mesh.VERTICES;
        if (data.length == 0) return false;
        var vc = ItemRenderer.getFoilBufferDirect(out, SURFACE, true, item.hasFoil());
        Matrix3f normalMatrix = new Matrix3f(pose).invert().transpose();
        Vector3f pos = new Vector3f(), normal = new Vector3f();
        for (int i = 0; i < data.length; i += 24) {
            normal.set(data[i+5], data[i+6], data[i+7]).mul(normalMatrix).normalize();
            // Vanilla's item buffer uses quads. Repeat the last vertex for each triangle.
            for (int j = 0; j < 4; j++) {
                int k = i + Math.min(j, 2) * 8;
                if (j != 3) pos.set(data[k], data[k+1], data[k+2]).mulPosition(pose);
                vc.addVertex(pos.x, pos.y, pos.z, -1, data[k+3], data[k+4], overlay, light, normal.x, normal.y, normal.z);
            }
        }
        return true;
    }

    private static void thirdPerson(Matrix4f pose, boolean left) {
        float h = left ? -1 : 1;
        // ItemInHandLayer starts at the lower front corner. Center the wrap in the fist
        // and inherit the player's animated arm, including the slim-model offset.
        pose.translate(0, -1.53f / 16, 1.75f / 16)
            .rotateX(-.175f).rotateZ(-h * .14f).rotateY(h * 2.04f)
            .scale(h * .00250f, .00250f, .00250f);
    }

    // Other renderers can request an item-only view with vanilla transforms.
    private static void itemOnly(Matrix4f pose, boolean left) {
        float h = left ? -1 : 1;
        blade(pose.translate(.15f * h, -.021f, -.097f), h, 0, 0);
    }

    private static void blade(Matrix4f m, float h, float arc, float turn) {
        // Rotate in the cutting plane. As arc increases the long axis (+Y)
        // sweeps toward the edge (+X). Mirror the full motion for the left hand.
        m.rotateZ(h * (.25f + .22f * turn)).rotateX(-.36f + .11f * turn)
            .rotateY(h * (Mth.PI - 1.16f + .32f * turn))
            .rotateZ(-h * arc).scale(h * .00255f, .00255f, .00255f);
    }

    private static float smooth(float x) {
        float t = Mth.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // The wrap runs from about -45 to +38. Keep a point inside it past the
    // bottom clip plane even when vanilla view bob or a quick turn lifts the item.
    private static void anchorGrip(Matrix4f local, Matrix4f clip) {
        Vector4f p = new Vector4f(0, -28, 0, 1).mul(local).mul(clip);
        float rise = p.y + 1.035f * p.w;
        float slope = clip.m11() + 1.035f * clip.m13();
        if (rise > 0 && slope > .1f) local.m31(local.m31() - rise / slope);
    }

    @SubscribeEvent
    public static void renderFirstPerson(RenderHandEvent event) {
        if (!matches(event.getItemStack())) return;
        var player = Minecraft.getInstance().player;
        if (player == null || player.isScoping() || DragonPose.active(player)
                || Minecraft.getInstance().getCameraEntity() != player) return;
        boolean main = event.getHand() == InteractionHand.MAIN_HAND;
        float h = (player.getMainArm() == HumanoidArm.RIGHT) == main ? 1 : -1;
        float t = event.getSwingProgress();
        float lift = smooth(t / .18f);
        float cut = smooth((t - .18f) / .39f);
        float recover = smooth((t - .57f) / .43f);
        float raised = lift - recover, follow = cut - recover;
        float turn = smooth((t - .17f) / .23f) * (1 - smooth((t - .67f) / .33f));
        float crest = 4 * cut * (1 - cut);
        float low = 4 * recover * (1 - recover);
        float arc = -.11f * raised + 1.26f * follow;

        float drop = event.getEquipProgress();
        if (main && !player.isHandsBusy() && matches(player.getMainHandItem())) {
            // Preserve actual switching, but avoid stacking a cooldown dip on top of a cut.
            float strength = player.getAttackStrengthScale(event.getPartialTick());
            drop = Math.max(0, drop - (1 - strength * strength * strength));
        }
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        Matrix4f parent = event.getPoseStack().last().pose();
        Matrix4f clip = new Matrix4f(projection).mul(RenderSystem.getModelViewMatrix()).mul(parent);
        float depth = .817f - .197f * raised + .115f * follow - .176f * crest + .125f * low;
        float side = .87f - .082f * raised - .64f * follow - .075f * crest;
        // Match the lower corner used by vanilla swords. Bring the hilt closer
        // during the windup, keeping its lower end off screen all the way through.
        float x = h * depth * side * Math.min(1f, .81f / projection.m00());
        float y = .035f - depth / projection.m11() - .92f * drop;
        Matrix4f local = new Matrix4f().translation(x, y, -depth);
        blade(local, h, arc, turn);
        anchorGrip(local, clip);
        Matrix4f pose = new Matrix4f(parent).mul(local);
        if (draw(event.getItemStack(), pose, event.getMultiBufferSource(),
                event.getPackedLight(), OverlayTexture.NO_OVERLAY)) event.setCanceled(true);
    }
}
