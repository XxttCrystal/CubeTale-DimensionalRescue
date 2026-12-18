package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.BlackDragonBoss;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellVolume;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.BladeTrailRenderer;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.RuneScriptRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Sustained client aura for players in the Black Dragon's 龙吟 (Dragon Roar) form. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class DragonRoarFormEffects {
    private static final double RANGE_SQUARED = 48.0 * 48.0;
    private static final double TAU = Math.PI * 2.0;
    private static final SpellVolume AURA_RING = SpellVolume.cylinder(1.15f, 0.2f);

    private DragonRoarFormEffects() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) return;
        long now = level.getGameTime();
        if (now % 3 != 0) return;

        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        for (Player player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isInvisible()
                    || player.distanceToSqr(camera) > RANGE_SQUARED) continue;
            boolean firstPersonSelf = player == mc.player && mc.options.getCameraType().isFirstPerson();
            if (!firstPersonSelf && player.getItemBySlot(EquipmentSlot.CHEST).is(RescueItems.DRAGON_GOD_CHESTPLATE.get())
                    && RescueItems.isRoarActive(player)) {
                cipherParticle(level, player, now);
            }
            if (!BlackDragonBoss.hasRoarAura(player)) continue;
            double angle = (now * 0.35 + player.getId() * 1.1) % TAU;
            double radius = firstPersonSelf ? 0.95 : 0.72;
            double px = player.getX() + Math.cos(angle) * radius;
            double pz = player.getZ() + Math.sin(angle) * radius;
            double py = player.getY() + (firstPersonSelf ? 0.25 : 0.35 + (now % 9) * 0.12);
            level.addParticle(ParticleTypes.DRAGON_BREATH, px, py, pz,
                    -Math.sin(angle) * 0.03, 0.045, Math.cos(angle) * 0.03);
            if (now % 6 == 0) {
                level.addParticle(ParticleTypes.REVERSE_PORTAL,
                        player.getX() - Math.cos(angle) * radius * 0.9,
                        player.getY() + 0.2,
                        player.getZ() - Math.sin(angle) * radius * 0.9,
                        0, 0.08, 0);
            }
        }
    }

    private static void cipherParticle(ClientLevel level, Player player, long tick) {
        double yaw = Math.toRadians(player.yBodyRot);
        double angle = Math.toRadians(DragonCipherWheel.degrees(tick, 0)) + (tick / 3 % 4) * TAU / 4;
        double across = Math.cos(angle), up = Math.sin(angle);
        double scale = player.getScale();
        double back = DragonCipherWheel.DEPTH * scale;
        double rightX = Math.cos(yaw), rightZ = Math.sin(yaw);
        double height = (player.isCrouching() ? 0.65 : 1.25) * scale;
        level.addParticle(ParticleTypes.ENCHANT,
                player.getX() + rightZ * back + rightX * across * .84 * scale,
                player.getY() + height + up * .84 * scale,
                player.getZ() - rightX * back + rightZ * across * .84 * scale,
                rightX * across * .34 * scale, up * .34 * scale, rightZ * across * .34 * scale);
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        float ticks = level.getGameTime() + partial;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        boolean drewBlades = false;

        for (Player player : level.players()) {
            if (!isVisibleAura(player, camera)) continue;
            if (!event.getFrustum().isVisible(player.getBoundingBox().inflate(1.6))) continue;

            boolean firstPersonSelf = player == mc.player && mc.options.getCameraType().isFirstPerson();
            Vec3 pos = new Vec3(
                    Mth.lerp(partial, player.xo, player.getX()),
                    Mth.lerp(partial, player.yo, player.getY()),
                    Mth.lerp(partial, player.zo, player.getZ()));

            // 1. Twin dark-violet dragon aura ribbons spiraling around the player.
            if (BladeTrailRenderer.ready() && !firstPersonSelf) {
                VertexConsumer blades = buffers.getBuffer(BladeTrailRenderer.renderType());
                drawAuraRibbons(blades, pose.last().pose(), camera, pos, player, ticks);
                drewBlades = true;
            }

            // 2. Subtle pulsing arcane rune circle under the Black Dragon's feet.
            float pulse = 0.72f + 0.28f * Mth.sin(ticks * 0.14f);
            int alpha = Math.round((firstPersonSelf ? 95 : 155) * pulse);
            pose.pushPose();
            pose.translate(pos.x - camera.x, pos.y - camera.y + 0.07, pos.z - camera.z);
            RuneScriptRenderer.drawBoundary(pose, buffers, mc.font, AURA_RING, player.getId() * 17 + 5,
                    ticks, ticks * 0.14, 0.022f, (alpha << 24) | 0xD382FF);
            pose.popPose();
        }

        if (drewBlades) buffers.endBatch(BladeTrailRenderer.renderType());
        buffers.endBatch();
    }

    private static void drawAuraRibbons(VertexConsumer consumer, Matrix4f matrix, Vec3 camera,
                                        Vec3 pos, Player player, float ticks) {
        final int samples = 10;
        double height = Math.max(1.2, player.getBbHeight());
        double baseRadius = Math.max(0.62, player.getBbWidth() * 0.95);
        for (int r = 0; r < 2; r++) {
            double dir = (r == 0) ? 1.0 : -1.0;
            double headTheta = ticks * 0.16 * dir + r * Math.PI + (player.getId() & 0xF) * 0.4;
            List<BladeTrailRenderer.Section> sections = new ArrayList<>(samples);
            for (int s = 0; s < samples; s++) {
                float secAge = s / (float) (samples - 1);
                double theta = headTheta - secAge * 2.4 * dir;
                double wave = Math.sin(ticks * 0.11 + r * 2.1 - secAge * 3.0);
                double rad = baseRadius + 0.14 * wave;
                double y = height * (0.20 + 0.65 * (1.0 - secAge)) + 0.16 * Math.sin(theta * 2.0 + ticks * 0.08);

                Vec3 radial = new Vec3(Math.cos(theta), 0, Math.sin(theta));
                Vec3 center = pos.add(radial.scale(rad)).add(0, y, 0).subtract(camera);
                Vec3 widthDir = new Vec3(0, 1, 0).add(radial.scale(0.25)).normalize();
                double width = 0.18 * (1.0 - 0.35 * secAge);
                sections.add(new BladeTrailRenderer.Section(
                        center.subtract(widthDir.scale(width * 0.5)),
                        center.add(widthDir.scale(width * 0.5)),
                        secAge));
            }
            BladeTrailRenderer.draw(consumer, matrix, sections, 0x9056149E, 0xDCE5A6FF, 0.82f);
        }
    }

    private static boolean isVisibleAura(Player player, Vec3 camera) {
        return player.isAlive() && !player.isSpectator() && !player.isInvisible()
                && BlackDragonBoss.hasRoarAura(player)
                && player.position().distanceToSqr(camera) <= RANGE_SQUARED;
    }
}
