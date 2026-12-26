package com.ipdeon.wardrobe.domain;

public class InvalidClothing extends IllegalArgumentException {
    private final String field;

    public InvalidClothing(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
