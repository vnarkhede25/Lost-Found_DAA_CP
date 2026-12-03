package com.lostfound.daa;

import com.lostfound.model.Item;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class GreedyMatchingTest {

    private Item createItem(int id, String type, String name) {
        return new Item(id, type, name, "General", "desc", "loc", "2026-10-20", "user@test.edu", "OPEN", null);
    }

    @Test
    public void testEmptyPartitions() {
        List<Item> found = List.of(createItem(1, "FOUND", "Keys"));

        GreedyMatching.MatchingResult res = GreedyMatching.computeGreedyMatching(
                Collections.emptyList(), found, 0.5, (l, f) -> 0.9);

        assertEquals(0, res.getCardinality());
        assertEquals(1, res.getUnmatchedFoundItems().size());
    }

    @Test
    public void testNoPairsAboveThreshold() {
        List<Item> lost = List.of(createItem(1, "LOST", "Earbuds"));
        List<Item> found = List.of(createItem(2, "FOUND", "Umbrella"));

        GreedyMatching.MatchingResult res = GreedyMatching.computeGreedyMatching(
                lost, found, 0.7, (l, f) -> 0.2);

        assertEquals(0, res.getCardinality());
        assertEquals(0, res.getCandidatePairs());
        assertEquals(1, res.getUnmatchedLostItems().size());
        assertEquals(1, res.getUnmatchedFoundItems().size());
    }

    @Test
    public void testHighestScoreWinsAndOneToOneHolds() {
        // Two lost reports compete for the same found item; the higher score must win.
        Item l1 = createItem(1, "LOST", "Lost 1");
        Item l2 = createItem(2, "LOST", "Lost 2");
        Item fA = createItem(10, "FOUND", "Found A");

        GreedyMatching.SimilarityEvaluator evaluator = (l, f) -> l.getId() == 1 ? 0.7 : 0.9;

        GreedyMatching.MatchingResult res = GreedyMatching.computeGreedyMatching(
                List.of(l1, l2), List.of(fA), 0.5, evaluator);

        assertEquals(1, res.getCardinality());
        assertEquals(2, res.getMatchedPairs().get(0).getLostItem().getId());
        assertEquals(1, res.getUnmatchedLostItems().size());
        assertEquals(1, res.getUnmatchedLostItems().get(0).getId());
    }

    @Test
    public void testGreedyIsHeuristicNotAlwaysOptimal() {
        // L1-A 0.9, L1-B 0.8, L2-A 0.8, L2-B 0.1 (below threshold).
        // Greedy locks L1-A first, which blocks L1-B and L2-A -> cardinality 1.
        // The optimal assignment (L1-B, L2-A) would reach cardinality 2.
        Item l1 = createItem(1, "LOST", "Lost 1");
        Item l2 = createItem(2, "LOST", "Lost 2");
        Item fA = createItem(10, "FOUND", "Found A");
        Item fB = createItem(20, "FOUND", "Found B");

        GreedyMatching.SimilarityEvaluator evaluator = (l, f) -> {
            if (l.getId() == 1 && f.getId() == 10) return 0.9;
            if (l.getId() == 1 && f.getId() == 20) return 0.8;
            if (l.getId() == 2 && f.getId() == 10) return 0.8;
            return 0.1;
        };

        GreedyMatching.MatchingResult res = GreedyMatching.computeGreedyMatching(
                List.of(l1, l2), List.of(fA, fB), 0.5, evaluator);

        assertEquals(3, res.getCandidatePairs());
        assertEquals(1, res.getCardinality(), "Greedy takes the 0.9 pair and blocks the rest");
        assertEquals(1, res.getMatchedPairs().get(0).getLostItem().getId());
        assertEquals(10, res.getMatchedPairs().get(0).getFoundItem().getId());
    }

    @Test
    public void testSelectedPairsAreInDescendingScoreOrder() {
        Item l1 = createItem(1, "LOST", "Lost 1");
        Item l2 = createItem(2, "LOST", "Lost 2");
        Item l3 = createItem(3, "LOST", "Lost 3");
        Item f1 = createItem(10, "FOUND", "Found 1");
        Item f2 = createItem(20, "FOUND", "Found 2");
        Item f3 = createItem(30, "FOUND", "Found 3");

        // Diagonal pairs only, with different scores
        GreedyMatching.SimilarityEvaluator evaluator = (l, f) -> {
            if (l.getId() == 1 && f.getId() == 10) return 0.6;
            if (l.getId() == 2 && f.getId() == 20) return 0.95;
            if (l.getId() == 3 && f.getId() == 30) return 0.8;
            return 0.0;
        };

        GreedyMatching.MatchingResult res = GreedyMatching.computeGreedyMatching(
                List.of(l1, l2, l3), List.of(f1, f2, f3), 0.5, evaluator);

        assertEquals(3, res.getCardinality());
        List<GreedyMatching.CandidatePair> pairs = res.getMatchedPairs();
        for (int i = 1; i < pairs.size(); i++) {
            assertTrue(pairs.get(i - 1).getSimilarityScore() >= pairs.get(i).getSimilarityScore());
        }
    }
}