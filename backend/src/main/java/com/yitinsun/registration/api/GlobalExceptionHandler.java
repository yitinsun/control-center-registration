package com.yitinsun.registration.api;

import com.yitinsun.registration.application.AuthFailedException;
import com.yitinsun.registration.application.DuplicateAccountException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex) {
        return ProblemWriter.problem(HttpStatus.BAD_REQUEST, "Bad Request", "Validation failed");
    }

    @ExceptionHandler(DuplicateAccountException.class)
    ProblemDetail duplicate(DuplicateAccountException ex) {
        return ProblemWriter.problem(
                HttpStatus.CONFLICT,
                "Conflict",
                "Email or username is already registered");
    }

    @ExceptionHandler(AuthFailedException.class)
    ProblemDetail auth(AuthFailedException ex) {
        return ProblemWriter.problem(HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication failed");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail notFound(NoResourceFoundException ex) {
        return ProblemWriter.problem(HttpStatus.NOT_FOUND, "Not Found", "Not found");
    }
}
