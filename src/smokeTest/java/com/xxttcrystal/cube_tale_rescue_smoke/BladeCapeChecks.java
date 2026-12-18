package com.xxttcrystal.cube_tale_rescue_smoke;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.BladeScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.util.function.Supplier;

final class BladeCapeChecks {
    private int samples, running, airborne;
    private PlayerInfo info;
    private Object original;

    // The offline test profile normally has no cape. Give only this player
    // a contrasting vanilla swatch for the last cast in the disposable level.
    void attach(Minecraft mc) throws ReflectiveOperationException {
        if(info!=null)return;
        info=mc.getConnection().getPlayerInfo(mc.player.getUUID());
        var skin=info.getSkin();
        var field=PlayerInfo.class.getDeclaredField("skinLookup");
        field.setAccessible(true);
        original=field.get(info);
        var red=ResourceLocation.withDefaultNamespace("textures/block/red_wool.png");
        field.set(info,(Supplier<PlayerSkin>)()->new PlayerSkin(skin.texture(),skin.textureUrl(),
                red,skin.elytraTexture(),skin.model(),skin.secure()));
    }

    void restore() throws ReflectiveOperationException {
        var field=PlayerInfo.class.getDeclaredField("skinLookup");
        field.setAccessible(true);
        field.set(info,original);
    }

    private static void forward(ModelPart part) {
        var pose=new PoseStack();
        part.translateAndRotate(pose);
        var front=pose.last().pose().transformDirection(new Vector3f(0,0,-1));
        if(Math.abs(front.x)>.001f || front.z>-.8f)throw new AssertionError("Dance turns away "+front);
    }

    void sample(AbstractClientPlayer player, PlayerRenderer renderer) {
        if(!BladeScene.dancing(player,0))return;
        var model=renderer.getModel();
        BladeScene.pose(model,player,0);
        forward(model.head);
        forward(model.body);
        var expected=new PoseStack();
        model.body.translateAndRotate(expected);
        var pivot=expected.last().pose().transformPosition(new Vector3f(0,0,.125f));
        var pose=new PoseStack();
        // Observe the real CapeLayer transform after its vanilla rotations.
        // Use a private buffer so this probe never draws on the screen.
        int before=samples;
        try(var memory=new ByteBufferBuilder(4096)){
            var scratch=MultiBufferSource.immediate(memory);
            new CapeLayer(renderer).render(pose,type->{
                var actual=pose.last().pose().getTranslation(new Vector3f());
                if(actual.distance(pivot)>1e-4f)throw new AssertionError("Detached cape "+actual+" expected "+pivot);
                samples++;
                if(player.getPosition(0).distanceTo(player.position())>.08)running++;
                if(model.body.y < -1)airborne++;
                return scratch.getBuffer(type);
            },0,player,0,0,0,player.tickCount,0,0);
        }
        if(!pose.clear() || samples==before)throw new AssertionError("Cape layer did not draw or balance its stack");
    }

    String summary(){
        if(samples<100 || running<15 || airborne<3)throw new AssertionError("Insufficient cape samples "+samples+"/"+running+"/"+airborne);
        return "forward head and torso, attached cape "+samples+" samples, "+running+" moving, "+airborne+" raised";
    }
}
