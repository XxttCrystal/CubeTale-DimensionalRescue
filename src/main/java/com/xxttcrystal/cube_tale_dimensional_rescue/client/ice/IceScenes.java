package com.xxttcrystal.cube_tale_dimensional_rescue.client.ice;

import com.mojang.math.Axis;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.IceEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.FrostChain;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.FrostGuard;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.DeathPresentation;
import com.xxttcrystal.cube_tale_magic_lib.client.effect.EntityAshRenderer;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceFx;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceStatue;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellTarget;
import com.xxttcrystal.cube_tale_magic_lib.spell.ActiveSpellSlots;
import static com.xxttcrystal.cube_tale_dimensional_rescue.client.ice.IceMesh.*;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.particle.TotemParticle;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Client-side interpolation only. A scene never sends commands or applies an effect. */
@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class IceScenes {
    private record Scene(IceFx fx, long start, int life) {
        boolean chant() {
            return switch (fx.kind()) { case SEAL, CARVE, OATH -> true; default -> false; };
        }

        boolean animates() {
            return chant() || switch (fx.kind()) {
                case LINK, HOOK, SLASH, SUMMON, LINE, PACT -> true;
                default -> false;
            };
        }
    }

    private static final List<Scene> SCENES = new ArrayList<>();
    private static ClientLevel level;
    private static Entity selected;

    private IceScenes() {}

    @EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Particles {
        @SubscribeEvent static void register(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(IceFx.TOTEM_GLITTER.get(), sprites -> {
                var vanilla = new TotemParticle.Provider(sprites);
                return (type, world, x, y, z, vx, vy, vz) -> {
                    var particle = vanilla.createParticle(type, world, x, y, z, vx, vy, vz);
                    if (world.random.nextBoolean()) particle.setColor(.14f, .49f, 1f);
                    else particle.setColor(.54f, .90f, 1f);
                    return particle;
                };
            });
        }
    }

    static {
        DeathPresentation.register(entity -> entity instanceof FrostGuard guard && guard.isDeadOrDying());
    }

    @SubscribeEvent
    public static void guardDeath(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (event.getEntity() instanceof FrostGuard guard && guard.level().isClientSide && guard.deathTime == 1)
            EntityAshRenderer.dissolveInSnow(guard);
    }

    private static void world(ClientLevel current) {
        if (level == current) return;
        SCENES.clear();
        FrostWeather.clear();
        selected = null;
        level = current;
    }

    public static void add(IceFx fx) {
        world(Minecraft.getInstance().level);
        if (level == null) return;
        if (fx.kind() == IceFx.Kind.TRIGGER) {
            var mc = Minecraft.getInstance();
            var actor = level.getEntity(fx.actor());
            if (actor == null) return;
            mc.particleEngine.createTrackingEmitter(actor, IceFx.TOTEM_GLITTER.get(), 30);
            level.playLocalSound(actor.getX(), actor.getY(), actor.getZ(), SoundEvents.TOTEM_USE,
                    actor.getSoundSource(), 1, 1, false);
            if (actor == mc.player) mc.gameRenderer.displayItemActivation(RescueItems.FROST_TOTEM.toStack());
            return;
        }
        if (fx.kind() == IceFx.Kind.CANCEL || fx.kind() == IceFx.Kind.PACT || fx.kind() == IceFx.Kind.TOTEM)
            SCENES.removeIf(s -> s.fx.actor() == fx.actor() && s.chant());
        if (fx.kind() == IceFx.Kind.CANCEL) return;
        if (fx.kind() == IceFx.Kind.PACT) {
            FrostWeather.begin(level);
            if (fx.from().distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 96 * 96)
                return;
        }
        int life = switch (fx.kind()) {
            case SEAL, CARVE, OATH -> Math.max(1, Math.round(fx.scale()));
            case SLASH -> FrostCut.SCENE_TICKS;
            case SHIELD, BITE, IMPACT, SUMMON -> 12;
            case LINK, HOOK -> 15;
            case LINE -> 12;
            case RUSH -> 25;
            case REVIVE, PACT -> 30;
            default -> 17;
        };
        if (SCENES.size() == 96) SCENES.removeFirst();
        SCENES.add(new Scene(fx, level.getGameTime(), life));
    }

    public static boolean marked(Entity entity) { return selected != null && selected == entity; }

    // Keep the original body visible on clients that are not tracking the statue.
    @SubscribeEvent
    public static void sealed(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        if (level == null || player.level() != level || player.isAlive() && player.deathTime == 0) return;
        for (var entity : level.entitiesForRendering()) {
            if (entity instanceof IceStatue statue && !statue.isRemoved() && player.getUUID().equals(statue.soul())) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void update(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        world(minecraft.level);
        selected = null;
        var player = minecraft.player;
        if (level == null || player == null) return;
        long tick = level.getGameTime();
        SCENES.removeIf(s -> tick < s.start || tick - s.start >= s.life);
        if (!minecraft.isPaused() && (!SCENES.isEmpty() || FrostWeather.active(level))) {
            var snow = new IceParticles(level, minecraft);
            if (FrostWeather.active(level)) snow.storm(FrostWeather.power(level, 0));
            for (var scene : SCENES) {
                int age = (int) (tick - scene.start);
                snow.emit(scene.fx, age, (double) age / scene.life);
            }
        }
        if (player.isShiftKeyDown() || !player.isAlive() || player.isSpectator() || !IceSkills.owner(player)
                || ActionRestrictions.stunned(player)) return;
        var entry = ActiveSpellSlots.entry(player, ActiveSpellSlots.selected(player)).orElse(null);
        if (entry != null && entry.spell().equals(IceSkills.CHAIN.getId())
                && FrostChain.select(player) instanceof SpellTarget.EntityTarget target)
            selected = target.resolve(level);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || level == null || Minecraft.getInstance().level != level) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        long tick = level.getGameTime();
        double time = tick % 24000 + partial;
        if (FrostWeather.active(level)) FrostWeather.draw(level, event, buffers, partial);
        for (var scene : SCENES) {
            if (scene.fx.kind() == IceFx.Kind.CARVE)
                renderTotem(scene, tick - scene.start + partial, partial, event, buffers);
        }
        var m = new IceMesh(buffers.getBuffer(MIST), event.getPoseStack().last().pose(), camera);
        if (selected != null && selected.isAlive())
            IcePatterns.mark(m, selected.getPosition(partial), selected.getBbHeight(), time);
        for (var player : level.players()) {
            if (player == event.getCamera().getEntity() && !event.getCamera().isDetached()
                    || player.isInvisible() || player.distanceToSqr(camera) > 48 * 48) continue;
            int layers = IceEffects.visibleShields(player);
            if (layers > 0) IcePatterns.satellites(m, player.getPosition(partial), layers, time);
            boolean edge = IceEffects.visibleBoon(player, true);
            if (edge || IceEffects.visibleBoon(player, false))
                IcePatterns.crown(m, player.getPosition(partial).add(0, player.getBbHeight() + .24, 0),
                        .246, time * .042, edge, .85);
        }
        for (Scene scene : SCENES) {
            double t = tick - scene.start + partial;
            if (t < 0 || t >= scene.life) continue;
            var fx = scene.fx;
            var actor = level.getEntity(fx.actor());
            var target = level.getEntity(fx.target());
            Vec3 at = actor == null ? fx.from() : actor.getPosition(partial);
            if (at.distanceToSqr(camera) > 110 * 110) continue;
            Vec3 to = target == null ? fx.to() : target.getPosition(partial);
            IcePatterns.draw(m, fx, actor, at, to, t, t / scene.life);
        }
        buffers.endBatch(MIST);
        if ((!SCENES.isEmpty() || FrostWeather.active(level)) && FrostPrism.ready()) {
            var prism = new FrostPrism(event, buffers, time);
            if (FrostWeather.active(level)) prism.gusts(FrostWeather.age(level,partial), FrostWeather.power(level,partial));
            for (Scene scene : SCENES) {
                double t = tick - scene.start + partial;
                if (t < 0 || t >= scene.life) continue;
                var fx = scene.fx;
                var actor = level.getEntity(fx.actor());
                var target = level.getEntity(fx.target());
                prism.draw(fx, actor, actor == null ? fx.from() : actor.getPosition(partial),
                        target == null ? fx.to() : target.getPosition(partial), t, t / scene.life);
            }
            prism.finish(buffers);
        }
    }

    private static void renderTotem(Scene scene, double t, float partial, RenderLevelStageEvent event,
                                    MultiBufferSource.BufferSource buffers) {
        var actor = level.getEntity(scene.fx.actor());
        if (actor == null || t < 0 || t >= scene.life) return;
        double q = t / scene.life;
        boolean near = event.getCamera().getEntity() == actor && !event.getCamera().isDetached();
        Vec3 spot = actor.getPosition(partial).add(radial(-Math.toRadians(actor.getYRot())).scale(.96))
                .add(0, near ? 1.25 : 1.09, 0);
        var pos = spot.subtract(event.getCamera().getPosition());
        if (pos.lengthSqr() > 48 * 48 || pos.lengthSqr() < .45) return;
        float size = (float)((near ? .42 : .69) * ease(q*1.82));
        if (size < .02f) return;
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(pos.x,pos.y,pos.z);
        stack.mulPose(event.getCamera().rotation());
        stack.mulPose(Axis.YP.rotationDegrees(180 + (float)(360*ease(q*1.57))));
        stack.scale(size,size,size);
        Minecraft.getInstance().getItemRenderer().renderStatic(RescueItems.FROST_TOTEM.toStack(),
                ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, stack, buffers,
                level, actor.getId());
        stack.popPose();
    }

    @Nullable private static Scene action(LivingEntity entity) {
        if (!(entity instanceof Player) || level == null || entity.level() != level) return null;
        for (int i = SCENES.size() - 1; i >= 0; i--) {
            var s = SCENES.get(i);
            int poseTicks = s.fx.kind() == IceFx.Kind.SLASH ? FrostCut.POSE_TICKS : s.life;
            if (s.fx.actor() == entity.getId() && s.animates() && level.getGameTime() - s.start < poseTicks)
                return s;
        }
        return null;
    }

    public static boolean posing(LivingEntity entity) { return action(entity) != null; }

    static double slashTime(LivingEntity holder, boolean left, float partial) {
        if (holder == null || left != (holder.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT)) return -1;
        var s = action(holder);
        return s != null && s.fx.kind() == IceFx.Kind.SLASH ? level.getGameTime() - s.start + partial : -1;
    }

    public static void pose(HumanoidModel<?> model, LivingEntity entity, float partial) {
        var s = action(entity);
        if (s == null) return;
        double t = level.getGameTime() - s.start + partial;
        double q = Math.clamp(t / s.life, 0, 1);
        double strength = ease((t + 1) / 3) * (s.chant() ? 1 : 1 - ease((q - .64) / .36));
        double right = -.8, left = -.8, spread = .3, turn = 0;
        switch (s.fx.kind()) {
            case LINK, HOOK -> {
                double pull = ease((t - 3) / 5);
                boolean link = s.fx.kind() == IceFx.Kind.LINK;
                left = -1.73 + .99 * pull;
                right = -.4 - (link ? 1.01 : .49) * pull;
                spread = .24 * (1 - pull);
                turn = .43 - .75 * pull;
            }
            case SLASH -> {
                FrostCut.pose(model,entity,t);
                return;
            }
            case SUMMON, LINE -> {
                double point = ease((t - 2) / 4);
                right = -.4 - 1.29 * point;
                left = -1.12 + point;
                turn = .39 * point;
            }
            case SEAL, CARVE -> {
                right = left = -1.1 - .71 * Math.sin(q * Math.PI);
                spread = (s.fx.kind() == IceFx.Kind.CARVE ? .36 : .91) * Math.sin(q * Math.PI) - .22;
            }
            case OATH -> {
                right = -2.52 + .96 * ease(t / 10);
                left = -1.6 * ease(t / 8);
                spread = 1.15 * Math.sin(q * Math.PI);
            }
            case PACT -> {
                right = left = -1.37;
                spread = .34;
                strength = 1 - ease(t / 8);
            }
            default -> {}
        }
        model.rightArm.xRot += (float) ((right - model.rightArm.xRot) * strength);
        model.leftArm.xRot += (float) ((left - model.leftArm.xRot) * strength);
        model.rightArm.zRot += (float) (spread * strength);
        model.leftArm.zRot -= (float) (spread * strength);
        model.body.yRot += (float) (turn * strength);
        model.rightArm.yRot += (float) (turn * strength);
        model.leftArm.yRot += (float) (turn * strength);
    }
}
