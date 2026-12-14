package com.lzh.controller;

import com.lzh.service.NotificationStreamService;
import com.lzh.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequiredArgsConstructor
public class NotificationStreamController {
    private final NotificationStreamService streams;

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<Void> limit(org.springframework.web.server.ResponseStatusException error) {
        return org.springframework.http.ResponseEntity.status(error.getStatusCode()).build();
    }

    @GetMapping(value="/messages/stream",produces="text/event-stream")
    public SseEmitter stream(@RequestHeader("authorization") String token,HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering","no");
        response.setHeader("Cache-Control","no-cache");
        return streams.connect(UserHolder.getUser().getId(),token);
    }
}
