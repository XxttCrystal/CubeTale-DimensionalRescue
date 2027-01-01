package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Shade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

/** The empty cloak, the blue-eyed mirror and the captive wisp share one box-UV sheet. */
final class ReaperModel {
    static final ResourceLocation SKIN=DimensionalRescue.id("textures/entity/reaper_shade.png");
    private static final ResourceLocation GLOW=DimensionalRescue.id("textures/entity/reaper_eyes.png");
    static final ModelResourceLocation SCYTHE=ModelResourceLocation.standalone(DimensionalRescue.id("item/reaper_scythe"));
    private static final int FULL=LightTexture.FULL_BRIGHT, NONE=OverlayTexture.NO_OVERLAY;
    private final ModelPart robe, ghost, hood, sleeve, reach, grip;
    private final ItemStack starter;

    ReaperModel() {
        // Use the same starting stack the selection screen lists. Never copy the caster's current hand.
        var items=Characters.REGISTRY.get(Characters.FUN).startingItems();
        starter=items.isEmpty()?ItemStack.EMPTY:items.getFirst();
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=root.addOrReplaceChild("robe",CubeListBuilder.create(),PartPose.ZERO);
        var cowl=box(body,"hood",0,0,12,11,11,0,-31,-.5f);
        box(cowl,"gaze",46,0,8,8,7,0,2,-.6f);
        box(cowl,"hollow",76,49,8,8,7,0,2,-.6f);
        box(body,"shoulders",76,0,16,4,8,0,-20,0);
        box(body,"habit",0,22,10,12,6,0,-17,0);
        var hand=box(body,"sleeve",32,22,5,10,6,7.5f,-18,0);
        var other=box(body,"reach",54,22,5,10,6,-7,-18,0);
        box(hand,"grip",76,22,3,4,4,0,9.8f,0);
        box(other,"fingers",90,22,3,4,4,0,8.6f,0);
        box(body,"cloak",76,30,14,18,1,0,-18,3.8f);
        box(body,"left_fold",0,40,5,9,3,-2.45f,-10,-1.8f);
        box(body,"right_fold",16,40,5,9,3,2.45f,-10,-1.8f);

        var soul=box(root,"soul",32,38,8,8,6,0,-36,0);
        box(soul,"tail",60,38,5,8,3,0,7,0);
        box(soul,"wisp_left",106,32,2,5,2,-4,5,0);
        box(soul,"wisp_right",114,32,2,5,2,4,5,0);
        var baked=LayerDefinition.create(mesh,128,64).bakeRoot();
        robe=baked.getChild("robe");
        hood=robe.getChild("hood");
        sleeve=robe.getChild("sleeve");
        reach=robe.getChild("reach");
        grip=sleeve.getChild("grip");
        ghost=baked.getChild("soul");
    }

