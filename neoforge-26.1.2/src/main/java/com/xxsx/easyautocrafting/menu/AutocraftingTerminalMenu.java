package com.xxsx.easyautocrafting.menu;

import com.xxsx.easyautocrafting.blockentity.AutocraftingTerminalBlockEntity;
import com.xxsx.easyautocrafting.crafting.AutocraftingService;
import com.xxsx.easyautocrafting.crafting.StationRecipeCatalog;
import com.xxsx.easyautocrafting.engine.StationType;
import com.xxsx.easyautocrafting.engine.StorageListing;
import com.xxsx.easyautocrafting.engine.TerminalHostCatalog;
import com.xxsx.easyautocrafting.init.ModMenus;
import com.xxsx.easyautocrafting.network.ModNetwork;
import com.xxsx.easyautocrafting.network.TerminalActionPayload;
import com.xxsx.easyautocrafting.network.TerminalSyncPayload;
import com.xxsx.easyautocrafting.storage.ContainerNetwork;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.jspecify.annotations.Nullable;

public final class AutocraftingTerminalMenu extends AbstractContainerMenu {
    public static final int RESULT_SLOT_INDEX = 0;
    public static final int CRAFT_GRID_START = 1;
    public static final int CRAFT_GRID_END = 10;
    public static final int PLAYER_INV_START = 10;
    public static final int PLAYER_INV_END = 46;

    private final @Nullable ServerLevel serverLevel;
    private final BlockPos originPos;
    private final @Nullable AutocraftingTerminalBlockEntity terminalBe;
    private final String hostLabel;
    private final String hostBlockId;

    private final CraftingContainer craftSlots;
    private final ResultContainer resultSlots = new ResultContainer();
    private final Player player;

    private String searchQuery = "";
    private int scrollRow = 0;
    private int totalRows = 0;
    private boolean directCraftMode = true; // Default: JEI [+] directly executes recursive crafting tree!
    private @Nullable StationRecipeCatalog cachedCatalog;
    private EnumSet<StationType> cachedStations = EnumSet.of(StationType.CRAFTING);
    private List<StorageListing.Entry> lastEntries = List.of();

    private TerminalSyncPayload clientSnapshot = new TerminalSyncPayload(0, 0, 0, 1, 0, "", true, List.of(), Map.of());

    public AutocraftingTerminalMenu(int containerId, Inventory playerInv, FriendlyByteBuf extraData) {
        this(containerId, playerInv, null, extraData.readBlockPos(), null, extraData.readUtf(64), "");
    }

