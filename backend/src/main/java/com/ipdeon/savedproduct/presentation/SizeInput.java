package com.ipdeon.savedproduct.presentation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.savedproduct.domain.ProductSize;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurement;
import com.ipdeon.wardrobe.presentation.ClothingJson;

public class SizeInput {
    @JsonDeserialize(using = ClothingJson.Text.class)
    public String sizeLabel;
    @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
    @JsonDeserialize(contentUsing = ClothingJson.Centimeters.class)
    public Map<String, BigDecimal> measurements = Map.of();

    @JsonAnySetter
    void unknown(String key, Object value) {
        throw new InvalidClothing(key, "사이즈 항목을 확인해 주세요.");
    }

    public static List<ProductSize> convert(Category category, List<SizeInput> inputs) {
        var sizes = new ArrayList<ProductSize>();
        for (var input : inputs) {
            try {
                sizes.add(new ProductSize(input.sizeLabel, Measurement.from(category, input.measurements)));
            } catch (InvalidClothing invalid) {
                throw new InvalidClothing("sizes[" + sizes.size() + "]." + invalid.field(), invalid.getMessage());
            }
        }
        return sizes;
    }
}
