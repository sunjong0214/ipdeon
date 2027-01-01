package com.ipdeon.wardrobe.presentation;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import org.openapitools.jackson.nullable.JsonNullable;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.presentation.ClothingJson.Centimeters;

public class MeasurementPatchRequest {
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> lengthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> hemWidthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> shoulderWidthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> chestWidthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> sleeveLengthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> armholeCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> waistWidthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> waistMinCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> waistMaxCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> hipWidthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> thighWidthCm = JsonNullable.undefined();
    @JsonDeserialize(contentUsing = Centimeters.class)
    public JsonNullable<BigDecimal> riseCm = JsonNullable.undefined();

    @JsonAnySetter
    void unexpectedField(String field, Object value) {
        throw new InvalidClothing("measurements." + field, "알 수 없는 실측 부위예요.");
    }

    public Map<String, BigDecimal> changes() {
        var changes = new LinkedHashMap<String, BigDecimal>();
        if (lengthCm.isPresent()) changes.put("lengthCm", lengthCm.get());
        if (hemWidthCm.isPresent()) changes.put("hemWidthCm", hemWidthCm.get());
        if (shoulderWidthCm.isPresent()) changes.put("shoulderWidthCm", shoulderWidthCm.get());
        if (chestWidthCm.isPresent()) changes.put("chestWidthCm", chestWidthCm.get());
        if (sleeveLengthCm.isPresent()) changes.put("sleeveLengthCm", sleeveLengthCm.get());
        if (armholeCm.isPresent()) changes.put("armholeCm", armholeCm.get());
        if (waistWidthCm.isPresent()) changes.put("waistWidthCm", waistWidthCm.get());
        if (waistMinCm.isPresent()) changes.put("waistMinCm", waistMinCm.get());
        if (waistMaxCm.isPresent()) changes.put("waistMaxCm", waistMaxCm.get());
        if (hipWidthCm.isPresent()) changes.put("hipWidthCm", hipWidthCm.get());
        if (thighWidthCm.isPresent()) changes.put("thighWidthCm", thighWidthCm.get());
        if (riseCm.isPresent()) changes.put("riseCm", riseCm.get());
        return changes;
    }
}
