package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.blaze3d.vertex.*;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.*;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;

/** Measure vertices actually emitted through the real first and third person render paths. */
final class GhostRenderChecks {
    private boolean remote,local,reverse,restored,body;

    void observe(Minecraft mc,int tick,BiConsumer<Boolean,String> check) {
        if (tick>=1108 && tick<1121 && !remote) {
            for (var p:mc.level.players()) if (p!=mc.player && p.getGameProfile().getName().equals("FunWitness")) {
                hands(mc,p,false,"observer",check);
                remote=true;
            }
        }
        if (tick>=1223 && tick<1229 && !local) {
            hands(mc,mc.player,true,"first person",check);
            hands(mc,mc.player,false,"self third person",check);
            local=true;
        }
        if (tick>=1257 && tick<1264 && !reverse) {
            hands(mc,mc.player,true,"offhand scythe",check);
            reverse=true;
        }
        if (tick>=1290 && tick<1297 && !restored) {
            MultiBufferSource source=type -> new Count();
            restored=GhostHands.wrap(source,mc.player)==source;
        }
        if (tick>=1200 && !body) {
            for (boolean slim:new boolean[]{false,true}) geometry(mc,slim,check);
            body=true;
        }
    }

    void verify(BiConsumer<Boolean,String> check) {
        check.accept(remote && local && reverse && restored && body,
                "remote, local, offhand, normal restoration and both body widths sampled");
    }

    private void geometry(Minecraft mc,boolean slim,BiConsumer<Boolean,String> check) {
        var mesh=mc.getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER);
        var model=new PlayerModel<AbstractClientPlayer>(mesh,slim);
        var pose=new PoseStack();
        var sink=new Count();
        var ghost=GhostBody.mask(model,sink);
        for (var leg:java.util.List.of(model.leftLeg,model.rightLeg,model.leftPants,model.rightPants))
            leg.render(pose,ghost,0,0);
        check.accept(sink.count==0,"no legs or outer trousers, slim="+slim);
        model.body.render(pose,ghost,0,0,0x8081cbc9);
        check.accept(sink.count>24 && sink.min<128 && sink.max==128,"torso has cut faces and fading edge, slim="+slim);
        var sleeve=new Count();
        model.leftSleeve.render(pose,GhostBody.mask(model,sleeve),0,0,0x8081cbc9);
        check.accept(sleeve.count>24 && sleeve.min<128 && sleeve.max==128,"sleeves fray towards wrists, slim="+slim);
        var normal=new Count();
        model.rightLeg.render(pose,normal,0,0);
        check.accept(normal.count==24 && normal.min==255,"same renderer keeps ordinary legs, slim="+slim);
    }

    private static void hands(Minecraft mc,AbstractClientPlayer p,boolean first,String label,BiConsumer<Boolean,String> check) {
        try (var storage=new ByteBufferBuilder(128)) {
            var samples=new Samples(storage);
            if (first) mc.gameRenderer.itemInHandRenderer.renderHandsWithItems(.5f,new PoseStack(),samples,mc.player,0xf000f0);
            else {
                var renderer=(PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(p);
                new ItemInHandLayer<>(renderer,mc.gameRenderer.itemInHandRenderer)
                        .render(new PoseStack(),samples,0xf000f0,p,0,0,.5f,0,0,0);
            }
            int alpha=ReaperRenderer.apparitionTint(p)>>>24;
            check.accept(alpha>0 && alpha<255 && samples.scythe.matches(alpha),label+" Eclipse vertices "+samples.scythe+" target "+alpha);
            check.accept(samples.ordinary.matches(alpha),label+" vanilla item vertices "+samples.ordinary+" target "+alpha);
        }
    }

    private static final class Samples extends MultiBufferSource.BufferSource {
        final Count scythe=new Count(),ordinary=new Count(),other=new Count();
        Samples(ByteBufferBuilder bytes) { super(bytes,new LinkedHashMap<>()); }

        @Override public VertexConsumer getBuffer(RenderType type) {
            if (type==RenderType.entityTranslucent(DimensionalRescue.id("textures/eclipse/scythe.png"))) return scythe;
            if (type==RenderType.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS)) return ordinary;
            return other;
        }
    }

    private static final class Count implements VertexConsumer {
        int count, min=255, max;
        boolean matches(int value) { return count>0 && min==value && max==value; }
        @Override public String toString() { return count+" alpha "+min+".."+max; }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {
            count++;
            min=Math.min(a,min);
            max=Math.max(a,max);
            return this;
        }
        @Override public VertexConsumer addVertex(float x,float y,float z) { return this; }
        @Override public VertexConsumer setUv(float u,float v) { return this; }
        @Override public VertexConsumer setUv1(int u,int v) { return this; }
        @Override public VertexConsumer setUv2(int u,int v) { return this; }
        @Override public VertexConsumer setNormal(float x,float y,float z) { return this; }
    }
}
