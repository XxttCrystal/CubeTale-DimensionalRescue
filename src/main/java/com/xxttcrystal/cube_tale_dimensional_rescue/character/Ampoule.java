package com.xxttcrystal.cube_tale_dimensional_rescue.character;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.bingtang.AmpouleEffects;
import com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceCombat;
import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.medical.MedicalFx;
import com.xxttcrystal.cube_tale_dimensional_rescue.medical.Medicine;
import com.xxttcrystal.cube_tale_magic_lib.api.damage.ClassifiedDamageSource;
import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import com.xxttcrystal.cube_tale_magic_lib.api.player.PlayerGameplayPayloadEvent;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellDamage;
import com.xxttcrystal.cube_tale_magic_lib.api.vitality.Vitality;
import com.xxttcrystal.cube_tale_magic_lib.combat.CombatRollProtection;
import com.xxttcrystal.cube_tale_magic_lib.registry.ModAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class Ampoule {
    private Ampoule() {}
    private static final String OWNER = DimensionalRescue.id("starter_owner").toString();
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(
            NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<Boolean>> ISSUED = TYPES.register("medical_loadout_issued",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL, Boolean::booleanValue).copyOnDeath().build());
    private static final Supplier<AttachmentType<Long>> READY = TYPES.register("ampoule_ready",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath().build());
    private static final Supplier<AttachmentType<List<ItemStack>>> SAVED = TYPES.register("medical_weapons",
            () -> AttachmentType.builder(() -> List.<ItemStack>of()).serialize(ItemStack.CODEC.listOf(), l -> !l.isEmpty())
                    .copyOnDeath().build());

    public enum Trigger implements CustomPacketPayload {
        FIRE;
        static final Type<Trigger> TYPE = new Type<>(DimensionalRescue.id("ampoule_fire"));
        @Override public Type<Trigger> type() { return TYPE; }
    }

    public enum Hit { MISS, WALL, ENEMY, ALLY }
    public record Shot(int shooter, Vec3 start, Vec3 end, Hit hit, boolean overdrive, long readyTick) implements CustomPacketPayload {
        static final Type<Shot> TYPE = new Type<>(DimensionalRescue.id("ampoule_shot"));
        static final StreamCodec<FriendlyByteBuf, Shot> CODEC = StreamCodec.of((b,s) -> {
            b.writeVarInt(s.shooter);
            b.writeVec3(s.start);
            b.writeVec3(s.end);
            b.writeEnum(s.hit);
            b.writeBoolean(s.overdrive);
            b.writeVarLong(s.readyTick);
        }, b -> new Shot(b.readVarInt(),b.readVec3(),b.readVec3(),b.readEnum(Hit.class),b.readBoolean(),b.readVarLong()));
        @Override public Type<Shot> type() { return TYPE; }
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> {
            var channel = e.registrar("1");
            channel.playToServer(Trigger.TYPE, StreamCodec.unit(Trigger.FIRE), (msg, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player && PlayerGameplayPayloadEvent.allows(player, msg)) fire(player);
            }));
            channel.playToClient(Shot.TYPE, Shot.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> AmpouleEffects.receive(msg)));
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.swinging && p.swingTime == 1
                    && p.swingingArm == net.minecraft.world.InteractionHand.MAIN_HAND
                    && p.getMainHandItem().is(RescueItems.ABYSSAL_CIRCULAR_SAW.get())) {
                p.serverLevel().playSound(null, p, MedicalFx.SAW.get(), SoundSource.PLAYERS, .65f, 1f);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingEquipmentChangeEvent e) -> {
            if (e.getSlot() == EquipmentSlot.MAINHAND && e.getEntity() instanceof ServerPlayer p
                    && p.isAlive() && !p.isSpectator() && p.tickCount > 1
                    && e.getTo().is(RescueItems.ABYSSAL_CIRCULAR_SAW)
                    && !e.getFrom().is(RescueItems.ABYSSAL_CIRCULAR_SAW)) {
                p.serverLevel().playSound(null, p, MedicalFx.WEAPON_DRAW.get(), SoundSource.PLAYERS, .68f, 1f);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
            if (gun(e.getEntity().getMainHandItem())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDropsEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            // Vanilla has already omitted vanishing equipment and keepInventory items.
            var saved = new ArrayList<ItemStack>();
            e.getDrops().removeIf(drop -> {
                var stack = drop.getItem();
                if (!weapon(stack)) return false;
                var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                if (!data.hasUUID(OWNER) || !p.getUUID().equals(data.getUUID(OWNER))) return false;
                saved.add(stack.copy());
                return true;
            });
            if (!saved.isEmpty()) p.setData(SAVED, List.copyOf(saved));
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.hasData(SAVED))
                CharacterSelection.grantStacks(p, p.removeData(SAVED));
        });
    }

    public static boolean gun(ItemStack stack) { return stack.is(RescueItems.HORMONE_INJECTOR.get()); }
    public static boolean weapon(ItemStack stack) { return gun(stack) || stack.is(RescueItems.ABYSSAL_CIRCULAR_SAW.get()); }

    /** Upgrade characters that were selected before either weapon was registered, once. */
    static void migrate(ServerPlayer player) {
        if (!player.getData(ISSUED)) issueMissing(player);
    }

    /** Shared by first selection and a future explicit replacement request. */
    public static void issueMissing(ServerPlayer player) {
        if (!Characters.selectedId(player).filter(Characters.BINGTANG::equals).isPresent()) return;
        var missing = Characters.REGISTRY.get(Characters.BINGTANG).startingItems().stream()
                .filter(s -> !player.getInventory().contains(existing -> existing.is(s.getItem())))
                .filter(s -> !player.hasData(SAVED) || player.getData(SAVED).stream().noneMatch(v -> v.is(s.getItem()))).toList();
        for (var item : missing)
            CustomData.update(DataComponents.CUSTOM_DATA, item, tag -> tag.putUUID(OWNER, player.getUUID()));
        CharacterSelection.grantStacks(player, missing);
        player.setData(ISSUED, true);
    }

    public static void refresh(ServerPlayer player) { player.removeData(READY); }

    public static Shot fire(ServerPlayer p) {
        var level = p.serverLevel();
        long now = level.getGameTime();
        if (!gun(p.getMainHandItem()) || !p.isAlive() || p.isSpectator() || p.isUsingItem()
                || CharacterSelection.locked(p) || !Characters.selectedId(p).filter(Characters.BINGTANG::equals).isPresent()
                || now < p.getData(READY) || ActionRestrictions.stunned(p) || SpellCaster.isCasting(p)
                || CombatRollProtection.remaining(p) > 0
                || !CombatRollProtection.canBegin(p, net.combat_roll.internals.RollManager.rollDuration())) return null;
        boolean overdrive = p.hasEffect(Medicine.MELTDOWN);
        p.setData(READY, now + (overdrive ? 10L : 30L));
        Vec3 start = p.getEyePosition(), direction = p.getLookAngle().normalize();
        var clip = level.clip(new ClipContext(start, start.add(direction.scale(32)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        Vec3 end = clip.getLocation();
        Hit hit = clip.getType() == HitResult.Type.MISS ? Hit.MISS : Hit.WALL;
        LivingEntity first = null;
        double limit = start.distanceToSqr(end);
        for (var candidate : level.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(.25))) {
            if (!IceCombat.ally(p, candidate) && !IceCombat.damageTarget(p, candidate)) continue;
            var box = candidate.getBoundingBox().inflate(.25);
            Vec3 point = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (point == null || start.distanceToSqr(point) >= limit) continue;
            // Do not let the radius reach through the solid face at the cutoff.
            var body = candidate.getBoundingBox();
            var contact = new Vec3(Math.clamp(point.x, body.minX, body.maxX),
                    Math.clamp(point.y, body.minY, body.maxY), Math.clamp(point.z, body.minZ, body.maxZ));
            if (level.clip(new ClipContext(point, contact, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.BLOCK) continue;
            limit = start.distanceToSqr(point);
            end = point;
            first = candidate;
        }
        if (first != null) {
            double power = ModAttributes.value(p, "spell_power");
            if (IceCombat.ally(p, first)) {
                hit = Hit.ALLY;
                Medicine.direct(p, first, 3 * power * ModAttributes.value(p, "light_power"));
            } else {
                hit = Hit.ENEMY;
                var source = new ClassifiedDamageSource(p.damageSources().indirectMagic(null, p).typeHolder(), null, p, null, null) {
                    @Override public boolean is(TagKey<DamageType> tag) {
                        return tag == DamageTypeTags.NO_KNOCKBACK || super.is(tag);
                    }
                };
                double damage = 8 * power * ModAttributes.value(p, "projectile_damage_bonus");
                double before = Medicine.life(first);
                boolean enemy = IceCombat.enemy(p, first);
                boolean applied = SpellDamage.hurt(first, source, (float)Math.min(Float.MAX_VALUE, damage));
                if (enemy && (Medicine.life(first) < before || !first.isAlive()
                        || applied && first instanceof com.xxttcrystal.cube_magic_content.dummy.TrainingDummy)) Medicine.hit(p);
            }
        }
        Shot shot = new Shot(p.getId(), start, end, hit, overdrive, p.getData(READY));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, shot);
        level.playSound(null, p, MedicalFx.INJECTOR_SHOT.get(), SoundSource.PLAYERS, .85f, 1f);
        if (hit != Hit.MISS) level.playSound(null, end.x, end.y, end.z,
                hit == Hit.ALLY ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.SPLASH_POTION_BREAK,
                SoundSource.PLAYERS, .35f, 1.65f);
        return shot;
    }
}
