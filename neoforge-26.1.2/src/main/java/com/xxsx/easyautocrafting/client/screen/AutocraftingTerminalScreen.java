package com.xxsx.easyautocrafting.client.screen;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.engine.StationType;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalLayout;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import com.xxsx.easyautocrafting.network.TerminalActionPayload;
import com.xxsx.easyautocrafting.network.TerminalSearchPayload;
import com.xxsx.easyautocrafting.network.TerminalSyncPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class AutocraftingTerminalScreen extends AbstractContainerScreen<AutocraftingTerminalMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        XxsxEasyAutocrafting.MOD_ID, "textures/gui/autocrafting_terminal.png");

    private static final StationChip[] STATION_CHIPS = {
        new StationChip("C", "station.xxsx_easy_autocrafting.crafting", 0xFF34D399,
            1 << StationType.CRAFTING.ordinal()),
        new StationChip("S", "station.xxsx_easy_autocrafting.stonecutter", 0xFF94A3B8,
            1 << StationType.STONECUTTING.ordinal()),
        new StationChip("M", "station.xxsx_easy_autocrafting.smithing", 0xFFFBBF24,
            1 << StationType.SMITHING.ordinal()),
        new StationChip("F", "station.xxsx_easy_autocrafting.furnace", 0xFFFB923C,
            (1 << StationType.SMELTING.ordinal()) | (1 << StationType.BLASTING.ordinal()) | (1 << StationType.SMOKING.ordinal())),
        new StationChip("A", "station.xxsx_easy_autocrafting.artisan", 0xFF38BDF8,
            1 << StationType.ARTISAN_WORKTABLE.ordinal())
    };

    private record StationChip(String letter, String langKey, int activeColor, int mask) {
    }

    private EditBox searchBox;
    private Button modeButton;
    private String pendingSearch = "";
    private int searchSyncDelay = -1;
    private boolean syncingSearch;

    public AutocraftingTerminalScreen(AutocraftingTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, AutocraftingTerminalLayout.IMAGE_WIDTH, AutocraftingTerminalLayout.IMAGE_HEIGHT);
        this.titleLabelX = AutocraftingTerminalLayout.TITLE_X;
        this.titleLabelY = AutocraftingTerminalLayout.TITLE_Y;
        this.inventoryLabelX = AutocraftingTerminalLayout.INV_LABEL_X;
        this.inventoryLabelY = AutocraftingTerminalLayout.INV_LABEL_Y;
    }

    @Override
    protected void init() {
        super.init();
        searchBox = new EditBox(font,
            leftPos + AutocraftingTerminalLayout.SEARCH_X,
            topPos + AutocraftingTerminalLayout.SEARCH_Y,
            AutocraftingTerminalLayout.SEARCH_WIDTH,
            AutocraftingTerminalLayout.SEARCH_HEIGHT,
            Component.translatable("screen.xxsx_easy_autocrafting.search"));
        searchBox.setMaxLength(64);
        searchBox.setHint(Component.translatable("screen.xxsx_easy_autocrafting.search_hint"));
        searchBox.setValue(pendingSearch);
        searchBox.setResponder(val -> {
            if (!syncingSearch) {
                pendingSearch = val;
                searchSyncDelay = 3;
            }
        });
        addRenderableWidget(searchBox);

        addRenderableWidget(Button.builder(Component.literal("x"), b -> {
                syncingSearch = true;
                searchBox.setValue("");
                syncingSearch = false;
                pendingSearch = "";
                searchSyncDelay = -1;
                ClientPacketDistributor.sendToServer(new TerminalSearchPayload(menu.containerId, ""));
            })
            .bounds(leftPos + AutocraftingTerminalLayout.CLEAR_SEARCH_X,
                topPos + AutocraftingTerminalLayout.CLEAR_SEARCH_Y,
                AutocraftingTerminalLayout.CLEAR_SEARCH_W,
                AutocraftingTerminalLayout.CLEAR_SEARCH_H)
            .tooltip(Tooltip.create(Component.translatable("screen.xxsx_easy_autocrafting.clear_search")))
            .build());

        addRenderableWidget(Button.builder(Component.literal("C"), b ->
                ClientPacketDistributor.sendToServer(new TerminalActionPayload(
                    menu.containerId, TerminalActionPayload.ACTION_CLEAR_GRID, "", 0, false)))
            .bounds(leftPos + AutocraftingTerminalLayout.CLEAR_GRID_X,
                topPos + AutocraftingTerminalLayout.CLEAR_GRID_Y,
                AutocraftingTerminalLayout.CLEAR_GRID_SIZE,
                AutocraftingTerminalLayout.CLEAR_GRID_SIZE)
            .tooltip(Tooltip.create(Component.translatable("screen.xxsx_easy_autocrafting.clear_grid")))
            .build());

        modeButton = addRenderableWidget(Button.builder(modeLabel(), b ->
                ClientPacketDistributor.sendToServer(new TerminalActionPayload(
                    menu.containerId, TerminalActionPayload.ACTION_TOGGLE_JEI_MODE, "", 0, false)))
            .bounds(leftPos + AutocraftingTerminalLayout.MODE_BUTTON_X,
                topPos + AutocraftingTerminalLayout.MODE_BUTTON_Y,
                AutocraftingTerminalLayout.MODE_BUTTON_W,
                AutocraftingTerminalLayout.MODE_BUTTON_H)
            .tooltip(Tooltip.create(modeTooltip()))
            .build());

        addRenderableWidget(Button.builder(Component.literal("?"), b -> {})
            .bounds(leftPos + AutocraftingTerminalLayout.HELP_BUTTON_X,
                topPos + AutocraftingTerminalLayout.HELP_BUTTON_Y,
                AutocraftingTerminalLayout.HELP_BUTTON_SIZE,
                AutocraftingTerminalLayout.HELP_BUTTON_SIZE)
            .tooltip(Tooltip.create(Component.translatable("screen.xxsx_easy_autocrafting.help_tooltip")))
            .build());
    }

    private Component modeLabel() {
        return Component.translatable(menu.isDirectCraftMode()
            ? "screen.xxsx_easy_autocrafting.mode_direct"
            : "screen.xxsx_easy_autocrafting.mode_fill");
    }

    private Component modeTooltip() {
        return Component.translatable(menu.isDirectCraftMode()
            ? "screen.xxsx_easy_autocrafting.mode_direct_tip"
            : "screen.xxsx_easy_autocrafting.mode_fill_tip");
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (searchSyncDelay >= 0 && --searchSyncDelay <= 0) {
            searchSyncDelay = -1;
            ClientPacketDistributor.sendToServer(new TerminalSearchPayload(menu.containerId, pendingSearch));
        }
        if (modeButton != null) {
            modeButton.setMessage(modeLabel());
            modeButton.setTooltip(Tooltip.create(modeTooltip()));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0, 0,
            imageWidth, imageHeight, 256, 256);
        drawStationChips(graphics);
        drawUnifiedStorageItems(graphics, mouseX, mouseY);
        drawScrollbar(graphics);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, Component.translatable("screen.xxsx_easy_autocrafting.title_short"),
            titleLabelX, titleLabelY, 0xFFE6F4F1, false);

        TerminalSyncPayload snap = menu.getClientSnapshot();
        String hostTag = snap.hostLabel().isEmpty() ? "NET" : snap.hostLabel();
        int hostX = 145 + Math.max(2, (42 - font.width(hostTag)) / 2);
        graphics.text(font, Component.literal(hostTag),
            hostX, AutocraftingTerminalLayout.HOST_STATUS_Y, 0xFF5EEAD4, false);

        if (snap.entries().isEmpty()) {
            Component hint1 = Component.translatable(pendingSearch.isBlank()
                ? "screen.xxsx_easy_autocrafting.empty_line1"
                : "screen.xxsx_easy_autocrafting.empty_search");
            int hx1 = AutocraftingTerminalLayout.STORAGE_X + Math.max(0, (162 - font.width(hint1)) / 2);
            graphics.text(font, hint1, hx1, AutocraftingTerminalLayout.STORAGE_Y + 14, 0xFF64748B, false);
            if (pendingSearch.isBlank()) {
                Component hint2 = Component.translatable("screen.xxsx_easy_autocrafting.empty_line2");
                int hx2 = AutocraftingTerminalLayout.STORAGE_X + Math.max(0, (162 - font.width(hint2)) / 2);
                graphics.text(font, hint2, hx2, AutocraftingTerminalLayout.STORAGE_Y + 28, 0xFF5EEAD4, false);
            }
        }

        graphics.text(font, Component.translatable("screen.xxsx_easy_autocrafting.crafting_label"),
            AutocraftingTerminalLayout.CRAFT_LABEL_X, AutocraftingTerminalLayout.CRAFT_LABEL_Y, 0xFF94B8C4, false);

        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF94B8C4, false);
        drawHoverTooltips(graphics, mouseX, mouseY);
    }

    private void drawStationChips(GuiGraphicsExtractor graphics) {
        int mask = menu.getClientSnapshot().stationMask();
        for (int i = 0; i < STATION_CHIPS.length; i++) {
            StationChip chip = STATION_CHIPS[i];
            int x = leftPos + AutocraftingTerminalLayout.STATION_BAR_X
                + i * (AutocraftingTerminalLayout.STATION_CHIP_SIZE + AutocraftingTerminalLayout.STATION_CHIP_GAP);
            int y = topPos + AutocraftingTerminalLayout.STATION_BAR_Y;
            boolean active = (mask & chip.mask()) != 0;
            int bg = active ? 0xFF132F35 : 0xFF141920;
            int border = active ? chip.activeColor() : 0xFF2B3440;
            int textColor = active ? chip.activeColor() : 0xFF475569;

            graphics.fill(x, y, x + 12, y + 12, border);
            graphics.fill(x + 1, y + 1, x + 11, y + 11, bg);
            graphics.text(font, chip.letter(), x + 3, y + 2, textColor, false);
        }
    }

    private void drawUnifiedStorageItems(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<TerminalSyncPayload.VisibleEntry> entries = menu.getClientSnapshot().entries();
        for (int i = 0; i < AutocraftingTerminalLayout.STORAGE_VISIBLE; i++) {
            int col = i % AutocraftingTerminalLayout.STORAGE_COLS;
            int row = i / AutocraftingTerminalLayout.STORAGE_COLS;
            int x = leftPos + AutocraftingTerminalLayout.STORAGE_X + col * AutocraftingTerminalLayout.SLOT_STEP;
            int y = topPos + AutocraftingTerminalLayout.STORAGE_Y + row * AutocraftingTerminalLayout.SLOT_STEP;

            boolean hovered = mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
            if (i < entries.size()) {
                TerminalSyncPayload.VisibleEntry entry = entries.get(i);
                ItemStack stack = stackFor(entry.itemId());
                if (!stack.isEmpty()) {
                    graphics.item(stack, x, y);
                    if (entry.storedCount() > 0) {
                        String countStr = formatCompact(entry.storedCount());
                        int cw = font.width(countStr);
                        graphics.text(font, countStr, x + 16 - cw, y + 8, 0xFFF8FAFC, true);
                    }
                    if (entry.craftable()) {
                        graphics.text(font, "+", x + 1, y, 0xFF34D399, true);
                    }
                }
            }
            if (hovered) {
                graphics.fill(x, y, x + 16, y + 16, 0x40FFFFFF);
            }
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics) {
        TerminalSyncPayload snap = menu.getClientSnapshot();
        int maxScroll = Math.max(0, snap.totalRows() - AutocraftingTerminalLayout.STORAGE_ROWS);
        int trackX = leftPos + AutocraftingTerminalLayout.SCROLL_X + 2;
        int trackY = topPos + AutocraftingTerminalLayout.SCROLL_Y + 2;
        int trackH = AutocraftingTerminalLayout.SCROLL_H - 4;
        int thumbH = maxScroll <= 0 ? trackH : Math.max(12, trackH * AutocraftingTerminalLayout.STORAGE_ROWS / Math.max(1, snap.totalRows()));
        int thumbY = maxScroll <= 0 ? trackY : trackY + (trackH - thumbH) * snap.scrollRow() / maxScroll;
        int thumbColor = maxScroll <= 0 ? 0xFF2A3644 : 0xFF2DD4BF;
        graphics.fill(trackX, thumbY, trackX + 8, thumbY + thumbH, thumbColor);
        if (maxScroll > 0) {
            graphics.fill(trackX + 1, thumbY + 1, trackX + 7, thumbY + 2, 0xFF99F6E4);
        }
    }

    private void drawHoverTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int localX = mouseX - leftPos;
        int localY = mouseY - topPos;

        int mask = menu.getClientSnapshot().stationMask();
        for (int i = 0; i < STATION_CHIPS.length; i++) {
            int cx = AutocraftingTerminalLayout.STATION_BAR_X
                + i * (AutocraftingTerminalLayout.STATION_CHIP_SIZE + AutocraftingTerminalLayout.STATION_CHIP_GAP);
            int cy = AutocraftingTerminalLayout.STATION_BAR_Y;
            if (localX >= cx && localX < cx + 12 && localY >= cy && localY < cy + 12) {
                StationChip chip = STATION_CHIPS[i];
                boolean active = (mask & chip.mask()) != 0;
                List<Component> lines = List.of(
                    Component.translatable(chip.langKey()).withStyle(active ? ChatFormatting.AQUA : ChatFormatting.GRAY),
                    Component.translatable(active
                        ? "screen.xxsx_easy_autocrafting.station_active"
                        : "screen.xxsx_easy_autocrafting.station_inactive")
                        .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
                );
                graphics.setTooltipForNextFrame(font, lines, Optional.empty(), localX, localY);
                return;
            }
        }

        int idx = storageIndexAt(mouseX, mouseY);
        List<TerminalSyncPayload.VisibleEntry> entries = menu.getClientSnapshot().entries();
        if (idx >= 0 && idx < entries.size()) {
            TerminalSyncPayload.VisibleEntry entry = entries.get(idx);
            ItemStack stack = stackFor(entry.itemId());
            if (!stack.isEmpty()) {
                List<Component> tip = new ArrayList<>();
                tip.add(stack.getHoverName());
                tip.add(Component.translatable("screen.xxsx_easy_autocrafting.tip_stored", entry.storedCount())
                    .withStyle(ChatFormatting.GRAY));
                if (entry.craftable()) {
                    tip.add(Component.translatable("screen.xxsx_easy_autocrafting.tip_craft_more")
                        .withStyle(ChatFormatting.GREEN));
                }
                graphics.setTooltipForNextFrame(font, tip, Optional.empty(), localX, localY);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int idx = storageIndexAt(event.x(), event.y());
        if (idx >= 0) {
            List<TerminalSyncPayload.VisibleEntry> entries = menu.getClientSnapshot().entries();
            String itemId = idx < entries.size() ? entries.get(idx).itemId() : "";
            boolean shiftDown = event.hasShiftDown();
            ClientPacketDistributor.sendToServer(new TerminalActionPayload(
                menu.containerId, TerminalActionPayload.ACTION_CLICK_ENTRY, itemId, event.button(), shiftDown));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int localX = (int) mouseX - leftPos;
        int localY = (int) mouseY - topPos;
        if (localX >= AutocraftingTerminalLayout.STORAGE_X
            && localX <= AutocraftingTerminalLayout.SCROLL_X + AutocraftingTerminalLayout.SCROLL_W
            && localY >= AutocraftingTerminalLayout.STORAGE_Y
            && localY <= AutocraftingTerminalLayout.STORAGE_Y + AutocraftingTerminalLayout.STORAGE_ROWS * AutocraftingTerminalLayout.SLOT_STEP) {
            int delta = scrollY > 0 ? -1 : 1;
            ClientPacketDistributor.sendToServer(new TerminalActionPayload(
                menu.containerId, TerminalActionPayload.ACTION_SCROLL, "", delta, false));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchBox != null && searchBox.isFocused()) {
            if (event.isEscape()) {
                searchBox.setFocused(false);
                return true;
            }
            if (searchBox.keyPressed(event)) {
                return true;
            }
            return true;
        }
        return super.keyPressed(event);
    }

    private int storageIndexAt(double mouseX, double mouseY) {
        int localX = (int) mouseX - leftPos;
        int localY = (int) mouseY - topPos;
        int gridW = AutocraftingTerminalLayout.STORAGE_COLS * AutocraftingTerminalLayout.SLOT_STEP;
        int gridH = AutocraftingTerminalLayout.STORAGE_ROWS * AutocraftingTerminalLayout.SLOT_STEP;
        if (localX < AutocraftingTerminalLayout.STORAGE_X || localX >= AutocraftingTerminalLayout.STORAGE_X + gridW
            || localY < AutocraftingTerminalLayout.STORAGE_Y || localY >= AutocraftingTerminalLayout.STORAGE_Y + gridH) {
            return -1;
        }
        int col = (localX - AutocraftingTerminalLayout.STORAGE_X) / AutocraftingTerminalLayout.SLOT_STEP;
        int row = (localY - AutocraftingTerminalLayout.STORAGE_Y) / AutocraftingTerminalLayout.SLOT_STEP;
        return row * AutocraftingTerminalLayout.STORAGE_COLS + col;
    }

    private static ItemStack stackFor(String itemId) {
        Identifier id = Identifier.tryParse(itemId);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item != null ? new ItemStack(item) : ItemStack.EMPTY;
    }

    private static String formatCompact(int count) {
        if (count >= 1_000_000) {
            return (count / 1_000_000) + "M";
        }
        if (count >= 10_000) {
            return (count / 1_000) + "K";
        }
        if (count >= 1_000) {
            return String.format("%.1fK", count / 1000.0);
        }
        return Integer.toString(count);
    }
}
