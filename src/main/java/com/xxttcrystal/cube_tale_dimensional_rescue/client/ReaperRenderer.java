package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;

@EventBusSubscriber(modid=DimensionalRescue.MOD_ID, value=Dist.CLIENT)
public final class ReaperRenderer extends EntityRenderer<Shade> {
    private static final ResourceLocation MANA = ResourceLocation.fromNamespaceAndPath("cube_tale_magic_lib","mana_bar");
    private static final ResourceLocation CREST = DimensionalRescue.id("textures/gui/fun10156.png");
    private final ReaperModel model = new ReaperModel();

    @SubscribeEvent public static void model(ModelEvent.RegisterAdditional event) {
        event.register(ReaperModel.SCYTHE);
    }

    @SubscribeEvent public static void setup(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Shade.TYPE.get(),ReaperRenderer::new);
        e.registerEntityRenderer(ScytheWave.TYPE.get(),WaveRenderer::new);
    }
    private static final class WaveRenderer extends EntityRenderer<ScytheWave> {
        WaveRenderer(EntityRendererProvider.Context context) { super(context); }
        @Override public ResourceLocation getTextureLocation(ScytheWave wave) { return CREST; }
        @Override public void render(ScytheWave wave,float yaw,float partial,PoseStack poses,MultiBufferSource buffer,int light) {
            ScytheWaveMesh.render(wave,partial,poses,buffer);
        }
    }
    private ReaperRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(Shade shade) { return ReaperModel.SKIN; }

    @Override public void render(Shade actor,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (actor.kind()==Shade.MIRROR && ReaperScene.finishing(actor.getId())) return;
        if (actor.getBoundingBox().inflate(.14).contains(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())) return;
        pose.pushPose();
        boolean soul=actor.kind()==Shade.SOUL, mirror=actor.kind()==Shade.MIRROR;
        double time=(actor.tickCount+partial)*.095;
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        if (soul || mirror) pose.translate(0,.085+Math.sin(time)*.055,0);
        model.draw(actor,time,pose,buffers);
        pose.popPose();
        super.render(actor,yaw,partial,pose,buffers,light);
    }

    @SubscribeEvent public static void meter(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(MANA)) return;
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p==null || !Fun10156.owner(p) || mc.options.hideGui || p.isSpectator() || !p.isAlive() || mc.getCameraEntity()!=p) return;
        var g = event.getGuiGraphics();
        int x=g.guiWidth()-39, y=(g.guiHeight()-82)/2;
        boolean ghost=Fun10156.ghost(p);
        int n=ghost ? (Fun10156.energy(p)+19)/20 : Fun10156.spirit(p);
        int fill= Math.round(n*.76f), color=ghost ? 0xffcdaaff : 0xff65ecc7;
        if (ghost && mc.options.getCameraType().isFirstPerson()) {
            // Parallel, translucent wisps stay on the extreme edges of the view, leaving the aim clear.
            double phase=(p.tickCount+event.getPartialTick().getGameTimeDeltaPartialTick(false))*.076;
            int width=Math.clamp(g.guiWidth()/38,7,16);
            for (int sign=-1;sign<=1;sign+=2) {
                int edge=sign<0?0:g.guiWidth()-1;
                for (int i=0;i<width;i++) {
                    int u=edge-sign*i;
                    int opacity=(int)(64*Math.pow(1-i/(double)width,2));
                    g.fillGradient(u,0,u+1,g.guiHeight(),opacity<<24|0x6743b8,opacity<<24|0x3bf8cf);
                }
                for (int i=0;i<5;i++) {
                    double t=(phase*.13+.2*i+(sign+1)*.053)%1;
                    int u=edge-sign*(int)(width*(.32+.26*Math.sin(phase+2*i)));
                    int v=(int)((1-t)*g.guiHeight());
                    int alpha=(int)(154*Math.sin(t*Math.PI));
                    g.fillGradient(u,v,u+1,v+15,alpha<<24|0xa995ff,0x00417796);
                    g.fill(u-1,v+1,u+2,v+2,alpha<<24|0x79f4ef);
                }
            }
        }
        g.fill(x,y,x+12,y+82,0xff181528);
        g.fill(x+1,y+1,x+11,y+81,0xff88749c);
        g.fill(x+2,y+2,x+10,y+80,0xff28203e);
        if (fill>0) {
            g.fill(x+3,y+79-fill,x+9,y+79,ghost ? 0xff6734ae : 0xff15746e);
            g.fill(x+4,y+79-fill,x+8,y+79,color);
            g.fill(x+3,y+79-fill,x+9,y+80-fill,0xffedffff);
        }
        for (int i : new int[]{10,25,30,50,75}) g.fill(x+1,y+78-Math.round(.76f*i),x+4,y+79-Math.round(.76f*i),0xffe6c184);
        g.drawCenteredString(mc.font,Component.translatable(ghost?"fun.energy":"fun.spirit"),x+6,y-12,color);
        g.drawCenteredString(mc.font,Integer.toString(n),x+6,y+85,color);
        double echo=DeathKnell.echo(p);
        if (echo>=0) {
            var label=Component.translatable("fun.knell.echo",Math.round(echo*10)/10d);
            g.drawString(mc.font,label,g.guiWidth()-mc.font.width(label)-4,y-26,0xffd1baff);
        }
        if (Fun10156.reprieve(p)>0)
            g.drawCenteredString(mc.font,((Fun10156.reprieve(p)+19)/20)+"s",x+6,y+96,0xffebae7c);
    }
}
