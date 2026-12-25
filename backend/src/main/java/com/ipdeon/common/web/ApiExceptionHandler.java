package com.ipdeon.common.web;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.ipdeon.wardrobe.presentation.ClothingController;

@RestControllerAdvice(assignableTypes = ClothingController.class)
class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ClothingController.InvalidCategory.class)
    ProblemDetail invalidCategory() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "입력값을 확인해 주세요.");
        problem.setType(URI.create("/problems/invalid-input"));
        problem.setTitle("입력값 오류");
        problem.setProperty("code", "INVALID_INPUT");
        problem.setProperty("errors", List.of(Map.of("field", "category", "message", "TOP 또는 BOTTOM 하나만 지정해 주세요.")));
        return problem;
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail internalError(Exception exception) {
        log.error("옷장 목록 조회 실패 cause={}", exception.getClass().getName());
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "처리할 수 없어요. 잠시 후 다시 시도해 주세요.");
        problem.setType(URI.create("/problems/internal-error"));
        problem.setTitle("서버 내부 오류");
        problem.setProperty("code", "INTERNAL_ERROR");
        problem.setProperty("errors", List.of());
        return problem;
    }
}
