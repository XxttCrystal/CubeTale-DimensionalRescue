package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldCue;
import com.xxttcrystal.cube_tale_dimensional_rescue.spell.ThreefoldRotation;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellMovement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class ThreefoldDash {
    private record Drive(LocalPlayer owner, long castTick, Vec3 direction, Vec3 end) {}
    private static Drive drive;
    private static int ticks;
    private static boolean finished;

    private ThreefoldDash() {}

    public static void start(ThreefoldCue cue) {
        var player = Minecraft.getInstance().player;
        if (player == null || cue.caster() != player.getId()) return;
        drive = new Drive(player, cue.castTick(), cue.end().subtract(cue.origin()).normalize(), cue.end());
        ticks = 0;
        finished = false;
    }

    @SubscribeEvent public static void movement(MovementInputUpdateEvent event) {
        if (drive == null || event.getEntity() != drive.owner() || finished) return;
        var player = drive.owner();
        if (!player.isAlive() || player.isPassenger() || player.isSpectator() || ActionRestrictions.stunned(player)
                || StariverPassives.weapon(player).isEmpty()) { finished = true; return; }
        Vec3 direction = drive.direction();
        double remaining = Math.max(0, drive.end().subtract(player.position()).dot(direction));
        var step = SpellMovement.trace(player, direction, Math.min(ThreefoldRotation.DASH_SPEED, remaining));
        var impulse = step.end().subtract(step.start());
        event.getInput().leftImpulse = event.getInput().forwardImpulse = 0;
        player.setDeltaMovement(impulse.x, player.getDeltaMovement().y, impulse.z);
        finished = ++ticks >= ThreefoldRotation.DASH_TICKS || step.blocked() || remaining <= ThreefoldRotation.DASH_SPEED;
    }

    @SubscribeEvent public static void afterTravel(ClientTickEvent.Post event) {
        if (drive == null) return;
        var player = Minecraft.getInstance().player;
        if (player != drive.owner() || Minecraft.getInstance().level != player.level()) { drive = null; return; }
        if (!finished) return;
        if (ticks > 0) {
            var velocity = player.getDeltaMovement();
            player.setDeltaMovement(velocity.subtract(drive.direction().scale(Math.max(0, velocity.dot(drive.direction())))));
        }
        PacketDistributor.sendToServer(new ThreefoldCue.DashFinished(drive.castTick()));
        drive = null;
    }
}
