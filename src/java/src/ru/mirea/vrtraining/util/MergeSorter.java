package ru.mirea.vrtraining.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Алгоритм 2 из КТ2: устойчивая рекурсивная сортировка слиянием, O(n log n). */
public class MergeSorter<T> {

    public List<T> sort(List<T> items, Comparator<? super T> comparator) {
        if (items.size() <= 1) {
            return new ArrayList<>(items);
        }
        int middle = items.size() / 2;
        List<T> left = sort(items.subList(0, middle), comparator);
        List<T> right = sort(items.subList(middle, items.size()), comparator);
        return merge(left, right, comparator);
    }

    private List<T> merge(List<T> left, List<T> right, Comparator<? super T> comparator) {
        List<T> result = new ArrayList<>(left.size() + right.size());
        int i = 0;
        int j = 0;
        while (i < left.size() && j < right.size()) {
            if (comparator.compare(left.get(i), right.get(j)) <= 0) {
                result.add(left.get(i++));
            } else {
                result.add(right.get(j++));
            }
        }
        result.addAll(left.subList(i, left.size()));
        result.addAll(right.subList(j, right.size()));
        return result;
    }
}
