package com.ipdeon.comparison.presentation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

import com.ipdeon.comparison.application.ComparisonService;
import com.ipdeon.comparison.application.ComparisonService.Size;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.domain.Measurement;
import com.ipdeon.wardrobe.presentation.ClothingJson;

@RestController
public class ComparisonController {
    private final ComparisonService service;

    public ComparisonController(ComparisonService service) {
        this.service = service;
    }

    @PostMapping(value = "/api/v1/comparisons", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ComparisonService.Comparison> compare(@AuthenticationPrincipal OAuth2User user,
                                                          @RequestBody Request request) {
        if (request.category == null) throw new InvalidClothing("category", "상의 또는 하의를 선택해 주세요.");
        var category = ClothingJson.choice("category", Category.class, request.category);
        if (request.sizes == null || request.sizes.isEmpty()) {
            throw new InvalidClothing("sizes", "사이즈를 한 개 이상 입력해 주세요.");
        }
        var sizes = new ArrayList<Size>();
        for (var input : request.sizes) {
            String prefix = "sizes[" + sizes.size() + "].";
            String label = input.sizeLabel == null ? "" : input.sizeLabel.strip();
            if (label.codePointCount(0, label.length()) > 30) {
                throw new InvalidClothing(prefix + "sizeLabel", "사이즈는 30자 이내로 입력해 주세요.");
            }
            try {
                sizes.add(new Size(label.isEmpty() ? null : label, Measurement.from(category, input.measurements)));
            } catch (InvalidClothing invalid) {
                throw new InvalidClothing(prefix + invalid.field(), invalid.getMessage());
            }
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.compare(user.getAttribute("memberId"), category, sizes, request.referenceClothingId));
    }

    static class Request {
        @JsonDeserialize(using = ClothingJson.Text.class)
        public String category;
        @JsonSetter(contentNulls = Nulls.FAIL)
        public List<SizeInput> sizes;
        @JsonSetter(nulls = Nulls.FAIL)
        @JsonDeserialize(using = ReferenceId.class)
        public Long referenceClothingId;

        @JsonAnySetter
        void unknown(String key, Object value) {
            throw new InvalidClothing(key, "직접 비교에 사용할 수 없는 항목이에요.");
        }
    }

    static class SizeInput {
        @JsonDeserialize(using = ClothingJson.Text.class)
        public String sizeLabel;
        @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
        @JsonDeserialize(contentUsing = ClothingJson.Centimeters.class)
        public Map<String, BigDecimal> measurements = Map.of();

        @JsonAnySetter
        void unknown(String key, Object value) {
            throw new InvalidClothing(key, "사이즈 항목을 확인해 주세요.");
        }
    }

    static class ReferenceId extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT) || parser.getLongValue() < 1) {
                throw new InvalidClothing("referenceClothingId", "기준 옷 ID는 양의 정수여야 해요.");
            }
            return parser.getLongValue();
        }
    }
}
