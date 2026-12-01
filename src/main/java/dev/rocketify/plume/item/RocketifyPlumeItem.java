package dev.rocketify.plume.item;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.mixin.ThrusterControllerAccessor;
import dev.rocketify.plume.registry.ModDataComponents;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.RocketifyStyleHolder;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Right-click a CPS thruster to apply the style selected on this tool (chosen with the Alt+scroll picker). */
public class RocketifyPlumeItem extends Item {
    public RocketifyPlumeItem(Properties properties) {
        super(properties);
    }

    /** The style stored on the tool; a stack with no component (or any other item) reads as PLASMA. */
    public static PlumeStyle selectedStyle(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.SELECTED_STYLE.get(), PlumeStyle.PLASMA);
    }

    /** Changing the selected style is not a re-equip: only a different item or slot is. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("item.rocketify_plume.rocketify_plume.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = ctx.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof AbstractThrusterBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (!be.isController()) {
            BlockPos controllerPos = ((ThrusterControllerAccessor) be).rocketify$controllerPos();
            BlockEntity target = controllerPos == null ? null : level.getBlockEntity(controllerPos);
            if (!(target instanceof AbstractThrusterBlockEntity controller)) {
                return InteractionResult.PASS;
            }
            be = controller;
            pos = controllerPos;
        }
        Player player = ctx.getPlayer();
        if (!ServerConfig.OVERRIDE_CPS_PLUMES.get()) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("rocketify_plume.message.override_off"), true);
            }
            return InteractionResult.FAIL;
        }
        PlumeStyle next = selectedStyle(ctx.getItemInHand());
        ((RocketifyStyleHolder) be).rocketify$setStyle(next);
        be.setChanged();
        BlockState state = be.getBlockState();
        level.sendBlockUpdated(pos, state, state, 3);
        level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.55f, 1.15f);
        if (player != null) {
            player.displayClientMessage(Component.translatable("rocketify_plume.message.style",
                    Component.translatable(next.langKey())), true);
        }
        return InteractionResult.SUCCESS;
    }
}
