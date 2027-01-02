package com.ipdeon.config;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import com.ipdeon.savedproduct.application.ProductDeleteService;
import com.ipdeon.savedproduct.application.ProductQueryService;
import com.ipdeon.savedproduct.application.ProductService;
import com.ipdeon.savedproduct.application.ProductUpdateService;
import com.ipdeon.savedproduct.presentation.ProductController;
import com.ipdeon.wardrobe.application.ClothingCreateService;
import com.ipdeon.wardrobe.application.ClothingDeleteService;
import com.ipdeon.wardrobe.application.ClothingImageQueryService;
import com.ipdeon.wardrobe.application.ClothingQueryService;
import com.ipdeon.wardrobe.application.ClothingUpdateService;
import com.ipdeon.wardrobe.presentation.ClothingController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {ClothingController.class, ProductController.class},
        properties = "logging.level.com.ipdeon.common.web.ApiExceptionHandler=DEBUG")
@Import(SecurityConfig.class)
@MockitoBean(types = {ClothingQueryService.class, ClothingCreateService.class, ClothingUpdateService.class,
        ClothingDeleteService.class, ProductQueryService.class, ProductUpdateService.class, ProductDeleteService.class})
@ExtendWith(OutputCaptureExtension.class)
class PhotoResponseTest {
    @Autowired MockMvc mvc;
    @MockitoBean ClothingImageQueryService images;
    @MockitoBean ProductService products;

    private ResultActions photo(String resource) throws Exception {
        return mvc.perform(get("/api/v1/" + resource + "/1/image")
                .with(oauth2Login().attributes(a -> a.put("memberId", 42L))));
    }

    private void assertDisconnect(CapturedOutput output) {
        assertThat(output.getAll()).contains("DEBUG", "클라이언트 연결 종료로 응답 전송 중단")
                .doesNotContain(" ERROR ", "HttpMessageNotWritableException");
    }

    @Test void clothingClientAbort(CapturedOutput output) throws Exception {
        doAnswer(call -> { throw new AsyncRequestNotUsableException("flush", new ClientAbortException()); })
                .when(images).read(42L, 1L);
        photo("clothes").andExpect(content().bytes(new byte[0]));
        assertDisconnect(output);
    }

    @Test void nestedProductClientAbort(CapturedOutput output) throws Exception {
        var abort = new ClientAbortException(new IOException("socket"));
        doAnswer(call -> { throw new AsyncRequestNotUsableException("flush", new IOException(abort)); })
                .when(products).image(42L, 1L);
        photo("saved-products").andExpect(content().bytes(new byte[0]));
        assertDisconnect(output);
    }

    @Test void committedPngDoesNotGetASecondBody(CapturedOutput output) throws Exception {
        byte[] prefix = {(byte) 0x89, 'P', 'N', 'G'};
        doAnswer(call -> {
            var attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            var response = attributes.getResponse();
            response.setContentType("image/png");
            response.getOutputStream().write(prefix);
            response.flushBuffer();
            throw new AsyncRequestNotUsableException("flush", new ClientAbortException());
        }).when(images).read(42L, 1L);
        var response = photo("clothes").andExpect(content().bytes(prefix)).andReturn().getResponse();
        assertThat(response.isCommitted()).isTrue();
        assertDisconnect(output);
    }

    private void assertServerError(String resource, CapturedOutput output) throws Exception {
        var response = photo(resource).andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR")).andReturn().getResponse();
        assertThat(response.getContentAsString()).doesNotContain("private-detail");
        assertThat(output.getAll()).contains(" ERROR ", "API 요청 처리 실패").doesNotContain("private-detail");
    }

    @Test void fileReadFailure(CapturedOutput output) throws Exception {
        when(images.read(42L, 1L)).thenThrow(new UncheckedIOException(new IOException("private-detail")));
        assertServerError("clothes", output);
    }

    @Test void databaseFailure(CapturedOutput output) throws Exception {
        when(products.image(42L, 1L)).thenThrow(new DataAccessResourceFailureException("private-detail"));
        assertServerError("saved-products", output);
    }

    @Test void unknownTransportFailure(CapturedOutput output) throws Exception {
        doAnswer(call -> { throw new AsyncRequestNotUsableException("flush", new IOException("private-detail")); })
                .when(images).read(42L, 1L);
        photo("clothes").andExpect(content().bytes(new byte[0]));
        assertThat(output.getAll()).contains(" ERROR ", "응답 전송 실패", "java.io.IOException")
                .doesNotContain("private-detail", "HttpMessageNotWritableException");
    }
}
