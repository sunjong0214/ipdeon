package com.ipdeon.wardrobe.domain;

import java.util.Set;

public enum Category {
    TOP("shoulderWidthCm", "chestWidthCm", "sleeveLengthCm", "armholeCm"),
    BOTTOM("waistWidthCm", "hipWidthCm", "thighWidthCm", "riseCm");

    private final Set<String> parts;

    Category(String... parts) {
        this.parts = Set.of(parts);
    }

    boolean accepts(String part) {
        return part.equals("lengthCm") || part.equals("hemWidthCm") || parts.contains(part);
    }
}
