package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.item.RescueItems;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Real first-person rendering through the local player. No native events, cursor or desktop control. */
final class BowReview {
    interface Screenshot { void take(String label) throws Exception; }
    private static final String[] NAMES = {"vanilla", "canted", "raised", "side"};
    private final Minecraft mc;
    private final Consumer<Consumer<ServerPlayer>> server;
    private final Screenshot shot;
    private final BiConsumer<Boolean,String> check;
    private final ModConfigSpec.IntValue grip;
    private final int original;
    private int tick;
    private int pass;

    BowReview(Minecraft game, Consumer<Consumer<ServerPlayer>> server, Screenshot shot,
              BiConsumer<Boolean,String> check) throws Exception {
        this.mc = game;
        this.server = server;
        this.shot = shot;
        this.check = check;
        var field = Class.forName("com.xxttcrystal.cube_tale_dimensional_rescue.client.styx.Grip").getDeclaredField("selection");
        field.setAccessible(true);
        grip = (ModConfigSpec.IntValue) field.get(null);
        original = grip.get();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.fov().set(70);
        mc.options.bobView().set(false);
        mc.options.hideGui = false;
        mc.player.getInventory().selected = 0;
    }

    boolean step() throws Exception {
        Item bow = pass == 0 ? Items.BOW : RescueItems.EMPRESS_STYX.get();
        String name = NAMES[pass];
        switch (++tick) {
            case 1 -> {
                grip.set(Math.max(0, pass - 1));
                server.accept(p -> {
                    IceActiveSmoke.move(p, 0, 0, 0, -42);
                    p.getInventory().selected = 0;
                    p.getInventory().setItem(0, bow.getDefaultInstance());
                    p.inventoryMenu.broadcastChanges();
                });
            }
            case 24 -> {
                check.accept(mc.player.getMainHandItem().is(bow) && !mc.player.isUsingItem(), "idle " + name);
                shot.take(name + "-idle");
            }
            case 26 -> {
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            }
            case 36 -> shot.take(name + "-lift");
            case 58 -> {
                check.accept(mc.player.isUsingItem() && mc.player.getUseItem().is(bow)
                        && mc.player.getTicksUsingItem() >= 20, "full draw " + name + " " + mc.player.getTicksUsingItem());
                shot.take(name + "-draw");
            }
            case 63 -> {
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(mc.player);
            }
            case 66 -> shot.take(name + "-release");
            case 82 -> {
                check.accept(!mc.player.isUsingItem() && mc.player.getMainHandItem().getDamageValue() == (bow == Items.BOW ? 1 : 0),
                        "shot and durability " + name);
                shot.take(name + "-restored");
                tick = 0;
                return ++pass == NAMES.length;
            }
        }
        return false;
    }

    void close() {
        mc.options.keyUse.setDown(false);
        grip.set(original);
    }
}
