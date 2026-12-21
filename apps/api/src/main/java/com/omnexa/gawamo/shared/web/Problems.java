package com.omnexa.gawamo.shared.web;

import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
class Problems {
    @ExceptionHandler(Failure.class)
    ResponseEntity<ApiProblem> failure(Failure error, HttpServletRequest request) {
        UUID id = (UUID) request.getAttribute(RequestIdFilter.ATTRIBUTE);
        HttpStatus status = HttpStatus.valueOf(error.status);
        var response = ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (error.status == 429) response.header("Retry-After", "60");
        return response.body(new ApiProblem("about:blank", status.getReasonPhrase(), error.status,
                ApiProblem.Code.valueOf(error.code), status.getReasonPhrase(), "urn:uuid:" + id, id));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MultipartException.class, MissingServletRequestParameterException.class, MissingRequestHeaderException.class, DataAccessException.class})
    ResponseEntity<ApiProblem> translate(Exception e, HttpServletRequest request) {
        return failure(switch (e) {
            case MaxUploadSizeExceededException ignored -> new Failure(413, "FILE_TOO_LARGE");
            case DuplicateKeyException ignored -> Failure.conflict();
            case DataAccessException ignored -> Failure.unavailable();
            default -> Failure.invalid();
        }, request);
    }
}
