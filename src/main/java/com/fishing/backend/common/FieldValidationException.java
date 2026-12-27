package com.fishing.backend.common;

import java.util.Map;

/** Client-correctable validation errors that are not expressible as Bean Validation annotations. */
public class FieldValidationException extends RuntimeException {
    private final Map<String, String> fieldErrors;

    public FieldValidationException(String field, String message) {
        this(Map.of(field, message));
    }

    public FieldValidationException(Map<String, String> fieldErrors) {
        super("Проверьте поля формы.");
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
