package dev.rocketify.plume.item;

import dev.propulsionteam.propulsionsimulated.content.thruster.AbstractThrusterBlockEntity;
import dev.rocketify.plume.config.ServerConfig;
import dev.rocketify.plume.mixin.ThrusterControllerAccessor;
import dev.rocketify.plume.style.PlumeStyle;
import dev.rocketify.plume.style.RocketifyStyleHolder;
import dev.rocketify.plume.style.ThrusterStyles;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Right-click a CPS thruster to cycle its plume style; shift-click cycles backwards. */
public class RocketifyPlumeItem extends Item {
    public RocketifyPlumeItem(Properties properties) {
        super(properties);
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
        PlumeStyle current = ThrusterStyles.effectiveStyle(be);
        PlumeStyle next = player != null && player.isShiftKeyDown() ? current.prev() : current.next();
        ((RocketifyStyleHolder) be).rocketify$setStyle(next);
        be.setChanged();
        BlockState state = be.getBlockState();
        level.sendBlockUpdated(pos, state, state, 3);
        if (player != null) {
            player.displayClientMessage(Component.translatable("rocketify_plume.message.style",
                    Component.translatable(next.langKey())), true);
        }
        return InteractionResult.SUCCESS;
    }
}