    // The authoring file reads this list as the UV template. Positions are the top centre of each box.
    private static PartDefinition box(PartDefinition parent,String name,int u,int v,int w,int h,int d,
                                      float x,float y,float z) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                .addBox(-w*.5f,0,-d*.5f,w,h,d),PartPose.offset(x,y,z));
    }

    void draw(Shade actor,double time,PoseStack pose,MultiBufferSource buffers) {
        boolean soul=actor.kind()==Shade.SOUL, mirror=actor.kind()==Shade.MIRROR;
        float breathe=(float)Math.sin(time);
        if (soul) {
            ghost.getChild("tail").zRot=.21f*breathe;
            ghost.getChild("tail").xRot=.15f;
            ghost.getChild("wisp_left").zRot=.48f+.21f*breathe;
            ghost.getChild("wisp_right").zRot=-.48f-.21f*breathe;
        } else {
            dress(mirror,breathe);
        }
        // ModelPart uses north and +Y down. The actor's local forward is +Z.
        pose.scale(1,-1,-1);
        var part=soul?ghost:robe;
        int color=actor.hurtTime>0?0xffff7786:mirror||soul?0xffffffff:0xffb7a3ff;
        part.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),FULL,NONE,color);
        part.render(pose,buffers.getBuffer(RenderType.eyes(GLOW)),FULL,NONE);
        if (mirror) weapon(actor,pose,buffers,breathe,0,0,255);
    }

    private void dress(boolean mirror,float breathe) {
        hood.getChild("gaze").visible=mirror;
        hood.getChild("hollow").visible=!mirror;
        hood.xRot=mirror?-.018f+.029f*breathe:.09f;
        sleeve.xRot=mirror?-1.34f+.054f*breathe:-.19f;
        reach.xRot=mirror?-.83f-.081f*breathe:-.19f;
        reach.zRot=mirror?.27f:.08f;
        grip.xRot=-sleeve.xRot;
        robe.getChild("cloak").xRot=.18f+.048f*breathe;
        robe.getChild("left_fold").zRot=.128f+.055f*breathe;
        robe.getChild("right_fold").zRot=-.128f+.048f*breathe;
    }

    // This instance belongs only to the finishing animation. Evaluate from rest on every frame.
    void swing(PoseStack pose,MultiBufferSource buffers,float breathe,float draw,float cut,
               float follow,float settle,float pitch,float alpha) {
        dress(true,breathe);
        robe.yRot=-.62f*draw+.67f*cut+.57f*settle;
        hood.yRot=-.78f*robe.yRot;
        hood.xRot+=.16f*cut-.08f*draw-.53f*pitch;
        sleeve.yRot=-.63f*draw+.82f*cut+.88f*settle;
        sleeve.xRot+=-.72f*draw-.03f*cut+.08f*settle-pitch;
        // Rotate the grip around the palm. The item uses this same transform below.
        grip.xRot=-sleeve.xRot-.31f*draw+.41f*follow+.17f*settle-pitch;
        reach.xRot+=-.48f*draw+.58f*cut+.19f*settle;
        reach.yRot=.3f*draw-.85f*cut-.24f*settle;
        reach.zRot+=.34f*cut;
        robe.getChild("cloak").xRot+=.33f*follow;
        robe.getChild("cloak").zRot=.15f*draw-.22f*follow;
        robe.getChild("left_fold").zRot+=.18f*follow;
        robe.getChild("right_fold").zRot+=.14f*draw-.2f*follow;
        pose.scale(1,-1,-1);
        int a=Math.round(255*alpha);
        // This pass tests texture coverage before multiplying by fade, preserving the final 10%.
        var skin=a==255 ? RenderType.entityCutoutNoCull(SKIN) : NeoForgeRenderTypes.getItemLayeredTranslucent(SKIN);
        robe.render(pose,buffers.getBuffer(skin),FULL,NONE,(a<<24)|0xffffff);
        // The vanilla eyes pass adds RGB directly, so reducing just its alpha leaves floating eyes.
        robe.render(pose,buffers.getBuffer(RenderType.eyes(GLOW)),FULL,NONE,0xff000000|a*0x010101);
        // Counter the shoulder turn at the palm so the long blade sweeps out in front.
        weapon(null,pose,buffers,breathe,-1.12f*(robe.yRot+sleeve.yRot),.46f*draw-.39f*follow-.51f*settle,a);
    }

    private static VertexConsumer fadingItem(MultiBufferSource buffers,RenderType type,int alpha) {
        if (type==Sheets.cutoutBlockSheet() || type==Sheets.solidBlockSheet()
                || type==RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS))
            type=NeoForgeRenderTypes.getItemLayeredTranslucent(InventoryMenu.BLOCK_ATLAS);
        return new VertexConsumerWrapper(buffers.getBuffer(type)) {
            @Override public VertexConsumer setColor(int r,int g,int b,int a) {
                return super.setColor(r,g,b,a*alpha/255);
            }
        };
    }

    private void weapon(Shade actor,PoseStack pose,MultiBufferSource buffers,float breathe,float yaw,float roll,int alpha) {
        Minecraft mc=Minecraft.getInstance();
        pose.pushPose();
        sleeve.translateAndRotate(pose);
        grip.translateAndRotate(pose);
        pose.translate(0,2./16,0);
        if (yaw!=0) pose.mulPose(Axis.YP.rotation(yaw));
        pose.mulPose(Axis.ZP.rotation(.151f+.022f*breathe+roll));
        if (EclipseRenderer.mirror(starter,pose,buffers,FULL,alpha,breathe)) {
            pose.popPose();
            return;
        }
        var original=buffers;
        if (alpha<255) buffers=type->fadingItem(original,type,alpha);
        if (!starter.isEmpty()) {
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            mc.getItemRenderer().renderStatic(actor,starter,ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    false,pose,buffers,mc.level,FULL,NONE,actor==null ? 0 : actor.getId());
        } else {
            // Standalone generated model, with the grip on the lower binding (27,25).
            // It is not an ItemStack, a new registry entry or a drop.
            pose.mulPose(Axis.YP.rotation(-.23f+.036f*breathe));
            pose.scale(2,-2,-1);
            pose.translate(-27./32,-7./32,-.5);
            var model=mc.getModelManager().getModel(SCYTHE);
            var buffer=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffer,null,model,1,1,1,
                    FULL,NONE,ModelData.EMPTY,null);
        }
        pose.popPose();
    }
}
