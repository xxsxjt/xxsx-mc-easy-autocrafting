package com.xxsx.easyautocrafting.engine;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StorageAndHostCatalogTest {
    @Test
    void storageListingOrdersStoredByCountThenCraftableAlphabetically() {
        List<StorageListing.Entry> list = StorageListing.build(
            Map.of("mc:cobblestone", 128, "mc:iron_ingot", 32),
            Set.of("mc:iron_ingot", "mc:chest", "mc:anvil"),
            "",
            Map.of()
        );
        assertEquals(4, list.size());
        assertEquals("mc:cobblestone", list.get(0).itemId());
        assertEquals(128, list.get(0).storedCount());
        assertFalse(list.get(0).craftable());
        assertEquals("mc:iron_ingot", list.get(1).itemId());
        assertTrue(list.get(1).craftable());
        assertEquals("mc:anvil", list.get(2).itemId());
        assertEquals(0, list.get(2).storedCount());
        assertEquals("mc:chest", list.get(3).itemId());
    }

    @Test
    void storageListingFiltersByDisplayNameAndItemId() {
        List<StorageListing.Entry> list = StorageListing.build(
            Map.of("mc:iron_ingot", 16, "mc:gold_ingot", 8),
            Set.of("mc:iron_pickaxe"),
            "铁",
            Map.of("mc:iron_ingot", "铁锭", "mc:gold_ingot", "金锭", "mc:iron_pickaxe", "铁镐")
        );
        assertEquals(2, list.size());
        assertEquals("mc:iron_ingot", list.get(0).itemId());
        assertEquals("mc:iron_pickaxe", list.get(1).itemId());
    }

    @Test
    void recognizesAllSupportedStorageTerminalHostsIncludingVoidVault() {
        assertTrue(TerminalHostCatalog.isKnownStorageHost("templenihility:nihility_vault"));
        assertEquals(TerminalHostCatalog.HostFamily.TEMPLE_VOID_VAULT,
            TerminalHostCatalog.classifyHost("templenihility:nihility_vault"));

        assertTrue(TerminalHostCatalog.isKnownStorageHost("ae2:interface"));
        assertTrue(TerminalHostCatalog.isKnownStorageHost("ae2:pattern_provider"));
        assertTrue(TerminalHostCatalog.isKnownStorageHost("refinedstorage:crafting_grid"));
        assertTrue(TerminalHostCatalog.isKnownStorageHost("refinedstorage:controller"));
        assertTrue(TerminalHostCatalog.isKnownStorageHost("toms_storage:ts.storage_terminal"));
        assertTrue(TerminalHostCatalog.isKnownStorageHost("storagenetwork:master"));
        assertTrue(TerminalHostCatalog.isKnownStorageHost("sophisticatedstorage:controller"));
        assertTrue(TerminalHostCatalog.isKnownStorageHost("functionalstorage:storage_controller"));
        assertFalse(TerminalHostCatalog.isKnownStorageHost("minecraft:dirt"));
    }

    @Test
    void detectsVanillaAndModdedCraftingStationsIncludingArtisanWorktables() {
        assertEquals(Optional.of(StationType.CRAFTING), TerminalHostCatalog.detectCraftingStation("minecraft:crafting_table"));
        assertEquals(Optional.of(StationType.STONECUTTING), TerminalHostCatalog.detectCraftingStation("minecraft:stonecutter"));
        assertEquals(Optional.of(StationType.SMITHING), TerminalHostCatalog.detectCraftingStation("minecraft:smithing_table"));
        assertEquals(Optional.of(StationType.SMELTING), TerminalHostCatalog.detectCraftingStation("minecraft:furnace"));
        assertEquals(Optional.of(StationType.BLASTING), TerminalHostCatalog.detectCraftingStation("minecraft:blast_furnace"));
        assertEquals(Optional.of(StationType.SMOKING), TerminalHostCatalog.detectCraftingStation("minecraft:smoker"));
        assertEquals(Optional.of(StationType.ARTISAN_WORKTABLE),
            TerminalHostCatalog.detectCraftingStation("artisanworktables:worktable_blacksmith"));
        assertEquals(Optional.empty(), TerminalHostCatalog.detectCraftingStation("minecraft:stone"));
    }

    @Test
    void validatesSameDimension64BlockBindRange() {
        assertTrue(TerminalHostCatalog.isWithinBindRange("minecraft:overworld", 0, 64, 0,
            "minecraft:overworld", 64, 64, 0));
        assertFalse(TerminalHostCatalog.isWithinBindRange("minecraft:overworld", 0, 64, 0,
            "minecraft:overworld", 65, 64, 0));
        assertFalse(TerminalHostCatalog.isWithinBindRange("minecraft:overworld", 0, 64, 0,
            "minecraft:the_nether", 0, 64, 0));
    }

    @Test
    void storedOnlyListingNeverFloodsEmptyStorageWithZeroStockRecipes() {
        List<StorageListing.Entry> empty = StorageListing.buildStoredOnly(
            Map.of(), Set.of("minecraft:stick", "minecraft:chest", "minecraft:piston"), "", Map.of());
        assertTrue(empty.isEmpty());

        List<StorageListing.Entry> withStock = StorageListing.buildStoredOnly(
            Map.of("minecraft:iron_ingot", 32, "minecraft:stick", 4),
            Set.of("minecraft:stick", "minecraft:iron_pickaxe"),
            "", Map.of());
        assertEquals(2, withStock.size());
        assertEquals("minecraft:iron_ingot", withStock.get(0).itemId());
        assertFalse(withStock.get(0).craftable());
        assertEquals("minecraft:stick", withStock.get(1).itemId());
        assertTrue(withStock.get(1).craftable());
    }
}
