package com.ipdeon.wardrobe.presentation;

import java.math.BigDecimal;

import org.openapitools.jackson.nullable.JsonNullableJackson3Module;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import com.ipdeon.wardrobe.domain.InvalidClothing;

@Configuration(proxyBeanMethods = false)
public class ClothingJson {
    @Bean
    JsonNullableJackson3Module jsonNullableModule() {
        return new JsonNullableJackson3Module();
    }

    // JSON 숫자가 enum 선언 순번으로 저장되지 않도록 명세의 문자열만 해석한다.
    public static <T extends Enum<T>> T choice(String field, Class<T> type, String value) {
        if (value == null) return null;
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException ex) {
            throw new InvalidClothing(field, "선택할 수 없는 값이에요.");
        }
    }

    // 숫자를 문자열로 바꾸거나 문자열 실측을 숫자로 해석하지 않는다.
    public static class Text extends ValueDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected text");
            }
            return parser.getString();
        }
    }

    public static class PositiveId extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT) || parser.getLongValue() < 1) {
                throw new InvalidClothing(parser.currentName(), "ID는 양의 정수여야 해요.");
            }
            return parser.getLongValue();
        }
    }

    public static class StrictBoolean extends ValueDeserializer<Boolean> {
        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_TRUE)) return true;
            if (parser.hasToken(JsonToken.VALUE_FALSE)) return false;
            return context.reportInputMismatch(Boolean.class, "Expected boolean");
        }
    }

    public static class Centimeters extends ValueDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.currentToken().isNumeric()) {
                return context.reportInputMismatch(BigDecimal.class, "Expected a number");
            }
            return parser.getDecimalValue();
        }
    }
}
