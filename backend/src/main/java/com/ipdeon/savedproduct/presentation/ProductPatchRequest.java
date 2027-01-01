package com.ipdeon.savedproduct.presentation;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import org.openapitools.jackson.nullable.JsonNullable;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.savedproduct.application.ProductChanges;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.ClothingChanges.Field;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.presentation.ClothingJson;
import com.ipdeon.wardrobe.presentation.MeasurementPatchRequest;

class ProductPatchRequest {
    @JsonDeserialize(contentUsing = ClothingJson.Text.class)
    public JsonNullable<String> name = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = ClothingJson.Text.class)
    public JsonNullable<String> category = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = ClothingJson.Text.class)
    public JsonNullable<String> brand = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = ClothingJson.Text.class)
    public JsonNullable<String> productUrl = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = ProductCreateRequest.Price.class)
    public JsonNullable<Integer> price = JsonNullable.undefined();

    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = ClothingJson.StrictBoolean.class)
    public boolean removeImage;
    @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
    public List<Size> sizes = List.of();
    @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
    @JsonDeserialize(contentUsing = SizeId.class)
    public List<Long> deletedSizeIds = List.of();

    @JsonAnySetter
    void unknown(String field, Object value) {
        throw new InvalidClothing(field, "수정할 수 없는 항목이에요.");
    }

    ProductChanges toChanges() {
        var selected = ClothingJson.choice("category", Category.class, category.orElse(null));
        return new ProductChanges(field(name), new Field<>(category.isPresent(), selected), field(brand),
                field(productUrl), field(price), sizes.stream().map(Size::change).toList(), deletedSizeIds);
    }

    private static <T> Field<T> field(JsonNullable<T> input) {
        return new Field<>(input.isPresent(), input.orElse(null));
    }

    static class Size {
        @JsonSetter(nulls = Nulls.FAIL)
        @JsonDeserialize(using = SizeId.class)
        public Long id;
        @JsonDeserialize(contentUsing = ClothingJson.Text.class)
        public JsonNullable<String> sizeLabel = JsonNullable.undefined();
        @JsonSetter(nulls = Nulls.FAIL)
        public MeasurementPatchRequest measurements = new MeasurementPatchRequest();

        @JsonAnySetter
        void unknown(String field, Object value) {
            throw new InvalidClothing(field, "수정할 수 없는 사이즈 항목이에요.");
        }

        ProductChanges.SizeChange change() {
            return new ProductChanges.SizeChange(id, field(sizeLabel), measurements.changes());
        }
    }

    static class SizeId extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT) || parser.getLongValue() < 1) {
                throw new InvalidClothing("sizes", "사이즈 ID는 양수여야 해요.");
            }
            return parser.getLongValue();
        }
    }
}
