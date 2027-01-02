package com.github.yakupovdev.aituawards.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class FieldValidationException extends BusinessException {

    private final Map<String, String> fieldErrors;

    public FieldValidationException(Map<String, String> fieldErrors) {
        super(HttpStatus.BAD_REQUEST, "Validation failed");
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
