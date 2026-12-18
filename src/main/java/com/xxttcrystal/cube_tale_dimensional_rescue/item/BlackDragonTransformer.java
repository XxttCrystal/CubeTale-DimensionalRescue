package com.xxttcrystal.cube_tale_dimensional_rescue.item;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.CharacterSelection;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.DragonEntrance;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

public final class BlackDragonTransformer extends Item {
    private static final String TARGET = "BlackDragonTarget";
    private static final String SESSION = "BlackDragonEdit";
    public BlackDragonTransformer(Properties properties) { super(properties); }

    public static String targetName(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString(TARGET);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer holder) {
            String name = targetName(stack);
            if (name.isEmpty() || holder.isShiftKeyDown()) {
                UUID session = UUID.randomUUID();
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID(SESSION, session));
                PacketDistributor.sendToPlayer(holder, new TransformerEdit(hand, session, name));
            } else {
                ServerPlayer target = holder.server.getPlayerList().getPlayerByName(name);
                if (target == null) {
                    holder.displayClientMessage(message("offline", name), true);
                } else {
                    try {
                        CharacterSelection.summonBlackDragon(target);
                        holder.displayClientMessage(message("transformed", target.getGameProfile().getName()), true);
                        DragonEntrance.begin(holder, target);
                    } catch (CommandSyntaxException failure) {
                        holder.displayClientMessage(Component.literal(failure.getMessage()), true);
                    }
                }
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    static void save(ServerPlayer holder, TransformerEdit edit) {
        ItemStack stack = holder.getItemInHand(edit.hand());
        if (!stack.is(RescueItems.BLACK_DRAGON_TRANSFORMER.get())) return;
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.hasUUID(SESSION) || !tag.getUUID(SESSION).equals(edit.session())) return;
        tag.remove(SESSION);
        String name = edit.name().trim();
        if (name.isEmpty()) tag.remove(TARGET);
        else tag.putString(TARGET, name);
        if (tag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        holder.displayClientMessage(name.isEmpty() ? message("cleared") : message("saved", name), true);
    }

    public static Component message(String key, Object... values) {
        return Component.translatable("transformer.cube_tale_dimensional_rescue." + key, values);
    }
}
