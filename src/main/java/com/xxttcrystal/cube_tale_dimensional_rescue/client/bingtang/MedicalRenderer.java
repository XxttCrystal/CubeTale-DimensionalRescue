package com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.Ampoule;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.DragonPose;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.LimbBend;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class MedicalRenderer extends BlockEntityWithoutLevelRenderer {
    private static final WeakHashMap<LivingEntity, Matrix4f> poses = new WeakHashMap<>();
    private record Swing(int tick, float duration) {}
    private static final WeakHashMap<LivingEntity,Swing> swings = new WeakHashMap<>();
    private static MedicalMesh gun, saw;

    private MedicalRenderer(Minecraft mc) { super(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()); }

    @SubscribeEvent public static void register(RegisterClientExtensionsEvent e) {
        e.registerItem(new IClientItemExtensions() {
            private MedicalRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new MedicalRenderer(Minecraft.getInstance());
                return renderer;
            }
        }, RescueItems.HORMONE_INJECTOR.get(), RescueItems.ABYSSAL_CIRCULAR_SAW.get());
    }

    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener(new SimplePreparableReloadListener<MedicalMesh[]>() {
            @Override protected MedicalMesh[] prepare(ResourceManager resources, ProfilerFiller profiler) {
                return new MedicalMesh[]{new MedicalMesh(resources,"hormone_injector"),new MedicalMesh(resources,"abyssal_circular_saw")};
            }
            @Override protected void apply(MedicalMesh[] meshes, ResourceManager resources, ProfilerFiller profiler) {
                gun = meshes[0]; saw = meshes[1];
            }
        });
    }

    @SubscribeEvent public static void animate(ClientTickEvent.Post e) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (var p : level.players()) {
            if (!p.getMainHandItem().is(RescueItems.ABYSSAL_CIRCULAR_SAW.get())) { swings.remove(p); continue; }
            if (p.swinging && p.swingTime == 1 && p.swingingArm == InteractionHand.MAIN_HAND)
                swings.put(p,new Swing(p.tickCount, (float)(20/Math.max(.1,p.getAttributeValue(Attributes.ATTACK_SPEED)))));
        }
    }

    private static float cycle(LivingEntity p, boolean injector, float partial) {
        if (injector) return AmpouleEffects.reload(p.getId(),partial);
        Swing swing = swings.get(p);
        return swing == null ? 0 : Mth.clamp((p.tickCount - swing.tick + partial) / swing.duration,0,1);
    }

    private static float kick(float t) { return Mth.sin(Math.min(1,t*6)*Mth.PI); }
    private static float arc(float t) { return Mth.sin(Mth.PI*(float)Math.pow(t,.76)); }

    // Model coordinates of the grip: (-3,-4,0) on the pistol and (0,0,0) on the long shaft.
    private static Matrix4f view(boolean injector, float side, float t, float equip) {
        float recoil = kick(t), swing = arc(t);
        var m = new Matrix4f().scale(side,1,1);
        if (injector) {
            m.translate(.28f,-.263f-.42f*equip,-.46f+.034f*recoil)
                    .rotateY(1.88f).rotateZ(.065f*recoil).scale(.0105f).translate(3,4,0);
        } else {
            m.translate(.31f-.39f*swing,-.34f-.42f*equip-.08f*swing,-.53f-.14f*swing)
                    .rotateY(1.43f).rotateZ(-.89f-.73f*swing).rotateX(.08f-.29f*swing).rotateY(-1.20f+.43f*swing).scale(.013f);
        }
        return m;
    }

    @SubscribeEvent public static void first(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        var stack = event.getItemStack();
        if (player == null || gun == null || !Ampoule.weapon(stack)) return;
        event.setCanceled(true);
        if (mc.getCameraEntity()!=player) return;
        boolean main = event.getHand()==InteractionHand.MAIN_HAND;
        float side = (player.getMainArm()==HumanoidArm.RIGHT)==main ? 1 : -1;
        boolean injector = Ampoule.gun(stack);
        float t = main ? cycle(player,injector,event.getPartialTick()) : 0;
        Matrix4f model = view(injector,side,t,event.getEquipProgress());
        (injector ? gun : saw).draw(new Matrix4f(event.getPoseStack().last().pose()).mul(model),
                event.getMultiBufferSource(),event.getPackedLight(),t*(injector ? 1.1f : 1.2f));
        if (player.isInvisible()) return;
        hand(event, side, model.transformPosition(injector ? new Vector3f(-3,-4,0) : new Vector3f()));
        if (main && player.getOffhandItem().isEmpty()) {
            var support = model.transformPosition(injector ? new Vector3f(11,4,0) : new Vector3f(0,23,0));
            if (injector) support.y -= .085f*Mth.sin(t*Mth.PI);
            hand(event,-side,support);
        }
    }

    private static void hand(RenderHandEvent event, float side, Vector3f palm) {
        var mc = Minecraft.getInstance();
        if (!(mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof PlayerRenderer renderer)) return;
        var model = renderer.getModel();
        var skin = event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(mc.player.getSkin().texture()));
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(palm.x,palm.y,palm.z);
        var dir = new Vector3f(palm).sub(side*.39f,-.56f,-.05f).normalize();
        pose.mulPose(new Quaternionf().rotationTo(0,1,0,dir.x,dir.y,dir.z));
        pose.scale(-.58f,.75f,.58f);
        pose.translate(side*.0625f,-.52f,0);
        ModelPart arm = side>0 ? model.rightArm : model.leftArm;
        ModelPart sleeve = side>0 ? model.rightSleeve : model.leftSleeve;
        for (var piece : new ModelPart[]{arm,sleeve}) {
            var saved = piece.storePose();
            var part = (LimbBend.Part)(Object)piece;
            var bend = part.styx$joint();
            part.styx$joint(null);
            piece.loadPose(PartPose.ZERO);
            piece.render(pose,skin,event.getPackedLight(),OverlayTexture.NO_OVERLAY);
            piece.loadPose(saved);
            part.styx$joint(bend);
        }
        pose.popPose();
    }

    public static boolean held(LivingEntity p) { return Ampoule.weapon(p.getMainHandItem()) && !p.isUsingItem(); }

    public static void pose(HumanoidModel<?> model, LivingEntity p, float partial) {
        boolean injector = Ampoule.gun(p.getMainHandItem());
        float side = p.getMainArm()==HumanoidArm.RIGHT ? 1 : -1;
        float t = cycle(p,injector,partial);
        float sweep = injector ? 0 : arc(t);
        boolean both = p.getOffhandItem().isEmpty();
        float yaw = model.head.yRot - side*(injector ? 0 : .15f + .84f*sweep);
        float pitch = model.head.xRot + (injector ? -.06f*kick(t) : -.35f + .97f*sweep);
        float drop = model.body.y + 2f;
        float turn = model.head.yRot + side*(both ? .5f : 0);
        if (both) model.body.yRot = turn;
        var shoulder = new Vector3f(-side*5.45f,drop,0).rotateY(turn);
        var other = new Vector3f(side*5.45f,drop,0).rotateY(turn);
        var grip = new Vector3f(-side*(injector ? 1.8f : 4.65f),injector ? 1.6f : 2.65f,-6.85f)
                .rotateX(pitch).rotateY(model.head.yRot).add(0,drop,0);
        var m = new Matrix4f().rotationY(yaw).rotateX(pitch).rotateY(Mth.HALF_PI).rotateX(Mth.PI);
        if (injector) m.scale(.246f,.246f,.246f*side).translate(3,4,0);
        else m.rotateZ(-1.20f).rotateY(.15f*side).scale(.295f,.295f,.295f*side);
        var support = m.transformPosition(injector ? new Vector3f(9,4,0) : new Vector3f(0,15,0));
        // Fit both palms to the shaft while the shoulders stay on the torso.
        for (int i=0; i<3; i++) {
            if (grip.distance(shoulder)>8.4f) grip.sub(shoulder).normalize(8.4f).add(shoulder);
            if (!both) break;
            var reach = new Vector3f(grip).add(support).sub(other);
            if (reach.length()>9.85f) grip.set(reach.normalize(9.85f)).add(other).sub(support);
        }
        m.translateLocal(grip);
        ModelPart main = side>0 ? model.rightArm : model.leftArm;
        DragonPose.reach(main,shoulder,grip,side,8.5f);
        if (both) DragonPose.reach(side>0 ? model.leftArm : model.rightArm,other,support.add(grip),-side,10);
        // Undo vanilla ItemInHandLayer's palm transform before applying the two-hand rig.
        var hand = new Matrix4f().translation(main.x,main.y,main.z).rotateZ(main.zRot).rotateY(main.yRot).rotateX(main.xRot)
                .rotateX(-Mth.HALF_PI).rotateY(Mth.PI).translate(side,2,-10);
        poses.put(p,hand.invert().mul(m));
    }

    public static boolean third(LivingEntity p, ItemStack item, ItemDisplayContext view, boolean left, PoseStack stack,
                                MultiBufferSource buffers,int light) {
        if (gun==null || p==null || !Ampoule.weapon(item) || (view!=ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                && view!=ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) return false;
        boolean main = left==(p.getMainArm()==HumanoidArm.LEFT), injector = Ampoule.gun(item);
        var rig = main && held(p) ? poses.get(p) : null;
        var m = new Matrix4f(stack.last().pose());
        if (rig != null) m.scale(1/16f).mul(rig);
        else {
            m.translate(0,-.125f,.125f).rotateY(Mth.HALF_PI);
            if (injector) m.scale(.0154f).translate(3,4,0);
            else m.rotateZ(-.4f).scale(.0184f);
        }
        float t = main ? cycle(p,injector,Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) : 0;
        (injector?gun:saw).draw(m,buffers,light,t*(injector?1.1f:1.2f));
        return true;
    }

    /** Sample once from the firing ray. Recoil, equip animation and subsequent cameras cannot move it. */
    static Vec3 shotOrigin(Ampoule.Shot shot) {
        var mc = Minecraft.getInstance();
        var shooter = mc.level.getEntity(shot.shooter());
        float side = shooter instanceof LivingEntity owner && owner.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
        var forward = shot.end().subtract(shot.start()).normalize();
        if (forward.lengthSqr() < .01) return shot.start();
        var right = forward.cross(new Vec3(0, 1, 0)).normalize();
        if (right.lengthSqr() < .01) {
            double yaw = shooter == null ? 0 : shooter.getYRot() * Mth.DEG_TO_RAD;
            right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        }
        var up = right.cross(forward);
        boolean first = shooter == mc.player && mc.getCameraEntity() == shooter && mc.options.getCameraType().isFirstPerson();
        // Resting barrel in the first-person hand frame or the standing third-person grip.
        var offset = first ? view(true, side, 0, 0).transformPosition(36.38f, 12.4f, 0, new Vector3f())
                : new Vector3f(side * .145f, -.145f, -.87f);
        return shot.start().add(right.scale(offset.x)).add(up.scale(offset.y)).add(forward.scale(-offset.z));
    }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext view, PoseStack pose,
                                       MultiBufferSource buffers, int light, int overlay) {
        if (gun==null) return;
        var m = new Matrix4f(pose.last().pose()).translate(.5f,.5f,.5f);
        float size = view==ItemDisplayContext.GROUND ? .82f : 1.05f;
        if (Ampoule.gun(stack)) gun.draw(m.rotateZ(.45f).scale(size/52).translate(-12,-2,0),buffers,light,0);
        else saw.draw(m.rotateZ(-.63f).scale(size/142).translate(0,-8,0),buffers,light,0);
    }
}
