package com.github.yakupovdev.aituawards.exception;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponseDto> handleBusinessException(BusinessException exception,
                                                                     WebRequest request) {
        Map<String, String> fieldErrors = exception instanceof FieldValidationException validation
                ? validation.getFieldErrors() : Map.of();
        return ResponseEntity.status(exception.getStatus())
                .body(error(exception.getStatus(), exception.getMessage(), request, fieldErrors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponseDto> handleConstraintViolation(ConstraintViolationException exception,
                                                                       WebRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        exception.getConstraintViolations().forEach(violation -> fieldErrors.putIfAbsent(
                violation.getPropertyPath().toString(), validationMessage(violation.getMessage())));
        return ResponseEntity.badRequest()
                .body(error(HttpStatus.BAD_REQUEST, "Validation failed", request, fieldErrors));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDto> handleUnexpected(Exception exception,
                                                              WebRequest request) throws Exception {
        if (exception instanceof AuthenticationException || exception instanceof AccessDeniedException) {
            throw exception;
        }
        log.error("Unhandled API exception", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(error(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", request, Map.of()));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
                                                                    HttpHeaders headers, HttpStatusCode status,
                                                                    WebRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fieldError.getField(), validationMessage(fieldError.getDefaultMessage()));
        }
        return ResponseEntity.status(status)
                .headers(headers)
                .body(error(status, "Validation failed", request, fieldErrors));
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        exception.getParameterValidationResults().forEach(result -> {
            String name = result.getMethodParameter().getParameterName();
            if (name == null) {
                name = "arg" + result.getMethodParameter().getParameterIndex();
            }
            String field = name;
            result.getResolvableErrors().forEach(validationError ->
                    fieldErrors.putIfAbsent(field, validationMessage(validationError.getDefaultMessage())));
        });
        return ResponseEntity.status(status)
                .headers(headers)
                .body(error(status, "Validation failed", request, fieldErrors));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
                                                               HttpHeaders headers, HttpStatusCode status,
                                                               WebRequest request) {
        String message;
        if (status.is5xxServerError()) {
            log.error("API request failed", exception);
            message = "Internal server error";
        } else if (exception instanceof ErrorResponse response && response.getBody().getDetail() != null) {
            message = response.getBody().getDetail();
        } else {
            message = statusText(status);
        }
        return ResponseEntity.status(status)
                .headers(headers)
                .body(error(status, message, request, Map.of()));
    }

    private ErrorResponseDto error(HttpStatusCode status, String message, WebRequest request,
                                   Map<String, String> fieldErrors) {
        String path = request instanceof ServletWebRequest servletRequest
                ? servletRequest.getRequest().getRequestURI() : request.getDescription(false);
        return new ErrorResponseDto(Instant.now(), status.value(), statusText(status),
                message, path, Map.copyOf(fieldErrors));
    }

    private String statusText(HttpStatusCode status) {
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        return knownStatus != null ? knownStatus.getReasonPhrase() : "HTTP " + status.value();
    }

    private String validationMessage(String message) {
        return message != null ? message : "Invalid value";
    }
}
