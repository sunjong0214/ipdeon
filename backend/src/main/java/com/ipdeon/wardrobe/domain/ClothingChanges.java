package com.ipdeon.wardrobe.domain;

import java.math.BigDecimal;
import java.util.Map;

public record ClothingChanges(Field<String> name, Field<Category> category, Field<String> brand,
                              Field<String> sizeLabel, Field<String> productUrl, Map<String, BigDecimal> measurements,
                              Field<FitStatus> fitStatus, Field<DissatisfactionReason> dissatisfactionReason) {
    public record Field<T>(boolean present, T value) {
        public T or(T current) {
            return present ? value : current;
        }
    }
}
