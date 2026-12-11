package com.supplytrace.shared;

import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidDto(MethodArgumentNotValidException ex) {
        var problem=ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Request validation failed.");
        problem.setProperty("errors",ex.getBindingResult().getFieldErrors().stream()
            .map(e -> java.util.Map.of("field",e.getField(),"message",e.getDefaultMessage()==null?"Invalid value":e.getDefaultMessage())).toList());
        return problem;
    }
    @ExceptionHandler({ConstraintViolationException.class,HttpMessageNotReadableException.class})
    ProblemDetail malformedRequest(Exception ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Invalid request content.");
    }
}
