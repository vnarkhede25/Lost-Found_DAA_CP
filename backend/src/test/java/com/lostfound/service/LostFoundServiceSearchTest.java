package com.lostfound.service;

import com.lostfound.model.Item;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LostFoundServiceSearchTest {
    private StorageService storage;
    private LostFoundService service;

    @BeforeEach
    void setUp() {
        storage = new StorageService();
        service = new LostFoundService(storage);
        storage.addItem(item(11, "Black Leather Wallet", "Accessories", "Silver clasp #42", "Central Library", "OPEN"));
        storage.addItem(item(12, "Blue Backpack", "Bags", "Side zipper", "Sports Hall", "OPEN"));
        storage.addItem(item(13, "Steel Water Bottle", "Drinkware", "Insulated", "North Wing", "RETURNED"));
        storage.addItem(item(14, "Dell Laptop", "Electronics", null, "Lab-2", "CLOSED"));
        storage.addItem(item(15, "Black Headphones", "Electronics", "Pack tag", "Café 🔑", "OPEN"));
        storage.addItem(item(16, "Black Leather Wallet", null, null, null, "OPEN"));
        storage.addItem(item(17, null, null, null, null, "OPEN"));
        service.rebuildAllIndexes();
    }

    @Test
    void preservesOrderedResultsForPrefixAndLiteralSubstringQueries() {
        assertLegacySearch("  bLAcK ", 11, 15, 16);
        assertLegacySearch("Black Leather Wallet", 11, 16);
        assertLegacySearch("pack", 15);
        assertLegacySearch("ackp");
        assertLegacySearch("clas", 11);
        assertLegacySearch("clasp #42");
        assertLegacySearch("lectro");
        assertLegacySearch("electronics", 14, 15);
        assertLegacySearch("central lib", 11);
        assertLegacySearch("th wing");
        assertLegacySearch("gS hAlL");
        assertLegacySearch("LAB-2", 14);
        assertLegacySearch("FÉ 🔑");
        assertLegacySearch("ater bottle");
        assertLegacySearch("water  bottle");
        assertLegacySearch("unlisted");
    }

    @Test
    void preservesNullEmptyAndBlankQueries() {
        assertLegacySearch(null);
        assertLegacySearch("");
        assertLegacySearch(" \t\n ");
    }

    @Test
    void refreshesSearchAndAutocompleteAfterCreationAndDeletion() {
        assertEquals(List.of("Black Leather Wallet"), service.getAutocompleteSuggestions(" BLACK LEA "));
        assertEquals(List.of("Black Headphones"), service.getAutocompleteSuggestions("pack"));
        assertEquals(List.of(), service.getAutocompleteSuggestions("ackp"));

        int id = service.reportItem(item(0, "Orange Pencil", "Stationery", "Metal clip", "South Hall", "OPEN")).getId();
        assertLegacySearch("orange pen", id);
        assertLegacySearch("ange pen");
        assertEquals(List.of("Orange Pencil"), service.getAutocompleteSuggestions("oran"));
        service.deleteItem(id);
        assertLegacySearch("orange pen");
        assertLegacySearch("ange pen");
        assertEquals(List.of(), service.getAutocompleteSuggestions("oran"));
    }

    private void assertLegacySearch(String query, Integer... fixturePrefixIds) {
        List<Item> catalog = storage.getAllItems();
        List<Integer> expected;
        if (query == null || query.trim().isEmpty()) {
            expected = catalog.stream().map(Item::getId).toList();
        } else {
            String normalizedQuery = query.trim().toLowerCase();
            List<Integer> prefixIds = List.of(fixturePrefixIds);
            LinkedHashSet<Integer> ids = new LinkedHashSet<>();
            for (Item item : catalog) {
                if (prefixIds.contains(item.getId())) {
                    ids.add(item.getId());
                }
            }
            for (Item item : catalog) {
                boolean matches = Arrays.asList(item.getName(), item.getDescription(), item.getLocation(), item.getCategory())
                        .stream().anyMatch(field -> field != null && field.toLowerCase().contains(normalizedQuery));
                if (matches) {
                    ids.add(item.getId());
                }
            }
            expected = List.copyOf(ids);
        }
        assertEquals(expected, service.searchItems(query).stream().map(Item::getId).toList(), () -> "query=[" + query + "]");
    }

    private static Item item(int id, String name, String category, String description, String location, String status) {
        return new Item(id, "FOUND", name, category, description, location, "2026-12-01", null, status, null);
    }
}
