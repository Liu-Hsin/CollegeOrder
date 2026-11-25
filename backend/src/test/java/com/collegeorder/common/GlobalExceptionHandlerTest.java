package com.collegeorder.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 校验全局异常处理的「路径不存在」分支。
 *
 * <p>这组用例是回归护栏：公网部署时任何拼错的 /api/** 路径都必须返回 404，
 * 一旦有人把兜底顺序改错，这里会立刻失败，而不是等到线上看到 500 才发现。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("静态资源处理器抛出的 NoResourceFoundException 返回 404 而不是 500")
    void noResourceFoundShouldBe404() {
        // Spring 7 的签名是 (HttpMethod, resourcePath, detail)
        NoResourceFoundException ex = new NoResourceFoundException(
                HttpMethod.GET, "api/admin/orders", "No static resource api/admin/orders");

        ResponseEntity<ApiResponse<Void>> response = handler.handleNoHandler(ex);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(ErrorCode.NOT_FOUND.getCode(), response.getBody().code());
        assertEquals("接口不存在", response.getBody().message());
    }

    @Test
    @DisplayName("开启 throw-exception-if-no-handler-found 时的 NoHandlerFoundException 同样返回 404")
    void noHandlerFoundShouldBe404() {
        NoHandlerFoundException ex = new NoHandlerFoundException("GET", "/api/nope", new HttpHeaders());

        ResponseEntity<ApiResponse<Void>> response = handler.handleNoHandler(ex);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(ErrorCode.NOT_FOUND.getCode(), response.getBody().code());
    }

    @Test
    @DisplayName("其他未知异常仍然落到 500，不能被 404 分支吃掉")
    void unexpectedExceptionShouldStay500() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleUnexpected(new IllegalStateException("boom"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(ErrorCode.INTERNAL_ERROR.getCode(), response.getBody().code());
        // 客户端不能看到内部细节
        assertEquals("服务器内部错误，请稍后重试", response.getBody().message());
    }
}
