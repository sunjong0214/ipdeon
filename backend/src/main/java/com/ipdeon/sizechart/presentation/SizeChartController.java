package com.ipdeon.sizechart.presentation;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.List;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import com.ipdeon.image.application.ImageValidator;
import com.ipdeon.sizechart.application.ChartReader;
import com.ipdeon.sizechart.application.DailyQuota;
import com.ipdeon.sizechart.application.SizeChartRecognitionService;
import com.ipdeon.sizechart.domain.Chart;
import com.ipdeon.sizechart.domain.SizeChartNormalizer;
import com.ipdeon.wardrobe.domain.Category;

@RestController
public class SizeChartController {
    private final SizeChartRecognitionService service;

    public SizeChartController(SizeChartRecognitionService service) {
        this.service = service;
    }

    @PostMapping(value = "/api/v1/size-charts/recognitions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<SizeChartNormalizer.Draft> recognize(@AuthenticationPrincipal OAuth2User user,
                                                        MultipartHttpServletRequest request) throws IOException {
        var categories = request.getParameterValues("category");
        var files = request.getFiles("image");
        if (categories == null || categories.length != 1 || !categories[0].matches("TOP|BOTTOM")
                || files.size() != 1 || request.getMultiFileMap().size() != 1 || files.getFirst().isEmpty()) {
            throw new InvalidUpload();
        }
        var image = files.getFirst();
        if (image.getSize() > ImageValidator.MAX_BYTES) throw new ImageValidator.TooLarge();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.recognize(
                user.getAttribute("memberId"), Category.valueOf(categories[0]), image.getBytes(), image.getContentType()));
    }

    private static class InvalidUpload extends RuntimeException {}

    @ExceptionHandler(InvalidUpload.class)
    ProblemDetail invalid() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "대분류와 사이즈표 한 장을 선택해 주세요.");
    }

    @ExceptionHandler(DailyQuota.Exceeded.class)
    ProblemDetail limit() {
        return problem(HttpStatus.TOO_MANY_REQUESTS, "RECOGNITION_LIMIT", "오늘의 20장을 모두 사용했어요. 한국 시간 자정부터 다시 이용할 수 있어요.");
    }

    @ExceptionHandler(ChartReader.TimedOut.class)
    ProblemDetail timeout() {
        return problem(HttpStatus.GATEWAY_TIMEOUT, "RECOGNITION_TIMEOUT", "인식 시간이 초과됐어요.");
    }

    @ExceptionHandler(ChartReader.Unavailable.class)
    ProblemDetail unavailable() {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "RECOGNITION_UNAVAILABLE", "지금은 사이즈표 인식을 사용할 수 없어요.");
    }

    @ExceptionHandler(Chart.InvalidChart.class)
    ProblemDetail unreadable() {
        return problem(HttpStatus.BAD_GATEWAY, "INVALID_SIZE_CHART", "사이즈표를 읽지 못했어요. 표 영역만 잘라 다시 시도해 주세요.");
    }

    private ProblemDetail problem(HttpStatus status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("/problems/" + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setProperty("code", code);
        problem.setProperty("errors", List.of(Map.of("field", "image", "message", detail)));
        return problem;
    }
}
