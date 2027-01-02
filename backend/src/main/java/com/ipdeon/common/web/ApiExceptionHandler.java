package com.ipdeon.common.web;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.apache.catalina.connector.ClientAbortException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.core.JacksonException;

import com.ipdeon.auth.SessionController;
import com.ipdeon.comparison.presentation.ComparisonController;
import com.ipdeon.savedproduct.application.ProductService;
import com.ipdeon.savedproduct.domain.ProductSize;
import com.ipdeon.savedproduct.presentation.ProductController;
import com.ipdeon.wardrobe.domain.ClothingNotFound;
import com.ipdeon.wardrobe.domain.InvalidClothing;
import com.ipdeon.wardrobe.presentation.ClothingController;

@RestControllerAdvice(assignableTypes = {SessionController.class, ClothingController.class, ComparisonController.class, ProductController.class})
class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ProductSize.Conflict.class)
    ProblemDetail duplicate(ProductSize.Conflict conflict) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "기존 사이즈의 실측을 수정해 주세요.");
        problem.setType(URI.create("/problems/size-label-conflict"));
        problem.setTitle("상품 사이즈 중복");
        problem.setProperty("code", "SIZE_LABEL_CONFLICT");
        problem.setProperty("errors", List.of(Map.of("field", conflict.field(), "message", "같은 상품에 이미 있는 사이즈예요.")));
        return problem;
    }

    @ExceptionHandler({ClothingNotFound.class, ProductService.NotFound.class})
    ProblemDetail notFound(jakarta.servlet.http.HttpServletRequest request) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "대상을 찾을 수 없어요.");
        problem.setType(URI.create("/problems/not-found"));
        problem.setTitle("대상 없음");
        String path = request.getRequestURI();
        problem.setInstance(URI.create(path.startsWith("/api/v1/saved-products/") ? "/api/v1/saved-products"
                : path.equals("/api/v1/comparisons") ? "/api/v1/comparisons" : "/api/v1/clothes"));
        problem.setProperty("code", "NOT_FOUND");
        problem.setProperty("errors", List.of());
        return problem;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail invalidParameter(MethodArgumentTypeMismatchException exception) {
        return invalidInput(exception.getName(), "입력 형식을 확인해 주세요.");
    }

    @ExceptionHandler(ClothingController.InvalidCategory.class)
    ProblemDetail invalidCategory() {
        return invalidInput("category", "TOP 또는 BOTTOM 하나만 지정해 주세요.");
    }

    @ExceptionHandler(InvalidClothing.class)
    ProblemDetail invalidClothing(InvalidClothing exception) {
        return invalidInput(exception.field(), exception.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable(HttpMessageNotReadableException exception) {
        if (exception.getMostSpecificCause() instanceof InvalidClothing invalid) {
            return invalidClothing(invalid);
        }
        String field = exception.getCause() instanceof JacksonException json
                ? json.getPath().stream().map(JacksonException.Reference::getPropertyName)
                        .filter(Objects::nonNull).collect(Collectors.joining("."))
                : "";
        return invalidInput(field, "입력 형식이나 값을 확인해 주세요.");
    }

    static ProblemDetail invalidInput(String field, String message) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "입력값을 확인해 주세요.");
        problem.setType(URI.create("/problems/invalid-input"));
        problem.setTitle("입력값 오류");
        problem.setProperty("code", "INVALID_INPUT");
        problem.setProperty("errors", field.isEmpty() ? List.of() : List.of(Map.of("field", field, "message", message)));
        return problem;
    }

    // 전송할 수 없는 응답에 ProblemDetail을 다시 쓰지 않는다.
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    void responseUnavailable(AsyncRequestNotUsableException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ClientAbortException) {
                log.debug("클라이언트 연결 종료로 응답 전송 중단");
                return;
            }
        }
        Throwable cause = exception.getCause();
        log.error("응답 전송 실패 cause={}", (cause == null ? exception : cause).getClass().getName());
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail internalError(Exception exception) {
        log.error("API 요청 처리 실패 cause={}", exception.getClass().getName());
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "처리할 수 없어요. 잠시 후 다시 시도해 주세요.");
        problem.setType(URI.create("/problems/internal-error"));
        problem.setTitle("서버 내부 오류");
        problem.setProperty("code", "INTERNAL_ERROR");
        problem.setProperty("errors", List.of());
        return problem;
    }
}
