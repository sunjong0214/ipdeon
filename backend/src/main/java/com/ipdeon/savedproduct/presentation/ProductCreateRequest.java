package com.ipdeon.savedproduct.presentation;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.savedproduct.domain.Product;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.presentation.ClothingJson;

class ProductCreateRequest {
    @JsonDeserialize(using = ClothingJson.Text.class)
    public String name;
    @JsonDeserialize(using = ClothingJson.Text.class)
    public String category;
    @JsonDeserialize(using = ClothingJson.Text.class)
    public String brand;
    @JsonDeserialize(using = ClothingJson.Text.class)
    public String productUrl;
    @JsonDeserialize(using = Price.class)
    public Integer price;
    @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
    public List<SizeInput> sizes = List.of();

    @JsonAnySetter
    void unknown(String key, Object value) {
        throw new InvalidClothing(key, "상품 저장에 사용할 수 없는 항목이에요.");
    }

    Product toDomain() {
        var selected = ClothingJson.choice("category", Category.class, category);
        return new Product(name, selected, brand, productUrl, price, SizeInput.convert(selected, sizes));
    }

    static class Price extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                throw new InvalidClothing("price", "원 단위 정수를 입력해 주세요.");
            }
            return parser.getIntValue();
        }
    }
}
