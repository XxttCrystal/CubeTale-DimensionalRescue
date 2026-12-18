package com.xxttcrystal.cube_tale_dimensional_rescue.mixin.veil;

import com.xxttcrystal.cube_tale_dimensional_rescue.white.VeilParticles;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhitePassives;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Queue;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.particles.ParticleGroup;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
abstract class VeilParticleMixin {
    // Keep ownership through a mid-flight roll, veil or team switch without extending particle life.
    @Unique private final Map<Particle,Player> rescue$owners=new WeakHashMap<>();

    @Inject(method="add",at=@At("HEAD"),cancellable=true)
    private void rescue$spawn(Particle particle, CallbackInfo ci) {
        Player p=VeilParticles.source();
        if(p==null)return;
        if(WhitePassives.hidden(Minecraft.getInstance().player,p))ci.cancel();
        else rescue$owners.put(particle,p);
    }

    @Shadow @Final private Map<ParticleRenderType,Queue<Particle>> particles;
    @Shadow private void updateCount(ParticleGroup group,int delta) { throw new AssertionError(); }

    // After the pending queue has been drained, retire particles which were already
    // alive when the player vanished or the viewer lost friendly visibility.
    @Inject(method="tick",at=@At("TAIL"))
    private void rescue$retire(CallbackInfo ci) {
        if(rescue$owners.isEmpty())return;
        var viewer=Minecraft.getInstance().player;
        var it=rescue$owners.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();
            var particle=entry.getKey();
            Player p=entry.getValue();
            if(particle.isAlive()) {
                if(!p.isRemoved() && !WhitePassives.hidden(viewer,p))continue;
                particle.remove();
                var queue=particles.get(particle.getRenderType());
                if(queue!=null && queue.remove(particle))
                    particle.getParticleGroup().ifPresent(group->updateCount(group,-1));
            }
            it.remove();
        }
    }

    @Inject(method="clearParticles",at=@At("HEAD"))
    private void rescue$clear(CallbackInfo ci) { rescue$owners.clear(); }
}
