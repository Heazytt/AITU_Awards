package com.github.yakupovdev.aituawards.exception;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void returnsBusinessErrorInCommonFormat() {
        var response = handler.handleBusinessException(
                new NotFoundException("User not found"), request());

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("User not found", response.getBody().message());
        assertEquals("/api/users/1", response.getBody().path());
        assertEquals(404, response.getBody().status());
    }

    @Test
    void returnsValidationErrorsByField() throws NoSuchMethodException {
        Method method = GlobalExceptionHandlerTest.class.getDeclaredMethod(
                "endpoint", CreateUserRequestDto.class);
        var bindingResult = new BeanPropertyBindingResult(new Object(), "user");
        bindingResult.addError(new FieldError("user", "email", "must be a valid email"));
        var exception = new MethodArgumentNotValidException(
                new MethodParameter(method, 0), bindingResult);

        var response = handler.handleMethodArgumentNotValid(
                exception, new HttpHeaders(), HttpStatus.BAD_REQUEST, request());
        ErrorResponseDto body = (ErrorResponseDto) response.getBody();

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(body);
        assertEquals("must be a valid email", body.fieldErrors().get("email"));
        assertEquals("Validation failed", body.message());
    }

    @Test
    void returnsGenericErrorWithoutExposingExceptionDetails() throws Exception {
        var response = handler.handleUnexpected(new IllegalStateException("database secret"), request());

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Internal server error", response.getBody().message());
    }

    @Test
    void leavesSecurityExceptionsToSpringSecurity() {
        var exception = new AccessDeniedException("denied");

        assertEquals(exception, assertThrows(AccessDeniedException.class,
                () -> handler.handleUnexpected(exception, request())));
    }

    private ServletWebRequest request() {
        return new ServletWebRequest(new MockHttpServletRequest("POST", "/api/users/1"));
    }

    @SuppressWarnings("unused")
    private void endpoint(CreateUserRequestDto request) {
    }
}
