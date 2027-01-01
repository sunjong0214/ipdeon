package com.ipdeon.savedproduct.domain;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurement;

public record ProductSize(String label, Measurement measurements) {
    public ProductSize {
        label = label == null || label.isBlank() ? null : label.strip();
        if (label != null && label.codePointCount(0, label.length()) > 30) {
            throw new InvalidClothing("sizeLabel", "사이즈는 30자 이내로 입력해 주세요.");
        }
    }

    public static void requireUniqueLabels(List<ProductSize> sizes) {
        var seen = new HashMap<String, Integer>();
        for (int i = 0; i < sizes.size(); i++) {
            String label = sizes.get(i).label();
            if (label == null) continue;
            var first = seen.putIfAbsent(label.toUpperCase(Locale.ROOT), i);
            if (first != null) throw new Conflict(first, i);
        }
    }

    public static class Conflict extends RuntimeException {
        private final int first;
        private final int index;

        public Conflict(int index) {
            this(index, index);
        }

        private Conflict(int first, int index) {
            this.first = first;
            this.index = index;
        }

        public int first() { return first; }
        public int index() { return index; }

        public String field() {
            return "sizes[" + index + "].sizeLabel";
        }
    }
}
