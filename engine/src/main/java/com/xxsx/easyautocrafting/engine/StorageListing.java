package com.xxsx.easyautocrafting.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds the unified terminal display catalog:
 * stored items appear first (sorted by descending count, then itemId),
 * followed by craftable-only targets (sorted alphabetically), with optional search filter.
 */
public final class StorageListing {
    public record Entry(String itemId, int storedCount, boolean craftable) {
    }

    public static List<Entry> build(Map<String, Integer> storedCounts, Set<String> craftableItems,
                                    String searchQuery, Map<String, String> displayNames) {
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<Entry> stored = new ArrayList<>();
        List<Entry> craftOnly = new ArrayList<>();

        if (storedCounts != null) {
            for (Map.Entry<String, Integer> e : storedCounts.entrySet()) {
                if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) {
                    continue;
                }
                if (!matches(e.getKey(), q, displayNames)) {
                    continue;
                }
                boolean canCraft = craftableItems != null && craftableItems.contains(e.getKey());
                stored.add(new Entry(e.getKey(), e.getValue(), canCraft));
            }
        }
        stored.sort(Comparator
            .comparingInt(Entry::storedCount).reversed()
            .thenComparing(Entry::itemId));

        if (craftableItems != null) {
            for (String itemId : craftableItems) {
                if (itemId == null || (storedCounts != null && storedCounts.getOrDefault(itemId, 0) > 0)) {
                    continue;
                }
                if (!matches(itemId, q, displayNames)) {
                    continue;
                }
                craftOnly.add(new Entry(itemId, 0, true));
            }
        }
        craftOnly.sort(Comparator.comparing(Entry::itemId));

        List<Entry> result = new ArrayList<>(stored.size() + craftOnly.size());
        result.addAll(stored);
        result.addAll(craftOnly);
        return List.copyOf(result);
    }

    private static boolean matches(String itemId, String query, Map<String, String> displayNames) {
        if (query.isEmpty()) {
            return true;
        }
        if (itemId.toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        if (displayNames != null) {
            String name = displayNames.get(itemId);
            if (name != null && name.toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
        }
        return false;
    }

    private StorageListing() {
    }
}
