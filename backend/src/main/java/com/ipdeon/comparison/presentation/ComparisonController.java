package com.ipdeon.comparison.presentation;

import java.util.List;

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
import com.ipdeon.savedproduct.presentation.SizeInput;
import com.ipdeon.wardrobe.domain.Category;
import com.ipdeon.wardrobe.domain.InvalidClothing;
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
        long memberId = user.getAttribute("memberId");
        var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if (request.savedProductId != null) {
            if (request.category != null || request.sizes != null) {
                throw new InvalidClothing("savedProductId", "저장 상품과 직접 입력한 실측을 함께 보낼 수 없어요.");
            }
            return response.body(service.compareSaved(memberId, request.savedProductId, request.referenceClothingId));
        }
        if (request.category == null) throw new InvalidClothing("category", "상의 또는 하의를 선택해 주세요.");
        var category = ClothingJson.choice("category", Category.class, request.category);
        if (request.sizes == null || request.sizes.isEmpty()) {
            throw new InvalidClothing("sizes", "사이즈를 한 개 이상 입력해 주세요.");
        }
        var sizes = SizeInput.convert(category, request.sizes);
        return response.body(service.compare(memberId, category, sizes, request.referenceClothingId));
    }

    static class Request {
        @JsonSetter(nulls = Nulls.FAIL)
        @JsonDeserialize(using = ClothingJson.Text.class)
        public String category;
        @JsonSetter(nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
        public List<SizeInput> sizes;
        @JsonSetter(nulls = Nulls.FAIL)
        @JsonDeserialize(using = PositiveId.class)
        public Long savedProductId;
        @JsonSetter(nulls = Nulls.FAIL)
        @JsonDeserialize(using = PositiveId.class)
        public Long referenceClothingId;

        @JsonAnySetter
        void unknown(String key, Object value) {
            throw new InvalidClothing(key, "비교에 사용할 수 없는 항목이에요.");
        }
    }

    static class PositiveId extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT) || parser.getLongValue() < 1) {
                throw new InvalidClothing(parser.currentName(), "ID는 양의 정수여야 해요.");
            }
            return parser.getLongValue();
        }
    }
}
