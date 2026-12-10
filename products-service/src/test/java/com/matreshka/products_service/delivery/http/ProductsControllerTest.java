package com.matreshka.products_service.delivery.http;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import com.matreshka.products_service.delivery.http.dto.UpdateVideoInAdvertRequestDTO;
import com.matreshka.products_service.application.port.IProductsService;
import com.matreshka.products_service.internal.infrastructure.exception.ForbiddenException;
import com.matreshka.products_service.internal.infrastructure.exception.NotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductsControllerTest {

    private final IProductsService productsService = mock(IProductsService.class);
    private final UUID id = UUID.randomUUID();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProductsController(productsService))
                .setControllerAdvice(new ProductsControllerAdvice())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user-1", null, List.of()));
        MDC.put("traceId", "trace-123");
        MDC.put("spanId", "span-456");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void deletePassesAuthenticatedUserAsOwner() throws Exception {
        mvc.perform(delete("/api/adverts/{id}", id)).andExpect(status().isOk());

        verify(productsService).delete(id, "user-1");
    }

    @Test
    void forbiddenDeleteReturns403WithoutTraceContext() throws Exception {
        doThrow(new ForbiddenException("нет прав")).when(productsService).delete(id, "user-1");

        mvc.perform(delete("/api/adverts/{id}", id))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("нет прав"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("traceparent"));
    }

    @Test
    void deleteMissingAdvertReturns404() throws Exception {
        doThrow(new NotFoundException("Объявление не найдено")).when(productsService).delete(id, "user-1");

        mvc.perform(delete("/api/adverts/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Объявление не найдено"));
    }

    @Test
    void getMissingOrArchivedAdvertReturns404() throws Exception {
        when(productsService.getOne(id)).thenReturn(Optional.empty());

        mvc.perform(get("/api/adverts/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Объявление не найдено"));
    }

    @Test
    void elasticFailureOnDeleteReturns500WithoutTraceContext() throws Exception {
        doThrow(new UncheckedIOException(new IOException("es down"))).when(productsService).delete(id, "user-1");

        mvc.perform(delete("/api/adverts/{id}", id))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("traceparent"));
    }

    @Test
    void searchIoFailureReturnsErrorWithoutTraceContext() throws Exception {
        when(productsService.search(any())).thenThrow(new IOException("boom"));

        mvc.perform(post("/api/adverts/search").contentType(MediaType.APPLICATION_JSON).content("{\"take\":10}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Ошибка внешнего сервиса"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("traceparent"));
    }

    @Test
    void validationFailureReturnsFieldErrorsWithoutTraceContext() throws Exception {
        mvc.perform(post("/api/adverts").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.category").value("Категория обязательна"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("traceparent"));
        verifyNoInteractions(productsService);
    }

    @Test
    void unexpectedExceptionReturnsGenericMessage() throws Exception {
        when(productsService.getOne(id)).thenThrow(new IllegalStateException("db password leaked"));

        mvc.perform(get("/api/adverts/{id}", id))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Внутренняя ошибка сервера"));
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mvc.perform(post("/api/adverts").contentType(MediaType.APPLICATION_JSON).content("{bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный запрос"));
        verifyNoInteractions(productsService);
    }

    @Test
    void nonUuidIdReturns400() throws Exception {
        mvc.perform(get("/api/adverts/{id}", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный запрос"));
        verifyNoInteractions(productsService);
    }

    @Test
    void unsupportedMethodReturns405() throws Exception {
        mvc.perform(put("/api/adverts/{id}", id))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value("Метод не поддерживается"));
    }

    @Test
    void unsupportedMediaTypeReturns415() throws Exception {
        mvc.perform(post("/api/adverts").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Неподдерживаемый формат данных"));
    }

    @Test
    void patchReadsVideoLinkFromJsonBody() throws Exception {
        mvc.perform(patch("/api/adverts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + id + "\",\"videoId\":\"m1\"}"))
                .andExpect(status().isNoContent());

        verify(productsService).updateVideoId(new UpdateVideoInAdvertRequestDTO(id, "m1"), "user-1");
    }

    @Test
    void patchWithoutVideoIdIsBadRequest() throws Exception {
        mvc.perform(patch("/api/adverts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + id + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productsService);
    }
}
