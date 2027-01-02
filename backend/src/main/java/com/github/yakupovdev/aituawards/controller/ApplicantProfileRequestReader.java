package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.exception.FieldValidationException;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.request.UpdateApplicantProfileRequestDto;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.type.LogicalType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
class ApplicantProfileRequestReader {

    private static final List<String> DATE_FIELDS = List.of("birthDate", "positionAppointedAt", "aituTenureStartedAt");

    private final ObjectReader reader;
    private final Validator validator;

    ApplicantProfileRequestReader(ObjectMapper json, Validator validator) {
        this.reader = json.rebuild()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .withCoercionConfig(LogicalType.Textual, config -> config
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
                .build()
                .readerFor(UpdateApplicantProfileRequestDto.class);
        this.validator = validator;
    }

    UpdateApplicantProfileRequestDto read(JsonNode body) {
        if (!body.isObject()) {
            throw new FieldValidationException(Map.of("body", "Profile must be a JSON object"));
        }
        for (String field : DATE_FIELDS) {
            JsonNode value = body.path(field);
            if (!value.isMissingNode() && !value.isNull() && !value.isString()) {
                throw new FieldValidationException(Map.of(field, "Date must use the YYYY-MM-DD format"));
            }
        }

        UpdateApplicantProfileRequestDto request;
        try {
            request = reader.readValue(body);
        } catch (JacksonException exception) {
            String message = exception instanceof UnrecognizedPropertyException ? "Unknown field" : "Invalid value";
            throw new FieldValidationException(Map.of(fieldPath(exception), message));
        }

        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            Map<String, String> errors = new LinkedHashMap<>();
            violations.forEach(violation -> errors.putIfAbsent(
                    fieldPath(violation.getPropertyPath()), violation.getMessage()));
            throw new FieldValidationException(errors);
        }
        return request;
    }

    private static String fieldPath(Path validationPath) {
        var path = new StringBuilder();
        for (Path.Node node : validationPath) {
            if (node.getIndex() != null) {
                path.append('[').append(node.getIndex()).append(']');
            }
            if (node.getKind() == ElementKind.PROPERTY) {
                if (!path.isEmpty()) {
                    path.append('.');
                }
                path.append(node.getName());
            }
        }
        return path.toString();
    }

    private static String fieldPath(JacksonException exception) {
        var path = new StringBuilder();
        for (var reference : exception.getPath()) {
            if (reference.getPropertyName() != null) {
                if (!path.isEmpty()) {
                    path.append('.');
                }
                path.append(reference.getPropertyName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.isEmpty() ? "body" : path.toString();
    }
}
