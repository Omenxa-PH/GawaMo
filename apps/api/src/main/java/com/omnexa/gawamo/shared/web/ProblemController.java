package com.omnexa.gawamo.shared.web;

import java.util.UUID;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
final class ProblemController implements ErrorController {
    @RequestMapping("/error")
    ResponseEntity<ApiProblem> error(HttpServletRequest request) {
        Integer raw = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatus status = raw == null ? HttpStatus.NOT_FOUND : HttpStatus.resolve(raw);
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        UUID id = (UUID) request.getAttribute(RequestIdFilter.ATTRIBUTE);
        if (id == null) {
            id = UUID.randomUUID();
        }
        return ResponseEntity.status(status)
                .header("X-Request-ID", id.toString())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblem.forStatus(status, id));
    }
}
