package com.matreshka.chat_service.delivery.http;

import com.matreshka.chat_service.application.port.IChatService;
import com.matreshka.chat_service.delivery.http.dto.CreateRoomRequestDTO;
import com.matreshka.chat_service.delivery.http.dto.MessageResponseDTO;
import com.matreshka.chat_service.delivery.http.dto.RoomResponseDTO;
import com.matreshka.chat_service.internal.configs.SecurityConfig;
import com.matreshka.chat_service.internal.exceptions.ConflictException;
import com.matreshka.chat_service.internal.exceptions.ForbiddenException;
import com.matreshka.chat_service.internal.exceptions.NotFoundException;
import com.matreshka.chat_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
@Import(SecurityConfig.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccessDeniedHandler accessDeniedHandler;
    @MockitoBean
    private IChatService chatService;
    @MockitoBean
    private IJwtProvider jwtProvider;

    private static Cookie authCookie() {
        return new Cookie("access_token", "token");
    }

    private void authenticateAs(String userId) {
        when(jwtProvider.isValidToken("token")).thenReturn(true);
        when(jwtProvider.extractUserId("token")).thenReturn(userId);
    }

    @Test
    void createRoomReturns201WithRoomId() throws Exception {
        authenticateAs("a");
        CreateRoomRequestDTO request = new CreateRoomRequestDTO("a", "b", UUID.fromString("11111111-1111-1111-1111-111111111111"));
        when(chatService.getOrCreateRoom(request, "a")).thenReturn("a:b");

        mockMvc.perform(post("/api/chat/get-or-create-room")
                        .cookie(authCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userA\":\"a\",\"userB\":\"b\",\"productId\":\"11111111-1111-1111-1111-111111111111\"}"))
                .andExpect(status().isCreated())
                .andExpect(content().string("a:b"));
    }

    @Test
    void malformedJsonReturns400ErrorBody() throws Exception {
        authenticateAs("a");
        mockMvc.perform(post("/api/chat/get-or-create-room")
                        .cookie(authCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userA\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный формат запроса"));

        verifyNoInteractions(chatService);
    }

    @Test
    void createRoomConflictReturns409ErrorBody() throws Exception {
        authenticateAs("a");
        when(chatService.getOrCreateRoom(any(), any())).thenThrow(new ConflictException("self"));

        mockMvc.perform(post("/api/chat/get-or-create-room")
                        .cookie(authCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userA\":\"a\",\"userB\":\"a\",\"productId\":\"11111111-1111-1111-1111-111111111111\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("self"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("X-Trace-Id"));
    }

    @Test
    void userRoomsUsesAuthenticatedUserFromCookie() throws Exception {
        authenticateAs("u1");
        when(chatService.getUserRooms("u1")).thenReturn(List.of(new RoomResponseDTO("u1", "u2", "p")));

        mockMvc.perform(get("/api/chat/user-rooms").cookie(authCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userA").value("u1"))
                .andExpect(jsonPath("$[0].userB").value("u2"));
    }

    @Test
    void getRoomForbiddenReturns403() throws Exception {
        authenticateAs("u3");
        when(chatService.getRoom("a:b", "u3")).thenThrow(new ForbiddenException("no"));

        mockMvc.perform(get("/api/chat/room/a:b").cookie(authCookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("no"));
    }

    @Test
    void getMissingRoomReturns404() throws Exception {
        authenticateAs("u1");
        when(chatService.getRoom("a:b", "u1")).thenThrow(new NotFoundException("missing"));

        mockMvc.perform(get("/api/chat/room/a:b").cookie(authCookie()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("missing"));
    }

    @Test
    void searchMessagesReturnsMatches() throws Exception {
        authenticateAs("a");
        when(chatService.searchMessages("a:b", "hi", "a"))
                .thenReturn(List.of(new MessageResponseDTO("m1", "a", "a:b", "hi there", false, LocalDateTime.of(2026, 1, 1, 12, 0))));

        mockMvc.perform(get("/api/chat/search-messages/a:b").param("query", "hi").cookie(authCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("m1"))
                .andExpect(jsonPath("$[0].message").value("hi there"));
    }

    @Test
    void anonymousChatRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/chat/search-messages/a:b").param("query", "hi"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/chat/get-or-create-room")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userA\":\"a\",\"userB\":\"b\",\"productId\":\"x\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(chatService);
    }

    @Test
    void setReadDelegatesWithAuthenticatedUser() throws Exception {
        authenticateAs("u1");

        mockMvc.perform(patch("/api/chat/messages/m1/read").param("roomId", "a:b").cookie(authCookie()))
                .andExpect(status().isOk());

        verify(chatService).setRead("a:b", "m1", "u1");
    }

    @Test
    void unexpectedErrorReturns500WithoutDetails() throws Exception {
        authenticateAs("u1");
        doThrow(new IllegalStateException("db down")).when(chatService).setRead("a:b", "m1", "u1");

        mockMvc.perform(patch("/api/chat/messages/m1/read").param("roomId", "a:b").cookie(authCookie()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Внутренняя ошибка сервера"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist());
    }

    @Test
    void unauthenticatedRequestToProtectedPathReturns401() throws Exception {
        mockMvc.perform(get("/protected"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));
    }

    @Test
    void accessDeniedHandlerWritesRussianJson() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        accessDeniedHandler.handle(new MockHttpServletRequest(), response, new AccessDeniedException("Access Denied"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).isEqualTo("application/json;charset=UTF-8");
        assertThat(response.getContentAsString()).isEqualTo("{\"message\":\"Доступ запрещён\"}");
    }

    @Test
    void createRoomWithMalformedProductIdIsBadRequest() throws Exception {
        authenticateAs("a");

        mockMvc.perform(post("/api/chat/get-or-create-room")
                        .cookie(authCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userA\":\"a\",\"userB\":\"b\",\"productId\":\"None\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(chatService);
    }
}
