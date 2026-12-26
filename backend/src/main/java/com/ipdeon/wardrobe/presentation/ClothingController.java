package com.ipdeon.wardrobe.presentation;

import java.net.URI;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ipdeon.wardrobe.application.ClothingCreateService;
import com.ipdeon.wardrobe.application.ClothingQueryService;
import com.ipdeon.wardrobe.domain.Category;

@RestController
public class ClothingController {
    private final ClothingQueryService clothes;
    private final ClothingCreateService registration;

    ClothingController(ClothingQueryService clothes, ClothingCreateService registration) {
        this.clothes = clothes;
        this.registration = registration;
    }

    @PostMapping(value = "/api/v1/clothes", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ClothingResponse> create(@AuthenticationPrincipal OAuth2User user,
                                            @RequestBody ClothingCreateRequest request) {
        long memberId = user.getAttribute("memberId");
        var clothing = request.toDomain();
        long id = registration.create(memberId, clothing);
        return ResponseEntity.created(URI.create("/api/v1/clothes/" + id)).cacheControl(CacheControl.noStore())
                .body(ClothingResponse.created(id, clothing));
    }

    @GetMapping("/api/v1/clothes")
    ResponseEntity<ClothingListResponse> list(@AuthenticationPrincipal OAuth2User user, HttpServletRequest request) {
        long memberId = user.getAttribute("memberId");
        var items = clothes.list(memberId, category(request.getParameterValues("category")));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ClothingListResponse(items));
    }

    // 자동 변환 전에 생략, 빈 값, 같은 값의 중복 지정을 구분한다.
    private static Category category(String[] values) {
        if (values == null) {
            return null;
        }
        if (values.length != 1) {
            throw new InvalidCategory();
        }
        try {
            return Category.valueOf(values[0]);
        } catch (IllegalArgumentException ex) {
            throw new InvalidCategory();
        }
    }

    public static class InvalidCategory extends RuntimeException {
    }
}
