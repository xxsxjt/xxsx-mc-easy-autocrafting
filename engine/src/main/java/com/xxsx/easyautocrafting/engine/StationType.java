package com.xxsx.easyautocrafting.engine;

/**
 * Supported crafting stations that can participate in recursive autocrafting trees.
 */
public enum StationType {
    CRAFTING("crafting_table"),
    STONECUTTING("stonecutter"),
    SMITHING("smithing_table"),
    SMELTING("furnace"),
    BLASTING("blast_furnace"),
    SMOKING("smoker"),
    ARTISAN_WORKTABLE("artisan_worktable");

    private final String key;

    StationType(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
