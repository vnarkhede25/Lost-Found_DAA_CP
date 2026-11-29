package com.lostfound.daa;
import java.util.*;

public class MergeSort {

    public static class SortMetrics {
        private final long comparisons;
        private final long elapsedNanos;
        private final int elementsSorted;

        public SortMetrics(long comparisons, long elapsedNanos, int elementsSorted) {
            this.comparisons = comparisons;
            this.elapsedNanos = elapsedNanos;
            this.elementsSorted = elementsSorted;
        }

        public long getComparisons() { return comparisons; }
        public long getElapsedNanos() { return elapsedNanos; }
        public int getElementsSorted() { return elementsSorted; }
    }

    public static <T> List<T> sort(List<T> list, Comparator<T> comparator) {
        if (list == null || list.size() <= 1) {
            return list == null ? new ArrayList<>() : new ArrayList<>(list);
        }
        List<T> result = new ArrayList<>(list);
        mergeSortInternal(result, 0, result.size() - 1, comparator, null);
        return result;
    }

    public static <T> List<T> sortWithMetrics(List<T> list, Comparator<T> comparator, long[] comparisonCounter) {
        if (list == null || list.size() <= 1) {
            return list == null ? new ArrayList<>() : new ArrayList<>(list);
        }
        List<T> result = new ArrayList<>(list);
        mergeSortInternal(result, 0, result.size() - 1, comparator, comparisonCounter);
        return result;
    }

    private static <T> void mergeSortInternal(List<T> list, int left, int right,
                                              Comparator<T> comparator, long[] counter) {
        if (left < right) {
            int mid = left + (right - left) / 2; // Prevents integer overflow
            mergeSortInternal(list, left, mid, comparator, counter);
            mergeSortInternal(list, mid + 1, right, comparator, counter);
            merge(list, left, mid, right, comparator, counter);
        }
    }

    private static <T> void merge(List<T> list, int left, int mid, int right,
                                  Comparator<T> comparator, long[] counter) {
        int n1 = mid - left + 1;
        int n2 = right - mid;

        List<T> leftList = new ArrayList<>(n1);
        List<T> rightList = new ArrayList<>(n2);

        for (int i = 0; i < n1; i++) leftList.add(list.get(left + i));
        for (int j = 0; j < n2; j++) rightList.add(list.get(mid + 1 + j));

        int i = 0, j = 0, k = left;
        while (i < n1 && j < n2) {
            if (counter != null) counter[0]++;
            // Use <= to ensure stability
            if (comparator.compare(leftList.get(i), rightList.get(j)) <= 0) {
                list.set(k++, leftList.get(i++));
            } else {
                list.set(k++, rightList.get(j++));
            }
        }

        while (i < n1) {
            list.set(k++, leftList.get(i++));
        }

        while (j < n2) {
            list.set(k++, rightList.get(j++));
        }
    }
}
