package com.ipdeon.sizechart.domain;

import java.util.ArrayList;
import java.util.List;

public record Chart(List<List<String>> grid) {
    public Chart {
        if (grid == null || grid.size() < 2 || grid.size() > 64) throw new InvalidChart();
        int width = grid.getFirst().size();
        if (width < 2 || width > 64 || grid.size() * width > 1024) throw new InvalidChart();
        for (var row : grid) {
            if (row.size() != width || row.stream().anyMatch(cell -> cell == null || cell.length() > 128)) {
                throw new InvalidChart();
            }
        }
        grid = grid.stream().map(List::copyOf).toList();
    }

    public String title() { return grid.getFirst().getFirst(); }
    public String row(int r) { return grid.get(r).getFirst(); }
    public String header(int c) { return grid.getFirst().get(c); }
    public String cell(Position p) { return grid.get(p.r()).get(p.c()); }
    public int width() { return grid.getFirst().size(); }
    public int height() { return grid.size(); }

    public Chart transpose() {
        var rows = new ArrayList<List<String>>();
        for (int col = 0; col < width(); col++) {
            int index = col;
            rows.add(grid.stream().map(row -> row.get(index)).toList());
        }
        return new Chart(rows);
    }

    public record Position(int r, int c) {}
    public static class InvalidChart extends RuntimeException {}
}
