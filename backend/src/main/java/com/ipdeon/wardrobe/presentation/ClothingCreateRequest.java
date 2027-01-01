package com.ipdeon.wardrobe.presentation;

import java.math.BigDecimal;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.wardrobe.application.ClothingCreateService.PurchaseSource;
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
    private String sizeLabel;
    private boolean hasSizeLabel;

    @JsonSetter("sizeLabel")
    @JsonDeserialize(using = Text.class)
    void setSizeLabel(String value) {
        sizeLabel = value;
        hasSizeLabel = true;
    }

    @JsonDeserialize(using = Text.class)
    public String productUrl;
    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = Text.class)
    public String fitStatus = FitStatus.UNRATED.name();
    @JsonDeserialize(using = Text.class)
    public String dissatisfactionReason;

    @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
    @JsonDeserialize(contentUsing = Centimeters.class)
    public Map<String, BigDecimal> measurements;

    @JsonSetter(nulls = Nulls.FAIL)
    public Source source;

    static class Source {
        @JsonDeserialize(using = ClothingJson.PositiveId.class)
        public Long savedProductId;
        @JsonDeserialize(using = ClothingJson.PositiveId.class)
        public Long sizeId;

        @JsonAnySetter
        void unknown(String field, Object value) {
            throw new InvalidClothing("source." + field, "원본 상품과 사이즈 ID만 입력해 주세요.");
        }
    }

    PurchaseSource purchaseSource() {
        if (source == null) return null;
        if (source.savedProductId == null || source.sizeId == null) {
            throw new InvalidClothing("source", "원본 상품과 사이즈 ID가 모두 필요해요.");
        }
        if (!hasSizeLabel || measurements == null) {
            throw new InvalidClothing("source", "선택한 사이즈의 표기와 실측을 함께 보내 주세요.");
        }
        return new PurchaseSource(source.savedProductId, source.sizeId);
    }

    @JsonAnySetter
    void unexpectedField(String field, Object value) {
        throw new InvalidClothing(field, "옷 등록에 사용할 수 없는 항목이에요.");
    }

    Clothing toDomain() {
        var selected = choice("category", Category.class, category);
        return new Clothing(name, selected, brand, sizeLabel, productUrl,
                Measurement.from(selected, measurements == null ? Map.of() : measurements),
                choice("fitStatus", FitStatus.class, fitStatus),
                choice("dissatisfactionReason", DissatisfactionReason.class, dissatisfactionReason));
    }
}
