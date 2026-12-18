package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Styx;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class WhiteBladeRenderer extends EntityRenderer<WhiteBlade> {
    private static final ModelResourceLocation KNIFE = ModelResourceLocation.standalone(DimensionalRescue.id("item/white_knife"));
    private final ItemStack sword = Items.IRON_SWORD.getDefaultInstance();

    private final java.util.Map<Integer, java.util.Set<Integer>> ribbons = new java.util.HashMap<>();
    private long sample = -1;

    private boolean ribbon(WhiteBlade blade) {
        long now = blade.level().getGameTime();
        if (now != sample) {
            ribbons.clear();
            sample = now;
        }
        if (blade.getOwner() == null) return false;
        var ids = ribbons.computeIfAbsent(blade.getOwner().getId(), key -> new java.util.HashSet<>());
        double distance = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(blade.position());
        if (distance>48*48 || WhitePassives.hidden(Minecraft.getInstance().player,blade.getOwner())) return false;
        if (ids.size() < (distance>24*24 ? 2 : 6)) ids.add(blade.getId());
        return ids.contains(blade.getId());
    }

    private WhiteBladeRenderer(EntityRendererProvider.Context context) { super(context); }

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WhiteBlade.TYPE.get(), WhiteBladeRenderer::new);
    }

    @SubscribeEvent public static void load(ModelEvent.RegisterAdditional event) { event.register(KNIFE); }

    @SubscribeEvent public static void conceal(RenderPlayerEvent.Pre event) {
        if (WhitePassives.hidden(Minecraft.getInstance().player, event.getEntity())) event.setCanceled(true);
    }

    @Override public ResourceLocation getTextureLocation(WhiteBlade weapon) {
        return DimensionalRescue.id("textures/item/white_mage_projectile.png");
    }

    @Override public void render(WhiteBlade weapon, float yaw, float partial, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        var mc = Minecraft.getInstance();
        var phase = weapon.phase();
        if (phase == WhiteBlade.Phase.HOVER && (weapon.getOwner() == null
                || WhitePassives.hidden(mc.player, weapon.getOwner()))) return;
        // Keep the caster's outgoing fan from covering the reticle as it crosses the near plane.
        float size = 1;
        if ((phase == WhiteBlade.Phase.STORM || phase == WhiteBlade.Phase.PETAL)
                && mc.player != null && weapon.getOwner() == mc.player && mc.getCameraEntity() == mc.player
                && mc.options.getCameraType().isFirstPerson()) {
            Vec3 offset = weapon.getPosition(partial).subtract(mc.gameRenderer.getMainCamera().getPosition());
            float depth = (float) offset.dot(mc.player.getViewVector(partial));
            if (depth <= .45f) return;
            size = Mth.clamp((depth - .45f) / 2.8f, 0f, 1f);
        }
        float age = weapon.tickCount + partial;
        poses.pushPose();
        if (size < 1) poses.scale(size, size, size);
        if (phase == WhiteBlade.Phase.HOVER && weapon.getOwner() != null) {
            poses.mulPose(Axis.YP.rotationDegrees(-weapon.getOwner().getViewYRot(partial)));
            poses.mulPose(Axis.ZP.rotationDegrees(90 + weapon.formationSlot() * 16));
        } else {
            if ((phase == WhiteBlade.Phase.RETURN || phase == WhiteBlade.Phase.SEEK) && ribbon(weapon))
                wake(weapon, poses.last(), buffers, partial);
            poses.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial, weapon.yRotO, weapon.getYRot()) - 90));
            poses.mulPose(Axis.ZP.rotationDegrees(Mth.rotLerp(partial, weapon.xRotO, weapon.getXRot())));
        }
        if (phase == WhiteBlade.Phase.ARROW) {
            Styx.renderGiant(poses, buffers, light, weapon, partial);
        } else {
            if (phase == WhiteBlade.Phase.HOVER) poses.translate(.032 * Math.sin(age * .24 + weapon.getId()), 0, 0);
            if (phase == WhiteBlade.Phase.RETURN || phase == WhiteBlade.Phase.SEEK)
                poses.mulPose(Axis.XP.rotationDegrees(age * 24));
            else if (phase != WhiteBlade.Phase.HOVER && phase != WhiteBlade.Phase.SWORD)
                poses.mulPose(Axis.XP.rotationDegrees(52));
            int slot = weapon.formationSlot();
            boolean flash = weapon.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition())<=24*24 && switch (phase) {
                case STORM -> age < 2 && Math.abs(slot) == 2;
                case SUSPEND -> age >= 4 && age < 6 && slot == 0;
                case SWORD -> age < 2 && slot == 0;
                case HOVER -> Math.abs(age - (Math.abs(slot)+1)) < 1;
                default -> false;
            };
            if (flash) {
                var glint = buffers.getBuffer(WAKE);
                var mat = poses.last();
                int color = phase == WhiteBlade.Phase.SWORD ? 0xEDF0DFFF : 0xF2CEFFFF;
                for (int i=0; i<2; i++) {
                    Vec3 side = i==0 ? new Vec3(0,.047,0) : new Vec3(0,0,.047);
                    Vec3 mid = new Vec3(.32,0,0);
                    point(glint,mat,mid.add(-.28,0,0),color & 0xffffff);
                    point(glint,mat,mid.add(side),color);
                    point(glint,mat,mid.add(.24,0,0),color & 0xffffff);
                    point(glint,mat,mid.subtract(side),color);
                }
            }
            poses.mulPose(Axis.ZP.rotationDegrees(-45));
            if (phase == WhiteBlade.Phase.SWORD) {
                mc.getItemRenderer().renderStatic(sword, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
                        poses, buffers, weapon.level(), weapon.getId());
            } else {
                poses.scale(.74f, .74f, .74f);
                mc.getItemRenderer().render(sword, ItemDisplayContext.NONE, false, poses, buffers,
                        light, OverlayTexture.NO_OVERLAY, mc.getModelManager().getModel(KNIFE));
            }
        }
        poses.popPose();
    }

    private static final int[] WAKE_COLORS = {0xD0D9FFFF, 0x8082CCEB, 0x344F8EC6, 0x005A79A8};
    private static final RenderType WAKE = RenderType.entityTranslucentEmissive(DimensionalRescue.id("textures/styx/light.png"));

    /** A short tapered ribbon follows the last three flight vectors instead of predicting the next turn. */
    private static void wake(WhiteBlade weapon, PoseStack.Pose pose, MultiBufferSource buffers, float partial) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(weapon.getPosition(partial));
        if (eye.lengthSqr() < 1) return;
        Vec3 start = Vec3.ZERO, edge = null;
        var out = buffers.getBuffer(WAKE);
        for (int i = 0; i < 3; i++) {
            Vec3 back = weapon.wakeMotion(i, partial).reverse();
            if (back.lengthSqr() < 1e-5) return;
            Vec3 end = start.add(back.lengthSqr() > 1.44 ? back.normalize().scale(1.2) : back);
            Vec3 normal = eye.subtract(start).cross(back).normalize();
            if (edge == null) edge = normal.scale(.04);
            Vec3 next = normal.scale(.012 * (2 - i) + .004);
            point(out, pose, start.add(edge), WAKE_COLORS[i]);
            point(out, pose, start.subtract(edge), WAKE_COLORS[i]);
            point(out, pose, end.subtract(next), WAKE_COLORS[i + 1]);
            point(out, pose, end.add(next), WAKE_COLORS[i + 1]);
            start = end;
            edge = next;
        }
    }

    private static void point(VertexConsumer out, PoseStack.Pose pose, Vec3 p, int argb) {
        out.addVertex(pose, (float)p.x, (float)p.y, (float)p.z).setColor(argb).setUv(.5f, .5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0).setNormal(pose, 0, 1, 0);
    }
}
