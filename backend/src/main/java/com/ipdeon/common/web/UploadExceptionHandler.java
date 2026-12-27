package com.ipdeon.common.web;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import com.ipdeon.image.application.ImageValidator;

// multipart 파싱은 컨트롤러가 선택되기 전에도 실패할 수 있다.
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class UploadExceptionHandler {
    @ExceptionHandler({MaxUploadSizeExceededException.class, ImageValidator.TooLarge.class})
    ProblemDetail tooLarge() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "5MB 이하의 사진을 선택해 주세요.");
        problem.setType(URI.create("/problems/image-too-large"));
        problem.setTitle("이미지 용량 초과");
        problem.setProperty("code", "IMAGE_TOO_LARGE");
        problem.setProperty("errors", List.of(Map.of("field", "image", "message", "사진은 최대 5MB까지 올릴 수 있어요.")));
        return problem;
    }

    @ExceptionHandler({HttpMediaTypeNotSupportedException.class, ImageValidator.UnsupportedImage.class})
    ProblemDetail unsupported() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "요청 형식을 확인해 주세요.");
        problem.setType(URI.create("/problems/unsupported-media-type"));
        problem.setTitle("지원하지 않는 미디어 타입");
        problem.setProperty("code", "UNSUPPORTED_MEDIA_TYPE");
        problem.setProperty("errors", List.of());
        return problem;
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    ProblemDetail invalidParts() {
        return ApiExceptionHandler.invalidInput("image", "옷 정보와 사진 한 장을 함께 보내 주세요.");
    }
}
