package com.xxsx.easyautocrafting.block;

import com.xxsx.easyautocrafting.blockentity.AutocraftingTerminalBlockEntity;
import com.xxsx.easyautocrafting.item.BoundTarget;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class AutocraftingTerminalBlock extends Block implements EntityBlock {
    public AutocraftingTerminalBlock(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AutocraftingTerminalBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        BlockEntity be = serverLevel.getBlockEntity(pos);
        AutocraftingTerminalBlockEntity terminalBe = be instanceof AutocraftingTerminalBlockEntity t ? t : null;
        BlockPos networkOrigin = pos;
        String hostLabel = state.getBlock().getName().getString();
        String hostBlockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

        if (terminalBe != null && terminalBe.getBoundTarget().isPresent()) {
            BoundTarget target = terminalBe.getBoundTarget().get();
            if (serverLevel.dimension().identifier().toString().equals(target.dimension())
                && serverLevel.isLoaded(target.pos())) {
                networkOrigin = target.pos();
                hostLabel = target.hostName();
                hostBlockId = BuiltInRegistries.BLOCK.getKey(serverLevel.getBlockState(target.pos()).getBlock()).toString();
            }
        }

        final BlockPos originFinal = networkOrigin;
        final String labelFinal = hostLabel;
        final String blockIdFinal = hostBlockId;
        serverPlayer.openMenu(new SimpleMenuProvider(
            (containerId, playerInv, p) -> new AutocraftingTerminalMenu(
                containerId, playerInv, serverLevel, originFinal, terminalBe, labelFinal, blockIdFinal),
            Component.translatable("screen.xxsx_easy_autocrafting.title")
        ), buf -> {
            buf.writeBlockPos(pos);
            buf.writeUtf(labelFinal, 64);
        });
        return InteractionResult.CONSUME;
    }
}
