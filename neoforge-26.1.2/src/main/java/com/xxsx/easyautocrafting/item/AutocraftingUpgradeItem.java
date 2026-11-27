package com.xxsx.easyautocrafting.item;

import com.xxsx.easyautocrafting.blockentity.AutocraftingTerminalBlockEntity;
import com.xxsx.easyautocrafting.engine.TerminalHostCatalog;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import com.xxsx.easyautocrafting.storage.ContainerNetwork;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class AutocraftingUpgradeItem extends Item {
    public AutocraftingUpgradeItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos clickedPos = context.getClickedPos();
        ItemStack stack = context.getItemInHand();
        if (player == null) {
            return InteractionResult.PASS;
        }

        if (level.getBlockEntity(clickedPos) instanceof AutocraftingTerminalBlockEntity terminalBe) {
            if (!player.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                Optional<BoundTarget> bound = BoundTarget.readFromStack(stack);
                if (bound.isPresent()) {
                    terminalBe.setBoundTarget(bound.get());
                    serverPlayer.sendSystemMessage(Component.translatable(
                        "message.xxsx_easy_autocrafting.terminal_linked",
                        bound.get().hostName(), bound.get().pos().getX(), bound.get().pos().getY(), bound.get().pos().getZ())
                        .withStyle(ChatFormatting.AQUA));
                } else {
                    terminalBe.setBoundTarget(null);
                    serverPlayer.sendSystemMessage(Component.translatable(
                        "message.xxsx_easy_autocrafting.terminal_unlinked")
                        .withStyle(ChatFormatting.GRAY));
                }
            }
            return InteractionResult.SUCCESS;
        }

        if (!ContainerNetwork.isStorageHostOrContainer(level, clickedPos)) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide() && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            BlockState state = serverLevel.getBlockState(clickedPos);
            String hostName = state.getBlock().getName().getString();
            String dim = serverLevel.dimension().identifier().toString();
            BoundTarget target = new BoundTarget(dim, clickedPos.immutable(), hostName);
            BoundTarget.writeToStack(stack, target);

            String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            serverPlayer.sendSystemMessage(Component.translatable(
                "message.xxsx_easy_autocrafting.bound_success",
                hostName, clickedPos.getX(), clickedPos.getY(), clickedPos.getZ())
                .withStyle(ChatFormatting.GREEN));

            if (!player.isShiftKeyDown()) {
                openForTarget(serverPlayer, serverLevel, target, blockId);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }

        Optional<BoundTarget> opt = BoundTarget.readFromStack(stack);
        if (opt.isEmpty()) {
            serverPlayer.sendSystemMessage(Component.translatable("message.xxsx_easy_autocrafting.unbound_hint")
                .withStyle(ChatFormatting.YELLOW));
            return InteractionResult.SUCCESS;
        }

        BoundTarget target = opt.get();
        String playerDim = serverLevel.dimension().identifier().toString();
        if (!TerminalHostCatalog.isWithinBindRange(
            playerDim, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
            target.dimension(), target.pos().getX() + 0.5, target.pos().getY() + 0.5, target.pos().getZ() + 0.5)) {
            serverPlayer.sendSystemMessage(Component.translatable("message.xxsx_easy_autocrafting.out_of_range",
                (int) TerminalHostCatalog.MAX_BIND_DISTANCE).withStyle(ChatFormatting.RED));
            return InteractionResult.SUCCESS;
        }

        if (!serverLevel.isLoaded(target.pos()) || !ContainerNetwork.isStorageHostOrContainer(serverLevel, target.pos())) {
            serverPlayer.sendSystemMessage(Component.translatable("message.xxsx_easy_autocrafting.target_missing")
                .withStyle(ChatFormatting.RED));
            return InteractionResult.SUCCESS;
        }

        String blockId = BuiltInRegistries.BLOCK.getKey(serverLevel.getBlockState(target.pos()).getBlock()).toString();
        openForTarget(serverPlayer, serverLevel, target, blockId);
        return InteractionResult.SUCCESS;
    }

    public static void openForTarget(ServerPlayer player, ServerLevel level, BoundTarget target, String blockId) {
        Component title = Component.translatable("screen.xxsx_easy_autocrafting.title");
        player.openMenu(new SimpleMenuProvider(
            (containerId, playerInv, p) -> new AutocraftingTerminalMenu(
                containerId, playerInv, level, target.pos(), null, target.hostName(), blockId),
            title
        ), buf -> {
            buf.writeBlockPos(target.pos());
            buf.writeUtf(target.hostName(), 64);
        });
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return BoundTarget.readFromStack(stack).isPresent() || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.xxsx_easy_autocrafting.upgrade_line1")
            .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.xxsx_easy_autocrafting.upgrade_line2")
            .withStyle(ChatFormatting.GRAY));
        BoundTarget.readFromStack(stack).ifPresentOrElse(
            target -> tooltip.accept(Component.translatable("tooltip.xxsx_easy_autocrafting.bound_to",
                target.hostName(), target.pos().getX(), target.pos().getY(), target.pos().getZ())
                .withStyle(ChatFormatting.GREEN)),
            () -> tooltip.accept(Component.translatable("tooltip.xxsx_easy_autocrafting.unbound")
                .withStyle(ChatFormatting.DARK_GRAY))
        );
    }
}
