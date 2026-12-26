package com.github.yakupovdev.aituawards.exception;

import org.hibernate.exception.ConstraintViolationException;

public final class DatabaseConstraints {

    private DatabaseConstraints() {
    }

    public static String violatedConstraint(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && violation.getConstraintName() != null) {
                return violation.getConstraintName();
            }
        }
        return "";
    }
}
