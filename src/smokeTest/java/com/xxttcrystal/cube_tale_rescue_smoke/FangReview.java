package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteBlade;
import com.xxttcrystal.cube_tale_dimensional_rescue.white.WhiteMage;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastSource;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCaster;
import com.xxttcrystal.cube_tale_magic_lib.mana.Mana;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Check the real selection grant first. The later display copies stay in the disposable world. */
final class FangReview {
    private final Minecraft mc;
    private final Consumer<Consumer<ServerPlayer>> server;
    private final BowReview.Screenshot shot;
    private final BiConsumer<Boolean, String> check;
    private int tick;

    FangReview(Minecraft game, Consumer<Consumer<ServerPlayer>> server, BowReview.Screenshot shot,
               BiConsumer<Boolean, String> check) {
        this.mc = game;
        this.server = server;
        this.shot = shot;
        this.check = check;
        mc.options.fov().set(70);
        mc.options.bobView().set(false);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.hideGui = false;
    }

    private void inspect(ServerPlayer p) {
        var inv = p.getInventory();
        var fang = RescueItems.FANG_KNIFE.toStack();
        var iron = Items.IRON_SWORD.getDefaultInstance();
        check.accept(inv.countItem(fang.getItem()) == 1, "one starter Fang");
        check.accept(inv.countItem(RescueItems.EMPRESS_STYX.get()) == 1, "one starter Styx");
        check.accept(fang.getMaxDamage() == 250 && fang.getMaxStackSize() == 1, "durability 250 and single stack");
        check.accept(fang.is(ItemTags.SWORDS) && fang.isEnchantable(), "sword tag and enchanting");
        check.accept(iron.get(DataComponents.ATTRIBUTE_MODIFIERS).equals(fang.get(DataComponents.ATTRIBUTE_MODIFIERS)),
                "same attribute modifiers as iron sword");
        iron.set(DataComponents.CUSTOM_NAME, fang.getHoverName());
        check.accept(!iron.is(RescueItems.FANG_KNIFE), "renaming iron sword keeps vanilla identity");
        inv.setItem(1, fang);
        inv.setItem(4, iron);
        p.inventoryMenu.broadcastChanges();
        IceActiveSmoke.move(p, 0, 0, 0, 8);
    }

    private void display(ServerPlayer p) {
        var level = p.serverLevel();
        var pos = p.blockPosition().offset(0, 1, 3);
        level.setBlockAndUpdate(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
        var frame = new ItemFrame(level, pos, Direction.NORTH);
        frame.setItem(RescueItems.FANG_KNIFE.toStack());
        check.accept(level.addFreshEntity(frame), "display frame spawned");
        var drop = new ItemEntity(level, p.getX() + .45, p.getY() + .1, p.getZ() + 2.45, RescueItems.FANG_KNIFE.toStack());
        drop.setDeltaMovement(0, 0, 0);
        drop.setNeverPickUp();
        check.accept(level.addFreshEntity(drop), "world item spawned");
        IceActiveSmoke.move(p, 0, 0, 0, 18);
    }

    boolean step() throws Exception {
        var inv = mc.player.getInventory();
        switch (++tick) {
            case 1 -> server.accept(this::inspect);
            case 15 -> {
                var renderer = mc.getItemRenderer();
                for (int slot = 0; slot < 2; slot++) {
                    var model = renderer.getModel(inv.getItem(slot), mc.level, mc.player, 0);
                    var icon = model.getParticleIcon().contents();
                    check.accept(icon.width() == 16 && icon.height() == 16 && icon.name().getPath().equals(
                            slot == 0 ? "item/empress_styx" : "item/white_mage_projectile"), "baked sprite " + icon.name());
                }
                shot.take("fang-bow");
                inv.selected = 1;
            }
            case 32 -> {
                check.accept(mc.player.getMainHandItem().is(RescueItems.FANG_KNIFE), "right hand equipped");
                shot.take("fang-first");
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
            case 34, 35, 36, 37 -> shot.take("fang-cut-" + tick);
            case 39 -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            case 44 -> {
                shot.take("fang-inventory");
                mc.setScreen(null);
            }
            case 46 -> {
                server.accept(p -> {
                    var other = RescueItems.FANG_KNIFE.toStack();
                    other.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                    p.setItemInHand(InteractionHand.OFF_HAND, other);
                    p.inventoryMenu.broadcastChanges();
                });
            }
            case 60 -> {
                check.accept(mc.player.getOffhandItem().is(RescueItems.FANG_KNIFE), "left hand equipped");
                shot.take("fang-dual");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.options.fov().set(42);
            }
            case 72 -> {
                shot.take("fang-front");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 82 -> {
                shot.take("fang-back");
                mc.options.fov().set(62);
                server.accept(p -> {
                    Mana.setWithOverflow(p, 500);
                    check.accept(SpellCaster.castChain(p, WhiteMage.PETALS, CastSource.PLAYER).succeeded(), "petals cast");
                });
            }
            case 91 -> {
                check.accept(mc.level.getEntitiesOfClass(WhiteBlade.class, mc.player.getBoundingBox().inflate(4)).size() == 5,
                        "five hovering projectiles");
                shot.take("fang-petals");
            }
            case 108 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.fov().set(58);
                inv.selected = 7;
                server.accept(p -> {
                    p.setItemInHand(InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    display(p);
                });
            }
            case 130 -> {
                shot.take("fang-display");
                inv.selected = 4;
            }
            case 149 -> {
                shot.take("fang-iron");
                mc.options.fov().set(70);
                inv.selected = 1;
                server.accept(p -> IceActiveSmoke.move(p, 8, 0, 0, 30));
            }
            case 164 -> server.accept(p -> check.accept(
                    SpellCaster.castChain(p, WhiteMage.RECALL, CastSource.PLAYER).succeeded(), "storm cast"));
            case 176, 177, 178, 179, 180, 181, 182, 183, 184 -> shot.take("fang-storm-" + tick);
            case 205 -> {
                shot.take("fang-field");
                return true;
            }
        }
        return false;
    }
}
