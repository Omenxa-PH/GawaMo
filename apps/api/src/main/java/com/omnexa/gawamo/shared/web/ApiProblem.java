package com.omnexa.gawamo.shared.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;

record ApiProblem(String type, String title, int status, Code code, String detail,
                  String instance, UUID requestId) {
    enum Code {
        INVALID_INPUT, INVALID_CURSOR, AUTH_REQUIRED, FORBIDDEN, EMAIL_NOT_VERIFIED, CSRF_INVALID,
        STALE_VERSION, INVALID_TRANSITION, SLOT_UNAVAILABLE, REQUEST_ALREADY_BOOKED, QUOTE_EXPIRED, IDEMPOTENCY_CONFLICT, RATE_LIMITED, NOT_FOUND, FILE_TOO_LARGE, UNSUPPORTED_MEDIA,
        DEPENDENCY_UNAVAILABLE, CASH_RECORD_PENDING, CASH_AMOUNT_MISMATCH, INTERNAL_SERVER_ERROR
    }

    static ApiProblem forStatus(HttpStatus status, UUID id) {
        Code code = switch (status.value()) {
            case 404 -> Code.NOT_FOUND;
            case 413 -> Code.FILE_TOO_LARGE;
            case 415 -> Code.UNSUPPORTED_MEDIA;
            case 503 -> Code.DEPENDENCY_UNAVAILABLE;
            default -> status.is4xxClientError() ? Code.INVALID_INPUT : Code.INTERNAL_SERVER_ERROR;
        };
        return new ApiProblem("about:blank", status.getReasonPhrase(), status.value(), code,
                status.getReasonPhrase(), "urn:uuid:" + id, id);
    }
}
