package com.ipdeon.wardrobe.presentation;

import java.math.BigDecimal;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.Clothing;
import com.ipdeon.wardrobe.domain.DissatisfactionReason;
import com.ipdeon.wardrobe.domain.FitStatus;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurements;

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
        return new Clothing(name, choice("category", Category.class, category), brand, sizeLabel, productUrl,
                new Measurements(measurements), choice("fitStatus", FitStatus.class, fitStatus),
                choice("dissatisfactionReason", DissatisfactionReason.class, dissatisfactionReason));
    }

    // JSON 숫자가 enum 선언 순번으로 저장되지 않도록 명세의 문자열만 해석한다.
    private static <T extends Enum<T>> T choice(String field, Class<T> type, String value) {
        if (value == null) return null;
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException ex) {
            throw new InvalidClothing(field, "선택할 수 없는 값이에요.");
        }
    }

    // 숫자를 문자열로 바꾸거나 문자열 실측을 숫자로 해석하지 않는다.
    static class Text extends ValueDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected text");
            }
            return parser.getString();
        }
    }

    static class Centimeters extends ValueDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.currentToken().isNumeric()) {
                return context.reportInputMismatch(BigDecimal.class, "Expected a number");
            }
            return parser.getDecimalValue();
        }
    }
}
