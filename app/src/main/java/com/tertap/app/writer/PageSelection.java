package com.tertap.app.writer;

import com.tertap.app.R;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Editor page numbers shared by the drawer keypad and command line. */
final class PageSelection {
    final int total;
    private final TreeSet<Integer> numbers = new TreeSet<>();

    PageSelection(int total) { this.total = total; }

    static List<Integer> parse(String input, int total) {
        TreeSet<Integer> result = new TreeSet<>();
        for (String token : input.split(",", -1)) {
            String range = token.trim();
            if (!range.matches("[0-9]+(?:\\s*-\\s*[0-9]+)?")) throw new IllegalArgumentException();
            String[] ends = range.split("\\s*-\\s*");
            int first = Integer.parseInt(ends[0]);
            int last = Integer.parseInt(ends[ends.length - 1]);
            if (first < 1 || first > last || last > total) throw new IllegalArgumentException();
            for (int i = first - 1; i < last; i++) result.add(i + 1);
        }
        return new ArrayList<>(result);
    }

    Integer add(String digits) {
        int page;
        try { page = Integer.parseInt(digits); }
        catch (NumberFormatException invalid) { return R.string.enter_page; }
        if (page < 1 || page > total) return R.string.out_of_range;
        if (!numbers.add(page)) return R.string.duplicate_page;
        return null;
    }

    void remove(int page) { numbers.remove(page); }
    List<Integer> pages() { return new ArrayList<>(numbers); }
}
