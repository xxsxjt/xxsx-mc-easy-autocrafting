package com.xxsx.easyautocrafting.engine;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Pure-Java registry of known storage terminal/controller hosts and crafting stations
 * across vanilla, Temple of Nihility Void Vault, AE2, Refined Storage, Tom's Simple Storage,
 * Simple Storage Network, Sophisticated/Functional Storage, and Artisan Worktables.
 */
public final class TerminalHostCatalog {
    public static final double MAX_BIND_DISTANCE = 64.0;
    public static final double MAX_BIND_DISTANCE_SQR = MAX_BIND_DISTANCE * MAX_BIND_DISTANCE;

    private static final Set<String> KNOWN_STORAGE_NAMESPACES = Set.of(
        "templenihility",
        "ae2",
        "refinedstorage",
        "toms_storage",
        "storagenetwork",
        "sophisticatedstorage",
        "functionalstorage",
        "integratedterminals",
        "xxsx_easy_autocrafting"
    );

    public enum HostFamily {
        TEMPLE_VOID_VAULT,
        AE2,
        REFINED_STORAGE,
        TOMS_STORAGE,
        STORAGE_NETWORK,
        SOPHISTICATED_STORAGE,
        FUNCTIONAL_STORAGE,
        INTEGRATED_TERMINALS,
        GENERIC_STORAGE
    }

    public static boolean isKnownStorageHost(String blockId) {
        if (blockId == null || !blockId.contains(":")) {
            return false;
        }
        String lower = blockId.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        String ns = lower.substring(0, colon);
        String path = lower.substring(colon + 1);
        if (!KNOWN_STORAGE_NAMESPACES.contains(ns)) {
            return false;
        }
        return switch (ns) {
            case "templenihility" -> path.contains("vault") || path.contains("terminal");
            case "ae2" -> path.contains("interface") || path.contains("pattern_provider")
                || path.contains("chest") || path.contains("drive")
                || path.contains("controller") || path.contains("terminal");
            case "refinedstorage" -> path.contains("grid") || path.contains("controller")
                || path.contains("interface") || path.contains("external_storage")
                || path.contains("disk_drive") || path.contains("exporter") || path.contains("importer");
            case "toms_storage" -> path.contains("terminal") || path.contains("connector")
                || path.contains("proxy") || path.contains("inventory");
            case "storagenetwork" -> path.contains("master") || path.contains("request")
                || path.contains("inventory") || path.contains("exchange") || path.contains("kabel");
            case "sophisticatedstorage", "functionalstorage" -> path.contains("controller")
                || path.contains("chest") || path.contains("barrel") || path.contains("drawer");
            case "integratedterminals" -> path.contains("terminal");
            case "xxsx_easy_autocrafting" -> path.contains("terminal") || path.contains("connector");
            default -> false;
        };
    }

    public static HostFamily classifyHost(String blockId) {
        if (blockId == null || !blockId.contains(":")) {
            return HostFamily.GENERIC_STORAGE;
        }
        String ns = blockId.substring(0, blockId.indexOf(':')).toLowerCase(Locale.ROOT);
        return switch (ns) {
            case "templenihility" -> HostFamily.TEMPLE_VOID_VAULT;
            case "ae2" -> HostFamily.AE2;
            case "refinedstorage" -> HostFamily.REFINED_STORAGE;
            case "toms_storage" -> HostFamily.TOMS_STORAGE;
            case "storagenetwork" -> HostFamily.STORAGE_NETWORK;
            case "sophisticatedstorage" -> HostFamily.SOPHISTICATED_STORAGE;
            case "functionalstorage" -> HostFamily.FUNCTIONAL_STORAGE;
            case "integratedterminals" -> HostFamily.INTEGRATED_TERMINALS;
            default -> HostFamily.GENERIC_STORAGE;
        };
    }

    /**
     * Recognizes crafting station blocks attached to the network so their recipes automatically
     * unlock inside the unified recursive crafting tree.
     */
    public static Optional<StationType> detectCraftingStation(String blockId) {
        if (blockId == null || !blockId.contains(":")) {
            return Optional.empty();
        }
        String lower = blockId.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        String ns = lower.substring(0, colon);
        String path = lower.substring(colon + 1);

        if (ns.equals("artisanworktables") || path.contains("worktable") || path.contains("workshop")) {
            return Optional.of(StationType.ARTISAN_WORKTABLE);
        }
        if (path.equals("crafting_table") || path.endsWith("_crafting_table") || path.equals("crafting_station")) {
            return Optional.of(StationType.CRAFTING);
        }
        if (path.equals("stonecutter") || path.endsWith("_stonecutter")) {
            return Optional.of(StationType.STONECUTTING);
        }
        if (path.equals("smithing_table") || path.endsWith("_smithing_table")) {
            return Optional.of(StationType.SMITHING);
        }
        if (path.equals("blast_furnace") || path.endsWith("_blast_furnace")) {
            return Optional.of(StationType.BLASTING);
        }
        if (path.equals("smoker") || path.endsWith("_smoker")) {
            return Optional.of(StationType.SMOKING);
        }
        if (path.equals("furnace") || path.endsWith("_furnace")) {
            return Optional.of(StationType.SMELTING);
        }
        return Optional.empty();
    }

    public static boolean isWithinBindRange(String playerDimension, double px, double py, double pz,
                                            String targetDimension, double tx, double ty, double tz) {
        if (playerDimension == null || !playerDimension.equals(targetDimension)) {
            return false;
        }
        double dx = px - tx;
        double dy = py - ty;
        double dz = pz - tz;
        return dx * dx + dy * dy + dz * dz <= MAX_BIND_DISTANCE_SQR;
    }

    private TerminalHostCatalog() {
    }
}
