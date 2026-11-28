package com.lostfound.daa;

import com.lostfound.model.Item;

import java.util.*;

public class GreedyMatching {

    public static class CandidatePair {
        private final Item lostItem;
        private final Item foundItem;
        private final double similarityScore;

        public CandidatePair(Item lostItem, Item foundItem, double similarityScore) {
            this.lostItem = lostItem;
            this.foundItem = foundItem;
            this.similarityScore = similarityScore;
        }

        public Item getLostItem() {
            return lostItem;
        }

        public Item getFoundItem() {
            return foundItem;
        }

        public double getSimilarityScore() {
            return similarityScore;
        }
    }

    public static class MatchingResult {
        private final List<CandidatePair> matchedPairs;
        private final List<Item> unmatchedLostItems;
        private final List<Item> unmatchedFoundItems;
        private final int totalLostCount;
        private final int totalFoundCount;
        private final int candidatePairs;

        public MatchingResult(
                List<CandidatePair> matchedPairs,
                List<Item> unmatchedLostItems,
                List<Item> unmatchedFoundItems,
                int totalLostCount,
                int totalFoundCount,
                int candidatePairs) {

            this.matchedPairs = matchedPairs;
            this.unmatchedLostItems = unmatchedLostItems;
            this.unmatchedFoundItems = unmatchedFoundItems;
            this.totalLostCount = totalLostCount;
            this.totalFoundCount = totalFoundCount;
            this.candidatePairs = candidatePairs;
        }

        public List<CandidatePair> getMatchedPairs() {
            return matchedPairs;
        }

        public List<Item> getUnmatchedLostItems() {
            return unmatchedLostItems;
        }

        public List<Item> getUnmatchedFoundItems() {
            return unmatchedFoundItems;
        }

        public int getTotalLostCount() {
            return totalLostCount;
        }

        public int getTotalFoundCount() {
            return totalFoundCount;
        }

        public int getCandidatePairs() {
            return candidatePairs;
        }

        public int getCardinality() {
            return matchedPairs.size();
        }
    }

    public interface SimilarityEvaluator {
        double calculateScore(Item lost, Item found);
    }

    /**
     * Performs greedy maximum-weight matching.
     */
    public static MatchingResult computeGreedyMatching(
            List<Item> lostItems,
            List<Item> foundItems,
            double scoreThreshold,
            SimilarityEvaluator evaluator) {

        if (lostItems == null) {
            lostItems = Collections.emptyList();
        }

        if (foundItems == null) {
            foundItems = Collections.emptyList();
        }

        int totalLost = lostItems.size();
        int totalFound = foundItems.size();

        if (totalLost == 0 || totalFound == 0) {
            return new MatchingResult(
                    Collections.emptyList(),
                    new ArrayList<>(lostItems),
                    new ArrayList<>(foundItems),
                    totalLost,
                    totalFound,
                    0
            );
        }

        // Step 1: Generate all candidate Lost-Found pairs.
        List<CandidatePair> candidates = new ArrayList<>();

        for (Item lost : lostItems) {
            for (Item found : foundItems) {

                double score = evaluator.calculateScore(lost, found);

                if (score >= scoreThreshold) {
                    candidates.add(
                            new CandidatePair(lost, found, score)
                    );
                }
            }
        }

        // Step 2: Sort candidates from highest score to lowest score.
        List<CandidatePair> sortedCandidates = MergeSort.sort(
                candidates,
                (a, b) -> Double.compare(
                        b.getSimilarityScore(),
                        a.getSimilarityScore()
                )
        );

        // Step 3: Greedily select the highest-scoring
        // non-conflicting pair.
        Set<Integer> usedLostIds = new HashSet<>();
        Set<Integer> usedFoundIds = new HashSet<>();

        List<CandidatePair> selectedPairs = new ArrayList<>();

        for (CandidatePair candidate : sortedCandidates) {

            int lostId = candidate.getLostItem().getId();
            int foundId = candidate.getFoundItem().getId();

            if (usedLostIds.contains(lostId)
                    || usedFoundIds.contains(foundId)) {
                continue;
            }

            selectedPairs.add(candidate);

            usedLostIds.add(lostId);
            usedFoundIds.add(foundId);
        }

        // Step 4: Find unmatched Lost items.
        List<Item> unmatchedLost = new ArrayList<>();

        for (Item lost : lostItems) {
            if (!usedLostIds.contains(lost.getId())) {
                unmatchedLost.add(lost);
            }
        }

        // Step 5: Find unmatched Found items.
        List<Item> unmatchedFound = new ArrayList<>();

        for (Item found : foundItems) {
            if (!usedFoundIds.contains(found.getId())) {
                unmatchedFound.add(found);
            }
        }

        return new MatchingResult(
                selectedPairs,
                unmatchedLost,
                unmatchedFound,
                totalLost,
                totalFound,
                candidates.size()
        );
    }
}