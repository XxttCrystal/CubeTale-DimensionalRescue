package com.xxttcrystal.cube_tale_dimensional_rescue.one36.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import com.xxttcrystal.cube_tale_dimensional_rescue.one36.*;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.ClientSpellState;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellBarHud;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = DimensionalRescue.MOD_ID, value = Dist.CLIENT)
public final class One36Client {
    private One36Client() {}
    public static final KeyMapping KEY = new KeyMapping("key.cube_tale_dimensional_rescue.tenth_slot", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_0, "key.categories.gameplay");
    private static final net.minecraft.resources.ResourceLocation EMPTY_SLOT = DimensionalRescue.id("textures/gui/passive/tenth_slot.png");
    private static boolean held;

    @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) { event.register(KEY); }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        Scenes.tick(mc.level);
        boolean pressed = false;
        while (KEY.consumeClick()) pressed = true;
        if (mc.player == null || !One36.owner(mc.player)) { held = false; return; }
        boolean available = mc.screen == null && !mc.player.isSpectator() && mc.player.isAlive();
        boolean down = available && KEY.isDown();
        if (!held && available && (pressed || down)) {
            PacketDistributor.sendToServer(Controls.PRESS);
            held = true;
        }
        if (held && !down) {
            PacketDistributor.sendToServer(Controls.RELEASE);
            held = false;
        }
    }

    @SubscribeEvent public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        if (!event.isAttack() || mc.player == null || mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.BLOCK) return;
        var target = Binding.blinkTarget(mc.player);
        if (target == null || mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit && hit.getEntity() != target) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        PacketDistributor.sendToServer(Controls.BLINK);
        mc.player.resetAttackStrengthTicker();
    }

    static boolean aimingDoor(Player p) {
        var id = One36.DOOR.getId();
        return Controls.doorSelected(p) && ClientSpellState.cooldown(id).isEmpty()
                && ClientSpellState.chainCooldown(id).filter(cd -> cd.remainingAt(p.level().getGameTime()) > 0).isEmpty()
                && ClientSpellState.chainFor(id).filter(c -> c.id().equals(id)).map(c -> c.node() < 2).orElse(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !One36.owner(mc.player) || event.getScrollDeltaY() == 0
                || SpellKeys.SCROLL_MODIFIER.isDown() || Poltergeist.distance(mc.player) == 0 && !aimingDoor(mc.player)) return;
        PacketDistributor.sendToServer(event.getScrollDeltaY() > 0 ? Controls.FARTHER : Controls.NEARER);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void inventory(ContainerScreenEvent.Render.Background event) {
        var p = Minecraft.getInstance().player;
        if (p == null || !One36.owner(p)) return;
        var menu = event.getContainerScreen();
        boolean creative = menu instanceof CreativeModeInventoryScreen screen && screen.isInventoryOpen();
        if (!creative && !(menu instanceof InventoryScreen)) return;
        int x = menu.getGuiLeft() + (creative ? TenthSlot.CREATIVE_X : TenthSlot.X);
        int y = menu.getGuiTop() + (creative ? TenthSlot.CREATIVE_Y : TenthSlot.Y);
        var g = event.getGuiGraphics();
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xfffafafa);
        g.fill(x - 1, y - 1, x + 16, y + 16, 0xff373737);
        g.fill(x, y, x + 16, y + 16, 0xff817b78);
        var font = Minecraft.getInstance().font;
        if (TenthSlot.stack(p).isEmpty()) g.blit(EMPTY_SLOT, x, y, 0, 0, 16, 16, 16, 16);
        g.drawCenteredString(font, KEY.getTranslatedKeyMessage(), x + 8, y - 10, 0xfffff4cc);
    }

    private static float useProgress(Player p, ItemStack stack) {
        int ticks = p.getTicksUsingItem();
        if (stack.getItem() instanceof BowItem) return BowItem.getPowerForTime(ticks);
        int duration = switch (stack.getUseAnimation()) {
            case CROSSBOW -> CrossbowItem.getChargeDuration(stack, p);
            case SPEAR -> TridentItem.THROW_THRESHOLD_TIME;
            case EAT, DRINK -> stack.getUseDuration(p);
            default -> 0;
        };
        return duration <= 0 ? -1 : Math.clamp((float) ticks / duration, 0, 1);
    }

    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || p.isSpectator() || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        Scenes.hud(g, p);
        if (!One36.owner(p)) return;
        int w = g.guiWidth(), h = g.guiHeight();
        boolean left = SpellBarHud.side(w, SpellBarHud.visibleSlots(p).size(), p) == SpellBarHud.Side.RIGHT;
        // Combat Roll reserves the row beside the vanilla hotbar, including extra charges under Binding.
        int x = w / 2 + (left ? -1 : 1) * 106 - 8, y = h - 44;
        int color = TenthSlot.using(p) ? 0xff88fff4 : Binding.bound(p) ? 0xffffa181 : 0xffe5c693;
        g.fill(x - 3, y - 3, x + 19, y + 19, 0xef211d22);
        g.renderOutline(x - 2, y - 2, 20, 20, color);
        var stack = TenthSlot.stack(p);
        if (stack.isEmpty()) g.blit(EMPTY_SLOT, x, y, 0, 0, 16, 16, 16, 16);
        else {
            g.renderItem(stack, x, y);
            g.renderItemDecorations(mc.font, stack, x, y);
            if (TenthSlot.using(p) && p.isUsingItem()) {
                float progress = useProgress(p, stack);
                if (progress >= 0) {
                    g.fill(x - 2, y - 3, x + 18, y - 1, 0xff282138);
                    g.fill(x - 2, y - 3, x - 2 + Math.round(20 * progress), y - 1,
                            progress >= 1 ? 0xffffde8c : 0xff8afff5);
                }
            }
        }
        g.drawCenteredString(mc.font, KEY.getTranslatedKeyMessage(), x + 8, y - 12, color);
        double distance = Poltergeist.distance(p);
        if (distance > 0 || aimingDoor(p)) {
            long blocks = distance > 0 ? Math.round(distance) : DoorMaker.range(p);
            g.drawCenteredString(mc.font, Component.translatable("one36.cube_tale_dimensional_rescue.distance", blocks),
                    w / 2, h / 2 + 17, 0xff9beaff);
        }
    }
}
