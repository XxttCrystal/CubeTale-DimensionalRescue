package com.xxttcrystal.cube_tale_dimensional_rescue.lanmao;

import com.xxttcrystal.cube_tale_magic_lib.api.effect.ActionRestrictions;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import static com.xxttcrystal.cube_tale_dimensional_rescue.lanmao.Lanmao.*;

/** Two independent timers. An ItemCooldowns entry would block both actions at once. */
public final class Liufeng extends Item {
    public Liufeng() { super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!owner(player)) return InteractionResultHolder.pass(stack);
        boolean shift = player.isShiftKeyDown();
        if (weaponTicks(player, shift) > 0 || ActionRestrictions.stunned(player))
            return InteractionResultHolder.fail(stack);
        if (player instanceof ServerPlayer p) {
            if (!active(p)) return InteractionResultHolder.fail(stack);
            if (shift) {
                if (!changeVoice(p, dark(p) ? LIGHT : DARK)) return InteractionResultHolder.fail(stack);
                p.setData(SWITCH, now(p) + 160);
                if (echoTicks(p) > 0) ScoreCue.at(p, ScoreCue.Kind.FOLLOW, Performance.behind(p), !dark(p), echoTicks(p));
                ScoreCue.cast(p, ScoreCue.Kind.SWITCH);
                ScoreSound.play(p, dark(p) ? "descend" : "ascend", .62f, 1);
            } else {
                p.getData(LIVE).play(p, MusicNote.Pattern.PLUCK, p.getLookAngle(), null, 8, 3);
                p.setData(SHOT, now(p) + (burst(p) ? 4 : 40));
                ScoreSound.pluck(p, dark(p));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".play").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable(getDescriptionId() + ".switch").withStyle(ChatFormatting.GOLD));
    }
}
