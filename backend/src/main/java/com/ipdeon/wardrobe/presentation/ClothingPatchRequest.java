package com.ipdeon.wardrobe.presentation;

import java.util.function.Function;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import org.openapitools.jackson.nullable.JsonNullable;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.ClothingChanges;
import com.ipdeon.wardrobe.domain.ClothingChanges.Field;
import com.ipdeon.wardrobe.domain.DissatisfactionReason;
import com.ipdeon.wardrobe.domain.FitStatus;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.presentation.ClothingJson.Text;

class ClothingPatchRequest {
    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = StrictBoolean.class)
    public boolean removeImage;

    static class StrictBoolean extends ValueDeserializer<Boolean> {
        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_TRUE)) return true;
            if (parser.hasToken(JsonToken.VALUE_FALSE)) return false;
            return context.reportInputMismatch(Boolean.class, "Expected boolean");
        }
    }

    @JsonDeserialize(contentUsing = Text.class)
    public JsonNullable<String> name = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Text.class)
    public JsonNullable<String> category = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Text.class)
    public JsonNullable<String> brand = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Text.class)
    public JsonNullable<String> sizeLabel = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Text.class)
    public JsonNullable<String> productUrl = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Text.class)
    public JsonNullable<String> fitStatus = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Text.class)
    public JsonNullable<String> dissatisfactionReason = JsonNullable.undefined();

    @JsonSetter(nulls = Nulls.FAIL)
    public MeasurementPatchRequest measurements = new MeasurementPatchRequest();

    @JsonAnySetter
    void unexpectedField(String field, Object value) {
        throw new InvalidClothing(field, "수정할 수 없는 항목이에요.");
    }

    ClothingChanges toDomain() {
        return new ClothingChanges(field(name), choice("category", Category.class, category), field(brand),
                field(sizeLabel), field(productUrl), measurements.changes(), choice("fitStatus", FitStatus.class, fitStatus),
                choice("dissatisfactionReason", DissatisfactionReason.class, dissatisfactionReason));
    }

    private static Field<String> field(JsonNullable<String> input) {
        return convert(input, Function.identity());
    }

    private static <T extends Enum<T>> Field<T> choice(String key, Class<T> type, JsonNullable<String> input) {
        return convert(input, value -> ClothingJson.choice(key, type, value));
    }

    private static <T> Field<T> convert(JsonNullable<String> input, Function<String, T> mapper) {
        return input.isPresent() ? new Field<>(true, mapper.apply(input.get())) : new Field<>(false, null);
    }
}
