package com.xxttcrystal.cube_tale_dimensional_rescue.one36;

import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.ticks.ContainerSingleItem;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Slot storage is independent of Inventory.items, armor and offhand. Only item-use calls see a virtual hand. */
public final class TenthSlot {
    private TenthSlot() {}
    public static final int X = 144, Y = 62, CREATIVE_X = 145, CREATIVE_Y = 20;
    private static final InteractionHand HAND = InteractionHand.OFF_HAND;
    private static final Supplier<AttachmentType<ItemStack>> STACK = One36.TYPES.register("tenth_slot",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC).copyOnDeath().build());
    private static final Supplier<AttachmentType<Boolean>> USING = One36.TYPES.register("tenth_using",
            () -> AttachmentType.builder(() -> false).sync((h, viewer) -> h == viewer, ByteBufCodecs.BOOL).build());
    private static final Supplier<AttachmentType<Long>> LAST = One36.TYPES.register("tenth_last_press",
            () -> AttachmentType.builder(() -> Long.MIN_VALUE).build());
    private static final ThreadLocal<Player> PROJECTED = new ThreadLocal<>();

    public static ItemStack stack(Player p) {
        ItemStack current = p.getExistingDataOrNull(STACK);
        return current == null ? ItemStack.EMPTY : current;
    }
    public static void set(Player p, ItemStack value) {
        if (value.isEmpty()) p.removeData(STACK);
        else p.setData(STACK, value);
    }
    public static boolean using(Player p) { return Boolean.TRUE.equals(p.getExistingDataOrNull(USING)); }
    public static boolean projected(Player p) { return PROJECTED.get() == p; }

    public static void withHand(Player p, Runnable action) {
        var previous = PROJECTED.get();
        PROJECTED.set(p);
        try { action.run(); }
        finally {
            if (previous == null) PROJECTED.remove();
            else PROJECTED.set(previous);
        }
    }

    // Menu synchronization also handles count, damage, enchantments and changed data components in place.
    private record Storage(Player player) implements ContainerSingleItem {
        @Override public ItemStack getTheItem() { return stack(player); }
        @Override public void setTheItem(ItemStack value) { set(player, value); }
        @Override public boolean stillValid(Player viewer) { return player == viewer && One36.owner(viewer); }
        @Override public void setChanged() { player.getInventory().setChanged(); }
    }

    public static final class Extra extends Slot {
        private final Player owner;
        public Extra(Player p) { super(new Storage(p), 0, X, Y); owner = p; }
        @Override public boolean isActive() { return One36.owner(owner); }
        @Override public boolean mayPlace(ItemStack value) { return isActive() && !using(owner); }
        @Override public boolean mayPickup(Player viewer) { return viewer == owner && isActive() && !using(owner); }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p) || !using(p)) return;
            if (!p.isUsingItem() || p.getUsedItemHand() != HAND) p.removeData(USING);
            else if (!One36.active(p) || ActionRestrictions.stunned(p)) stop(p);
        });
    }

    public static void press(ServerPlayer p) {
        if (!One36.active(p) || p.isUsingItem() || using(p) || ActionRestrictions.stunned(p)
                || p.containerMenu != p.inventoryMenu || p.isSleeping() || p.getData(LAST) == p.level().getGameTime()) return;
        ItemStack value = stack(p);
        if (value.isEmpty() || !value.isItemEnabled(p.level().enabledFeatures())
                || p.getCooldowns().isOnCooldown(value.getItem())) return;
        p.setData(LAST, p.level().getGameTime());
        withHand(p, () -> {
            InteractionResult result = interact(p, value);
            if (result == InteractionResult.PASS && !stack(p).isEmpty())
                p.gameMode.useItem(p, p.level(), stack(p), HAND);
        });
        if (p.isUsingItem() && p.getUsedItemHand() == HAND) p.setData(USING, true);
        p.inventoryMenu.broadcastChanges();
    }

    private static InteractionResult interact(ServerPlayer p, ItemStack value) {
        double reach = p.entityInteractionRange();
        var eye = p.getEyePosition();
        var ray = p.getLookAngle().scale(reach);
        var block = p.pick(Math.max(reach, p.blockInteractionRange()), 1, false);
        double limit = Math.min(reach * reach, block.getLocation().distanceToSqr(eye));
        var hit = ProjectileUtil.getEntityHitResult(p, eye, eye.add(ray), p.getBoundingBox().expandTowards(ray).inflate(1),
                e -> !e.isSpectator() && e.isPickable(), limit);
        if (hit != null && p.canInteractWithEntity(hit.getEntity(), 0)) {
            var target = hit.getEntity();
            var local = hit.getLocation().subtract(target.position());
            var result = CommonHooks.onInteractEntityAt(p, target, local, HAND);
            if (result == null) result = target.interactAt(p, local, HAND);
            return result == InteractionResult.PASS ? p.interactOn(target, HAND) : result;
        }
        if (block instanceof BlockHitResult b && block.getType() == HitResult.Type.BLOCK && p.canInteractWithBlock(b.getBlockPos(), 0)
                && p.serverLevel().mayInteract(p, b.getBlockPos()))
            return p.gameMode.useItemOn(p, p.level(), value, HAND, b);
        return InteractionResult.PASS;
    }

    public static void release(ServerPlayer p) {
        if (!using(p)) return;
        if (p.isUsingItem() && p.getUsedItemHand() == HAND) withHand(p, p::releaseUsingItem);
        p.removeData(USING);
        p.inventoryMenu.broadcastChanges();
    }

    static void stop(ServerPlayer p) {
        if (!using(p)) return;
        if (p.isUsingItem() && p.getUsedItemHand() == HAND) withHand(p, p::stopUsingItem);
        p.removeData(USING);
    }

    public static void drop(Player p) {
        if (!(p instanceof ServerPlayer server) || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        stop(server);
        var item = stack(p);
        if (item.isEmpty()) return;
        set(p, ItemStack.EMPTY);
        if (!EnchantmentHelper.has(item, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) p.drop(item, true, false);
    }

    static void returnStack(ServerPlayer p) {
        stop(p);
        var item = stack(p);
        if (item.isEmpty()) return;
        set(p, ItemStack.EMPTY);
        if (!p.addItem(item)) p.drop(item, false);
        p.inventoryMenu.broadcastChanges();
    }
}
