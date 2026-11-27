package com.xxsx.easyautocrafting.compat.jei;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.init.ModMenus;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import com.xxsx.easyautocrafting.network.JeiTransferPayload;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

@JeiPlugin
public final class EasyAutocraftingJeiPlugin implements IModPlugin {
    private static final Identifier UID =
        Identifier.fromNamespaceAndPath(XxsxEasyAutocrafting.MOD_ID, "jei_plugin");

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new TerminalTransferHandler(), RecipeTypes.CRAFTING);
    }

    private static final class TerminalTransferHandler
        implements IRecipeTransferHandler<AutocraftingTerminalMenu, RecipeHolder<CraftingRecipe>> {

        @Override
        public Class<? extends AutocraftingTerminalMenu> getContainerClass() {
            return AutocraftingTerminalMenu.class;
        }

        @Override
        public Optional<MenuType<AutocraftingTerminalMenu>> getMenuType() {
            return Optional.of(ModMenus.AUTOCRAFTING_TERMINAL.get());
        }

        @Override
        public IRecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
            return RecipeTypes.CRAFTING;
        }

        @Override
        public @Nullable IRecipeTransferError transferRecipe(AutocraftingTerminalMenu container,
                                                             RecipeHolder<CraftingRecipe> recipe,
                                                             IRecipeSlotsView recipeSlots,
                                                             Player player,
                                                             boolean maxTransfer,
                                                             boolean doTransfer) {
            if (doTransfer) {
                ClientPacketDistributor.sendToServer(new JeiTransferPayload(
                    container.containerId,
                    recipe.id().identifier().toString(),
                    maxTransfer
                ));
            }
            return null;
        }
    }
}