    public AutocraftingTerminalMenu(int containerId, Inventory playerInv, @Nullable ServerLevel serverLevel,
                                    BlockPos originPos, @Nullable AutocraftingTerminalBlockEntity terminalBe,
                                    String hostLabel, String hostBlockId) {
        super(ModMenus.AUTOCRAFTING_TERMINAL.get(), containerId);
        this.serverLevel = serverLevel;
        this.originPos = originPos.immutable();
        this.terminalBe = terminalBe;
        this.hostLabel = hostLabel == null ? "" : hostLabel;
        this.hostBlockId = hostBlockId == null ? "" : hostBlockId;
        this.player = playerInv.player;

        this.craftSlots = new TransientCraftingContainer(this, 3, 3);
        if (terminalBe != null) {
            for (int i = 0; i < 9; i++) {
                this.craftSlots.setItem(i, terminalBe.getCraftingGrid().get(i).copy());
            }
        }

        addSlot(new ResultSlot(playerInv.player, this.craftSlots, this.resultSlots, 0,
            AutocraftingTerminalLayout.CRAFT_RESULT_X, AutocraftingTerminalLayout.CRAFT_RESULT_Y));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(this.craftSlots, col + row * 3,
                    AutocraftingTerminalLayout.CRAFT_GRID_X + col * AutocraftingTerminalLayout.SLOT_STEP,
                    AutocraftingTerminalLayout.CRAFT_GRID_Y + row * AutocraftingTerminalLayout.SLOT_STEP));
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9,
                    AutocraftingTerminalLayout.PLAYER_INV_X + col * AutocraftingTerminalLayout.SLOT_STEP,
                    AutocraftingTerminalLayout.PLAYER_INV_Y + row * AutocraftingTerminalLayout.SLOT_STEP));
            }
        }

        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col,
                AutocraftingTerminalLayout.HOTBAR_X + col * AutocraftingTerminalLayout.SLOT_STEP,
                AutocraftingTerminalLayout.HOTBAR_Y));
        }

        if (serverLevel != null && player instanceof ServerPlayer sp) {
            updateCraftingResult();
            syncToClient(sp);
        }
    }

    public void applyClientSync(TerminalSyncPayload payload) {
        if (payload.containerId() == this.containerId) {
            this.clientSnapshot = payload;
            this.directCraftMode = payload.directCraftMode();
        }
    }

    public TerminalSyncPayload getClientSnapshot() {
        return clientSnapshot;
    }

    public boolean isDirectCraftMode() {
        return clientSnapshot.directCraftMode();
    }

    public String getHostLabel() {
        return clientSnapshot.hostLabel().isEmpty() ? hostLabel : clientSnapshot.hostLabel();
    }

    @Override
    public boolean stillValid(Player p) {
        if (serverLevel == null) {
            return true;
        }
        String dim = serverLevel.dimension().identifier().toString();
        return serverLevel.isLoaded(originPos) && TerminalHostCatalog.isWithinBindRange(
            dim, p.getX(), p.getY(), p.getZ(),
            dim, originPos.getX() + 0.5, originPos.getY() + 0.5, originPos.getZ() + 0.5);
    }

    @Override
    public void slotsChanged(Container container) {
        super.slotsChanged(container);
        if (container == this.craftSlots) {
            persistCraftingGrid();
            updateCraftingResult();
        }
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        if (terminalBe != null) {
            persistCraftingGrid();
        } else if (!p.level().isClientSide()) {
            this.clearContainer(p, this.craftSlots);
        }
    }

    private void persistCraftingGrid() {
        if (terminalBe != null) {
            for (int i = 0; i < 9; i++) {
                terminalBe.getCraftingGrid().set(i, craftSlots.getItem(i).copy());
            }
            terminalBe.setChanged();
        }
    }

    private void updateCraftingResult() {
        if (serverLevel == null) {
            return;
        }
        CraftingInput input = craftSlots.asCraftInput();
        Optional<RecipeHolder<CraftingRecipe>> match = serverLevel.recipeAccess()
            .getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
        if (match.isPresent()) {
            ItemStack result = match.get().value().assemble(input);
            resultSlots.setRecipeUsed(match.get());
            resultSlots.setItem(0, result);
        } else {
            resultSlots.setItem(0, ItemStack.EMPTY);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();

        if (index == RESULT_SLOT_INDEX) {
            if (!moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
            slot.onQuickCraft(stack, copy);
        } else if (index >= CRAFT_GRID_START && index < CRAFT_GRID_END) {
            if (serverLevel != null) {
                ContainerNetwork net = ContainerNetwork.scan(serverLevel, originPos);
                ItemStack rem = net.insertItem(stack, false);
                if (rem.getCount() < stack.getCount()) {
                    slot.set(rem);
                    if (p instanceof ServerPlayer sp) {
                        syncToClient(sp);
                    }
                    return copy;
                }
            }
            if (!moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, false)) {
                return ItemStack.EMPTY;
            }
        } else if (index >= PLAYER_INV_START && index < PLAYER_INV_END) {
            if (serverLevel != null) {
                ContainerNetwork net = ContainerNetwork.scan(serverLevel, originPos);
                ItemStack rem = net.insertItem(stack, false);
                if (rem.getCount() < stack.getCount()) {
                    slot.set(rem);
                    if (p instanceof ServerPlayer sp) {
                        syncToClient(sp);
                    }
                    return copy;
                }
            }
            if (!moveItemStackTo(stack, CRAFT_GRID_START, CRAFT_GRID_END, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == copy.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(p, stack);
        if (p instanceof ServerPlayer sp) {
            syncToClient(sp);
        }
        return copy;
    }

    public void setSearchQuery(String query) {
        this.searchQuery = query == null ? "" : query.trim();
        this.scrollRow = 0;
        if (player instanceof ServerPlayer sp) {
            syncToClient(sp);
        }
    }

    public void handleClientAction(ServerPlayer sp, TerminalActionPayload action) {
        if (serverLevel == null) {
            return;
        }
        ContainerNetwork network = ContainerNetwork.scan(serverLevel, originPos);
        ensureCatalog(network);

        switch (action.actionType()) {
            case TerminalActionPayload.ACTION_SCROLL -> {
                int maxScroll = Math.max(0, totalRows - AutocraftingTerminalLayout.STORAGE_ROWS);
                scrollRow = Math.max(0, Math.min(maxScroll, scrollRow + action.button()));
                syncToClient(sp, network);
            }
            case TerminalActionPayload.ACTION_CLEAR_GRID -> {
                clearCraftingGrid(sp, network);
                syncToClient(sp, network);
            }
            case TerminalActionPayload.ACTION_TOGGLE_JEI_MODE -> {
                directCraftMode = !directCraftMode;
                syncToClient(sp, network);
            }
            case TerminalActionPayload.ACTION_CLICK_ENTRY -> {
                handleStorageEntryClick(sp, network, action.itemId(), action.button(), action.shiftDown());
                syncToClient(sp, network);
            }
            default -> {
            }
        }
    }

    private void handleStorageEntryClick(ServerPlayer sp, ContainerNetwork network,
                                         String itemId, int button, boolean shiftDown) {
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            if (button == 1) {
                ItemStack single = carried.copyWithCount(1);
                ItemStack rem = network.insertItem(single, false);
                if (rem.isEmpty()) {
                    carried.shrink(1);
                    setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                }
            } else {
                ItemStack rem = network.insertItem(carried, false);
                setCarried(rem);
            }
            return;
        }

        if (itemId == null || itemId.isEmpty()) {
            return;
        }
        Identifier id = Identifier.tryParse(itemId);
        if (id == null) {
            return;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null) {
            return;
        }

        // Shift+Right-click on a stored craftable item -> recursively craft 1 more!
        if (shiftDown && button == 1) {
            AutocraftingService.craft(sp, serverLevel, network, cachedCatalog, itemId, 1, false);
            return;
        }

        int want = button == 1 ? 1 : item.getDefaultMaxStackSize();
        ItemStack extracted = network.extractItem(item, want, false);
        if (extracted.isEmpty()) {
            return;
        }
        if (shiftDown) {
            if (!sp.getInventory().add(extracted)) {
                ItemStack rem = network.insertItem(extracted, false);
                if (!rem.isEmpty()) {
                    sp.drop(rem, false);
                }
            }
        } else {
            setCarried(extracted);
        }
    }

    private void clearCraftingGrid(ServerPlayer sp, ContainerNetwork network) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = craftSlots.getItem(i);
            if (!s.isEmpty()) {
                ItemStack rem = network.insertItem(s, false);
                if (!rem.isEmpty()) {
                    if (!sp.getInventory().add(rem)) {
                        craftSlots.setItem(i, rem);
                        continue;
                    }
                }
                craftSlots.setItem(i, ItemStack.EMPTY);
            }
        }
        persistCraftingGrid();
        updateCraftingResult();
    }

    /**
     * AE2-style JEI [+] handler:
     * - In Direct Craft Mode (default) OR for non-3x3 stations (Stonecutter, Smithing, Furnace, Artisan):
     *   immediately executes the full recursive crafting tree (click = 1, Shift+click = batch up to 64).
     * - In Fill Grid Mode for 3x3 Crafting recipes:
     *   fills the 3x3 grid from storage/inventory, automatically recursively autocrafting any missing
     *   intermediate ingredients along the way!
     */
    public void handleJeiRecipeTransfer(ServerPlayer sp, String recipeId, String outputItemId, boolean maxTransfer) {
        if (serverLevel == null) {
            return;
        }
        ContainerNetwork network = ContainerNetwork.scan(serverLevel, originPos);
        ensureCatalog(network);

        RecipeHolder<CraftingRecipe> craftingTarget = findCraftingRecipe(recipeId);
        String resolvedOutput = outputItemId != null && !outputItemId.isBlank()
            ? outputItemId
            : resolveOutputFromCatalog(recipeId);

        // Mode 1: Direct recursive autocraft (default!) OR non-3x3 station recipe (Stonecutter/Smithing/Furnace/Artisan)
        if (directCraftMode || craftingTarget == null) {
            if (resolvedOutput != null && !resolvedOutput.isBlank()) {
                int targetCount = maxTransfer ? 64 : 1;
                AutocraftingService.craft(sp, serverLevel, network, cachedCatalog, resolvedOutput, targetCount, maxTransfer);
            }
            syncToClient(sp, network);
            return;
        }

        // Mode 2: AE2 Smart Fill Grid (recursively crafts missing intermediates before placing into 3x3 grid!)
        clearCraftingGrid(sp, network);
        CraftingRecipe recipe = craftingTarget.value();
        int passes = maxTransfer ? 64 : 1;
        for (int p = 0; p < passes; p++) {
            if (!fillOneRecipePassWithAutocraft(sp, network, recipe)) {
                break;
            }
        }
        persistCraftingGrid();
        updateCraftingResult();
        syncToClient(sp, network);
    }

    private @Nullable RecipeHolder<CraftingRecipe> findCraftingRecipe(String recipeId) {
        if (serverLevel == null || recipeId == null || recipeId.isBlank()) {
            return null;
        }
        Identifier id = Identifier.tryParse(recipeId);
        if (id == null) {
            return null;
        }
        for (RecipeHolder<CraftingRecipe> holder : serverLevel.recipeAccess().recipeMap().byType(RecipeType.CRAFTING)) {
            if (holder.id().identifier().equals(id)) {
                return holder;
            }
        }
        return null;
    }

    private @Nullable String resolveOutputFromCatalog(String recipeId) {
        if (cachedCatalog == null || recipeId == null || recipeId.isBlank()) {
            return null;
        }
        var live = cachedCatalog.lookup(recipeId);
        return live != null ? live.spec().outputItem() : null;
    }

    private boolean fillOneRecipePassWithAutocraft(ServerPlayer sp, ContainerNetwork network, CraftingRecipe recipe) {
        List<Optional<Ingredient>> slotIngredients = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            slotIngredients.add(Optional.empty());
        }
        if (recipe instanceof ShapedRecipe shaped) {
            int w = shaped.getWidth();
            int h = shaped.getHeight();
            List<Optional<Ingredient>> raw = shaped.getIngredients();
            for (int r = 0; r < h && r < 3; r++) {
                for (int c = 0; c < w && c < 3; c++) {
                    int src = r * w + c;
                    if (src < raw.size()) {
                        slotIngredients.set(r * 3 + c, raw.get(src));
                    }
                }
            }
        } else if (recipe instanceof ShapelessRecipe shapeless) {
            List<Ingredient> raw = shapeless.placementInfo().ingredients();
            for (int i = 0; i < raw.size() && i < 9; i++) {
                slotIngredients.set(i, Optional.of(raw.get(i)));
            }
        } else {
            return false;
        }

        ItemStack[] pulled = new ItemStack[9];
        for (int i = 0; i < 9; i++) {
            pulled[i] = ItemStack.EMPTY;
            Optional<Ingredient> opt = slotIngredients.get(i);
            if (opt.isEmpty() || opt.get().isEmpty()) {
                continue;
            }
            ItemStack existing = craftSlots.getItem(i);
            if (!existing.isEmpty() && existing.getCount() >= existing.getMaxStackSize()) {
                return rollbackPass(sp, network, pulled);
            }
            ItemStack found = pullMatchingIngredient(sp, network, opt.get(), existing);
            if (found.isEmpty() && cachedCatalog != null) {
                // AE2-style smart fallback: recursively craft the missing intermediate ingredient!
                for (var it = opt.get().items().iterator(); it.hasNext(); ) {
                    Item candidate = it.next().value();
                    String candKey = BuiltInRegistries.ITEM.getKey(candidate).toString();
                    if (AutocraftingService.craft(sp, serverLevel, network, cachedCatalog, candKey, 1, false)) {
                        found = pullMatchingIngredient(sp, network, opt.get(), existing);
                        if (!found.isEmpty()) {
                            break;
                        }
                    }
                }
            }
            if (found.isEmpty()) {
                return rollbackPass(sp, network, pulled);
            }
            pulled[i] = found;
        }

        for (int i = 0; i < 9; i++) {
            if (pulled[i].isEmpty()) {
                continue;
            }
            ItemStack existing = craftSlots.getItem(i);
            if (existing.isEmpty()) {
                craftSlots.setItem(i, pulled[i]);
            } else {
                existing.grow(pulled[i].getCount());
            }
        }
        return true;
    }

    private ItemStack pullMatchingIngredient(ServerPlayer sp, ContainerNetwork network,
                                             Ingredient ingredient, ItemStack preferred) {
        if (!preferred.isEmpty()) {
            ItemStack fromNet = network.extractItem(preferred.getItem(), 1, false);
            if (!fromNet.isEmpty() && ItemStack.isSameItemSameComponents(preferred, fromNet)) {
                return fromNet;
            }
            if (!fromNet.isEmpty()) {
                network.insertItem(fromNet, false);
            }
        }
        for (var it = ingredient.items().iterator(); it.hasNext(); ) {
            Item candidate = it.next().value();
            ItemStack fromNet = network.extractItem(candidate, 1, false);
            if (!fromNet.isEmpty()) {
                return fromNet;
            }
            for (int i = 0; i < 36; i++) {
                ItemStack inv = sp.getInventory().getItem(i);
                if (!inv.isEmpty() && inv.getItem() == candidate) {
                    ItemStack taken = inv.split(1);
                    if (inv.isEmpty()) {
                        sp.getInventory().setItem(i, ItemStack.EMPTY);
                    }
                    return taken;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private boolean rollbackPass(ServerPlayer sp, ContainerNetwork network, ItemStack[] pulled) {
        for (ItemStack s : pulled) {
            if (s != null && !s.isEmpty()) {
                ItemStack rem = network.insertItem(s, false);
                if (!rem.isEmpty()) {
                    sp.getInventory().add(rem);
                }
            }
        }
        return false;
    }

    private void ensureCatalog(ContainerNetwork network) {
        EnumSet<StationType> stations = network.detectedStations();
        if (cachedCatalog == null || !stations.equals(cachedStations)) {
            cachedStations = stations;
            cachedCatalog = StationRecipeCatalog.build(serverLevel, stations);
        }
    }

    public void syncToClient(ServerPlayer sp) {
        if (serverLevel == null) {
            return;
        }
        ContainerNetwork network = ContainerNetwork.scan(serverLevel, originPos);
        syncToClient(sp, network);
    }

    private void syncToClient(ServerPlayer sp, ContainerNetwork network) {
        ensureCatalog(network);
        Map<String, Integer> stored = network.snapshotItemCounts();
        Set<String> craftable = new HashSet<>();
        for (var spec : cachedCatalog.specs()) {
            craftable.add(spec.outputItem());
        }

        Map<String, String> displayNames = new HashMap<>();
        for (String key : stored.keySet()) {
            displayNames.put(key, resolveDisplayName(key));
        }

        // AE2-style: ONLY display physically stored items in the storage viewport!
        // Autocrafting is triggered directly from JEI [+] (or Shift+Right-Click on stored craftable items).
        lastEntries = StorageListing.buildStoredOnly(stored, craftable, searchQuery, displayNames);
        totalRows = (lastEntries.size() + AutocraftingTerminalLayout.STORAGE_COLS - 1)
            / AutocraftingTerminalLayout.STORAGE_COLS;
        int maxScroll = Math.max(0, totalRows - AutocraftingTerminalLayout.STORAGE_ROWS);
        scrollRow = Math.max(0, Math.min(maxScroll, scrollRow));

        int startIdx = scrollRow * AutocraftingTerminalLayout.STORAGE_COLS;
        int endIdx = Math.min(lastEntries.size(), startIdx + AutocraftingTerminalLayout.STORAGE_VISIBLE);
        List<TerminalSyncPayload.VisibleEntry> page = new ArrayList<>(Math.max(0, endIdx - startIdx));
        for (int i = startIdx; i < endIdx; i++) {
            StorageListing.Entry e = lastEntries.get(i);
            page.add(new TerminalSyncPayload.VisibleEntry(e.itemId(), e.storedCount(), e.craftable()));
        }

        int mask = 0;
        for (StationType st : cachedStations) {
            mask |= (1 << st.ordinal());
        }

        ModNetwork.sendSync(sp, new TerminalSyncPayload(
            this.containerId,
            this.scrollRow,
            this.totalRows,
            mask,
            network.connectedStorageCount(),
            shortHostBadge(network.connectedStorageCount()),
            this.directCraftMode,
            page,
            stored
        ));
    }

    private String shortHostBadge(int count) {
        TerminalHostCatalog.HostFamily family = TerminalHostCatalog.classifyHost(hostBlockId);
        return switch (family) {
            case TEMPLE_VOID_VAULT -> "VAULT";
            case AE2 -> "AE2";
            case REFINED_STORAGE -> "RS";
            case TOMS_STORAGE -> "TOMS";
            case SOPHISTICATED_STORAGE, FUNCTIONAL_STORAGE -> "DRAWER";
            default -> count + "x";
        };
    }

    private static String resolveDisplayName(String itemKey) {
        Identifier id = Identifier.tryParse(itemKey);
        if (id == null) {
            return itemKey;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item != null ? new ItemStack(item).getHoverName().getString() : itemKey;
    }
}
