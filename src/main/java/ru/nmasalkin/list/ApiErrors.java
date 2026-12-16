package ru.nmasalkin.list;

import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
class ApiErrors {
    record Error(String message) {}

    @ExceptionHandler(ApiProblem.class)
    ResponseEntity<Error> problem(ApiProblem exception) {
        return ResponseEntity.status(exception.status()).body(new Error(exception.getMessage()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Error> malformed() {
        return ResponseEntity.badRequest().body(new Error("Проверьте формат данных."));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Error> validation(MethodArgumentNotValidException failure) {
        var first = failure.getBindingResult().getFieldError();
        String message = first == null ? "Проверьте поля формы." : first.getDefaultMessage();
        return ResponseEntity.badRequest().body(new Error(message));
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<Error> storage() {
        return ResponseEntity.status(503).body(new Error("Хранилище недоступно. Повторите попытку позже."));
    }
}
