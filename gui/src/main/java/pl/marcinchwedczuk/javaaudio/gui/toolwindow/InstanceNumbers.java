package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * Hands out per-tool instance numbers (1, 2, 3...) used in window titles.
 * Released numbers are reused, always picking the smallest free one.
 */
class InstanceNumbers {
    private final Map<String, TreeSet<Integer>> taken = new HashMap<>();

    int acquire(String toolId) {
        TreeSet<Integer> numbers = taken.computeIfAbsent(toolId, id -> new TreeSet<>());
        int n = 1;
        while (numbers.contains(n)) {
            n++;
        }
        numbers.add(n);
        return n;
    }

    void release(String toolId, int number) {
        TreeSet<Integer> numbers = taken.get(toolId);
        if (numbers != null) {
            numbers.remove(number);
        }
    }

    static String windowTitle(String displayName, int number) {
        return number == 1 ? displayName : displayName + " #" + number;
    }
}
