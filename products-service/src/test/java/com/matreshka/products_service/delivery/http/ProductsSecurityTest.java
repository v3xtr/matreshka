package com.matreshka.products_service.delivery.http;

import com.matreshka.products_service.application.port.IProductsService;
import com.matreshka.products_service.internal.configs.SecurityConfig;
import com.matreshka.products_service.internal.infrastructure.security.port.IJwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ProductsController.class)
@Import(SecurityConfig.class)
class ProductsSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IProductsService productsService;
    @MockitoBean
    private IJwtProvider jwtProvider;

    @Test
    void unauthenticatedRequestReturns401FromFilterChain() throws Exception {
        mockMvc.perform(delete("/api/adverts/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));
        verifyNoInteractions(productsService);
    }

    @Test
    void unauthenticatedFavoritesReturns401FromFilterChain() throws Exception {
        mockMvc.perform(get("/api/adverts/favorites"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));
        verifyNoInteractions(productsService);
    }
}
