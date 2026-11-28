package com.xxsx.easyautocrafting.compat.jei;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import com.xxsx.easyautocrafting.network.JeiTransferPayload;
import com.xxsx.easyautocrafting.init.ModMenus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * AE2-style JEI [+] integration for Easy Autocrafting Terminal.
 *
 * <p>Players browse any item in JEI (Crafting Table, Stonecutter, Smithing, Furnace/Blast/Smoker,
 * Artisan Worktables, or any modded recipe) and click [+] to either directly execute the full
 * recursive crafting tree or recursively craft missing intermediates and fill the 3x3 grid.
 */
@JeiPlugin
public final class EasyAutocraftingJeiPlugin implements IModPlugin {

    private static final Identifier PLUGIN_UID =
        Identifier.fromNamespaceAndPath(XxsxEasyAutocrafting.MOD_ID, "jei_plugin");

    /** AE2-inspired cyan-teal highlight indicating missing ingredients will be recursively crafted. */
    private static final int AUTOCRAFT_SLOT_HIGHLIGHT = 0x6626C6DA;
    private static final int AUTOCRAFT_BUTTON_HIGHLIGHT = 0x5526C6DA;

    @Override
    public Identifier getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        IRecipeTransferHandlerHelper helper = registration.getTransferHelper();
        registerHolderHandler(registration, helper, RecipeTypes.CRAFTING);
        registerHolderHandler(registration, helper, RecipeTypes.STONECUTTING);
        registerHolderHandler(registration, helper, RecipeTypes.SMITHING);
        registerHolderHandler(registration, helper, RecipeTypes.SMELTING);
        registerHolderHandler(registration, helper, RecipeTypes.BLASTING);
        registerHolderHandler(registration, helper, RecipeTypes.SMOKING);

