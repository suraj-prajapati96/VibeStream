package com.netflix.watchpartyservice.web;

import com.netflix.watchpartyservice.dto.ErrorMessage;
import com.netflix.watchpartyservice.service.PartyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class PartyExceptionHandler {

    @ExceptionHandler(PartyException.class)
    public ResponseEntity<ErrorMessage> party(PartyException e) {
        return ResponseEntity.status(e.status()).body(new ErrorMessage(e.status(), e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorMessage> unreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(new ErrorMessage(400, "Malformed request body"));
    }
}
