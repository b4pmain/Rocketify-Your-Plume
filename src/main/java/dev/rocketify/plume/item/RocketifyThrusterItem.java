package dev.rocketify.plume.item;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.audio.ThrusterSoundVariant;
import dev.rocketify.plume.mixin.ThrusterControllerAccessor;
import dev.rocketify.plume.registry.ModDataComponents;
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

/**
 * Right-click a CPS thruster to apply the audio variant selected on this tool (chosen with Alt+scroll).
 * Selecting {@link ThrusterSoundVariant#AUTO} restores plume-matched automatic audio selection.
 */
public class RocketifyThrusterItem extends Item {
    public RocketifyThrusterItem(Properties properties) {
        super(properties);
    }

    /** The audio variant stored on the tool; absent reads as {@link ThrusterSoundVariant#AUTO}. */
    public static ThrusterSoundVariant selectedAudio(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.SELECTED_AUDIO.get(), ThrusterSoundVariant.AUTO);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("item.rocketify_plume.rocketify_thruster.tooltip")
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
        ThrusterSoundVariant next = selectedAudio(ctx.getItemInHand());
        ((RocketifyStyleHolder) be).rocketify$setAudio(next == ThrusterSoundVariant.AUTO ? null : next);
        be.setChanged();
        BlockState state = be.getBlockState();
        level.sendBlockUpdated(pos, state, state, 3);
        level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.55f, 1.15f);
        Player player = ctx.getPlayer();
        if (player != null) {
            player.displayClientMessage(Component.translatable("rocketify_plume.message.audio",
                    Component.translatable(next.langKey())), true);
        }
        return InteractionResult.SUCCESS;
    }
}
