package com.ipdeon.wardrobe.presentation;

import java.math.BigDecimal;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.DissatisfactionReason;
import com.ipdeon.wardrobe.domain.FitStatus;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurement;
import com.ipdeon.wardrobe.presentation.ClothingJson.Centimeters;
import com.ipdeon.wardrobe.presentation.ClothingJson.Text;

import static com.ipdeon.wardrobe.presentation.ClothingJson.choice;

class ClothingCreateRequest {
    @JsonDeserialize(using = Text.class)
    public String name;
    @JsonDeserialize(using = Text.class)
    public String category;
    @JsonDeserialize(using = Text.class)
    public String brand;
    @JsonDeserialize(using = Text.class)
    public String sizeLabel;
    @JsonDeserialize(using = Text.class)
    public String productUrl;
    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = Text.class)
    public String fitStatus = FitStatus.UNRATED.name();
    @JsonDeserialize(using = Text.class)
    public String dissatisfactionReason;

    @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
    @JsonDeserialize(contentUsing = Centimeters.class)
    public Map<String, BigDecimal> measurements = Map.of();

    @JsonAnySetter
    void unexpectedField(String field, Object value) {
        throw new InvalidClothing(field, "직접 등록에 사용할 수 없는 항목이에요.");
    }

    Clothing toDomain() {
        var selected = choice("category", Category.class, category);
        return new Clothing(name, selected, brand, sizeLabel, productUrl,
                Measurement.from(selected, measurements), choice("fitStatus", FitStatus.class, fitStatus),
                choice("dissatisfactionReason", DissatisfactionReason.class, dissatisfactionReason));
    }
}
