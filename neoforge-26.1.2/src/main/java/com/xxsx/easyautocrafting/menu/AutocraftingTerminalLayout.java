package com.xxsx.easyautocrafting.menu;

/**
 * Single source of truth for pixel coordinates shared between AutocraftingTerminalMenu,
 * AutocraftingTerminalScreen, and the generated autocrafting_terminal.png background texture.
 */
public final class AutocraftingTerminalLayout {
    public static final int IMAGE_WIDTH = 194;
    public static final int IMAGE_HEIGHT = 252;

    public static final int TITLE_X = 8;
    public static final int TITLE_Y = 6;

    // Active crafting station indicator chips (5 badges: Crafting, Stonecutter, Smithing, Furnace, Artisan)
    public static final int STATION_BAR_X = 114;
    public static final int STATION_BAR_Y = 5;
    public static final int STATION_CHIP_SIZE = 12;
    public static final int STATION_CHIP_GAP = 2;

    // Search row
    public static final int SEARCH_X = 8;
    public static final int SEARCH_Y = 20;
    public static final int SEARCH_WIDTH = 118;
    public static final int SEARCH_HEIGHT = 13;

    public static final int CLEAR_SEARCH_X = 129;
    public static final int CLEAR_SEARCH_Y = 20;
    public static final int CLEAR_SEARCH_W = 14;
    public static final int CLEAR_SEARCH_H = 13;

    public static final int HOST_STATUS_X = 147;
    public static final int HOST_STATUS_Y = 23;

    // Unified 9x3 storage + craftable viewport
    public static final int STORAGE_COLS = 9;
    public static final int STORAGE_ROWS = 3;
    public static final int STORAGE_VISIBLE = STORAGE_COLS * STORAGE_ROWS;
    public static final int STORAGE_X = 8;
    public static final int STORAGE_Y = 38;
    public static final int SLOT_STEP = 18;

    // Scrollbar
    public static final int SCROLL_X = 174;
    public static final int SCROLL_Y = 38;
    public static final int SCROLL_W = 12;
    public static final int SCROLL_H = 54;

    // Integrated 3x3 crafting grid & output
    public static final int CRAFT_LABEL_X = 8;
    public static final int CRAFT_LABEL_Y = 98;

    public static final int CLEAR_GRID_X = 12;
    public static final int CLEAR_GRID_Y = 120;
    public static final int CLEAR_GRID_SIZE = 16;

    public static final int CRAFT_GRID_X = 38;
    public static final int CRAFT_GRID_Y = 102;

    public static final int CRAFT_ARROW_X = 100;
    public static final int CRAFT_ARROW_Y = 121;

    public static final int CRAFT_RESULT_X = 130;
    public static final int CRAFT_RESULT_Y = 120;

    public static final int HELP_BUTTON_X = 164;
    public static final int HELP_BUTTON_Y = 120;
    public static final int HELP_BUTTON_SIZE = 16;

    // Player inventory & hotbar
    public static final int INV_LABEL_X = 8;
    public static final int INV_LABEL_Y = 160;
    public static final int PLAYER_INV_X = 8;
    public static final int PLAYER_INV_Y = 170;
    public static final int HOTBAR_X = 8;
    public static final int HOTBAR_Y = 228;

    private AutocraftingTerminalLayout() {
    }
}