        // Universal fallback: covers Artisan Worktables & all modded JEI recipe categories!
        registration.addUniversalRecipeTransferHandler(new UniversalTerminalTransferHandler(helper));
    }

    private static <R extends Recipe<?>> void registerHolderHandler(
        IRecipeTransferRegistration registration,
        IRecipeTransferHandlerHelper helper,
        IRecipeHolderType<R> recipeType
    ) {
        registration.addRecipeTransferHandler(
            new HolderTerminalTransferHandler<>(recipeType, helper),
            recipeType
        );
    }

    private static @Nullable IRecipeTransferError handleTransfer(
        AutocraftingTerminalMenu container,
        String recipeId,
        IRecipeSlotsView recipeSlots,
        Player player,
        boolean maxTransfer,
        boolean doTransfer,
        IRecipeTransferHandlerHelper helper
    ) {
        String outputItemId = resolveOutputItemId(recipeSlots);
        if (outputItemId.isEmpty() && recipeId.isEmpty()) {
            // Non-item JEI tabs (e.g. Fuel / Info) should not expose a dead [+] button.
            return helper.createInternalError();
        }

        if (doTransfer) {
            ClientPacketDistributor.sendToServer(new JeiTransferPayload(
                container.containerId,
                recipeId,
                outputItemId,
                maxTransfer
            ));
            return null;
        }

        // Hover preview (AE2 style): compute which direct inputs are missing from storage + inventory.
        List<IRecipeSlotView> missingSlots = findMissingInputSlots(container, recipeSlots, player);
        if (missingSlots.isEmpty()) {
            return null;
        }
        // Type.COSMETIC keeps [+] 100% clickable while highlighting slots that will be recursively crafted!
        return new AutocraftCosmeticHint(missingSlots, container.isDirectCraftMode());
    }

    private static String resolveOutputItemId(IRecipeSlotsView recipeSlots) {
        for (IRecipeSlotView slot : recipeSlots.getSlotViews(RecipeIngredientRole.OUTPUT)) {
            Optional<ItemStack> displayed = slot.getDisplayedItemStack();
            ItemStack stack = displayed.orElseGet(() -> slot.getItemStacks().findFirst().orElse(ItemStack.EMPTY));
            if (!stack.isEmpty()) {
                return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            }
        }
        return "";
    }

    private static List<IRecipeSlotView> findMissingInputSlots(
        AutocraftingTerminalMenu container,
        IRecipeSlotsView recipeSlots,
        Player player
    ) {
        Map<String, Integer> available = new HashMap<>(container.getClientSnapshot().storedCounts());
        int invSize = player.getInventory().getContainerSize();
        for (int i = 0; i < invSize; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty()) {
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                available.merge(id, stack.getCount(), Integer::sum);
            }
        }

        List<IRecipeSlotView> missing = new ArrayList<>();
        for (IRecipeSlotView slot : recipeSlots.getSlotViews(RecipeIngredientRole.INPUT)) {
            if (slot.isEmpty()) {
                continue;
            }
            List<ItemStack> candidates = slot.getItemStacks().toList();
            if (candidates.isEmpty()) {
                continue;
            }
            boolean satisfied = false;
            for (ItemStack candidate : candidates) {
                if (candidate.isEmpty()) {
                    continue;
                }
                String id = BuiltInRegistries.ITEM.getKey(candidate.getItem()).toString();
                int needed = Math.max(1, candidate.getCount());
                int have = available.getOrDefault(id, 0);
                if (have >= needed) {
                    available.put(id, have - needed);
                    satisfied = true;
                    break;
                }
            }
            if (!satisfied) {
                missing.add(slot);
            }
        }
        return missing;
    }

    private static final class HolderTerminalTransferHandler<R extends Recipe<?>>
        implements IRecipeTransferHandler<AutocraftingTerminalMenu, RecipeHolder<R>> {

        private final IRecipeType<RecipeHolder<R>> recipeType;
        private final IRecipeTransferHandlerHelper helper;

        private HolderTerminalTransferHandler(
            IRecipeType<RecipeHolder<R>> recipeType,
            IRecipeTransferHandlerHelper helper
        ) {
            this.recipeType = recipeType;
            this.helper = helper;
        }

        @Override
        public Class<? extends AutocraftingTerminalMenu> getContainerClass() {
            return AutocraftingTerminalMenu.class;
        }

        @Override
        public Optional<MenuType<AutocraftingTerminalMenu>> getMenuType() {
            return Optional.of(ModMenus.AUTOCRAFTING_TERMINAL.get());
        }

        @Override
        public IRecipeType<RecipeHolder<R>> getRecipeType() {
            return recipeType;
        }

        @Override
        public @Nullable IRecipeTransferError transferRecipe(
            AutocraftingTerminalMenu container,
            RecipeHolder<R> recipe,
            IRecipeSlotsView recipeSlots,
            Player player,
            boolean maxTransfer,
            boolean doTransfer
        ) {
            String recipeId = recipe.id().identifier().toString();
            return handleTransfer(container, recipeId, recipeSlots, player, maxTransfer, doTransfer, helper);
        }
    }

    private static final class UniversalTerminalTransferHandler
        implements IUniversalRecipeTransferHandler<AutocraftingTerminalMenu> {

        private final IRecipeTransferHandlerHelper helper;

        private UniversalTerminalTransferHandler(IRecipeTransferHandlerHelper helper) {
            this.helper = helper;
        }

        @Override
        public Class<? extends AutocraftingTerminalMenu> getContainerClass() {
            return AutocraftingTerminalMenu.class;
        }

        @Override
        public Optional<MenuType<AutocraftingTerminalMenu>> getMenuType() {
            return Optional.of(ModMenus.AUTOCRAFTING_TERMINAL.get());
        }

        @Override
        public @Nullable IRecipeTransferError transferRecipe(
            AutocraftingTerminalMenu container,
            Object recipe,
            IRecipeSlotsView recipeSlots,
            Player player,
            boolean maxTransfer,
            boolean doTransfer
        ) {
            String recipeId = "";
            if (recipe instanceof RecipeHolder<?> holder) {
                recipeId = holder.id().identifier().toString();
            }
            return handleTransfer(container, recipeId, recipeSlots, player, maxTransfer, doTransfer, helper);
        }
    }

    private static final class AutocraftCosmeticHint implements IRecipeTransferError {
        private final List<IRecipeSlotView> missingSlots;
        private final boolean directCraftMode;

        private AutocraftCosmeticHint(List<IRecipeSlotView> missingSlots, boolean directCraftMode) {
            this.missingSlots = missingSlots;
            this.directCraftMode = directCraftMode;
        }

        @Override
        public Type getType() {
            return Type.COSMETIC;
        }

        @Override
        public int getButtonHighlightColor() {
            return AUTOCRAFT_BUTTON_HIGHLIGHT;
        }

        @Override
        public int getMissingCountHint() {
            return missingSlots.size();
        }

        @Override
        public void showError(
            GuiGraphicsExtractor guiGraphics,
            int mouseX,
            int mouseY,
            IRecipeSlotsView recipeSlotsView,
            int recipeX,
            int recipeY
        ) {
            guiGraphics.pose().pushMatrix();
            guiGraphics.pose().translate((float) recipeX, (float) recipeY);
            for (IRecipeSlotView slot : missingSlots) {
                slot.drawHighlight(guiGraphics, AUTOCRAFT_SLOT_HIGHLIGHT);
            }
            guiGraphics.pose().popMatrix();
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip) {
            tooltip.add(Component.translatable(
                directCraftMode
                    ? "jei.xxsx_easy_autocrafting.autocraft_hint_direct"
                    : "jei.xxsx_easy_autocrafting.autocraft_hint_fill"
            ).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("jei.xxsx_easy_autocrafting.shift_batch_hint")
                .withStyle(ChatFormatting.GRAY));
        }
    }
}
