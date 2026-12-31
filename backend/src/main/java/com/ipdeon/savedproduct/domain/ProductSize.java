package com.ipdeon.savedproduct.domain;

import java.util.HashSet;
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
        var seen = new HashSet<String>();
        for (int i = 0; i < sizes.size(); i++) {
            String label = sizes.get(i).label();
            if (label != null && !seen.add(label.toUpperCase(Locale.ROOT))) throw new Conflict(i);
        }
    }

    public static class Conflict extends RuntimeException {
        private final int index;

        public Conflict(int index) {
            this.index = index;
        }

        public String field() {
            return "sizes[" + index + "].sizeLabel";
        }
    }
}
