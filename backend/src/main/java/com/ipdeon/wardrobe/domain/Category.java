package com.ipdeon.wardrobe.domain;

import java.util.Set;

public enum Category {
    TOP("shoulderWidthCm", "chestWidthCm", "sleeveLengthCm", "armholeCm"),
    BOTTOM("waistWidthCm", "waistMinCm", "waistMaxCm", "hipWidthCm", "thighWidthCm", "riseCm");

    private final Set<String> parts;

    Category(String... parts) {
        this.parts = Set.of(parts);
    }

    public void requirePart(String part) {
        if (!part.equals("lengthCm") && !part.equals("hemWidthCm") && !parts.contains(part)) {
            throw new InvalidClothing("measurements." + part, "선택한 대분류에 없는 부위예요.");
        }
    }
}
