package dev.rocketify.plume.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Tool for manually configuring thruster audio (plume-linked audio interception will arrive in a later update).
 */
public class RocketifyThrusterItem extends Item {
    public RocketifyThrusterItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("item.rocketify_plume.rocketify_thruster.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
