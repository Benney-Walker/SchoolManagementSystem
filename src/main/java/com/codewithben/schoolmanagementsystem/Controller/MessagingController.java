package com.codewithben.schoolmanagementsystem.Controller;

import com.codewithben.schoolmanagementsystem.DTO.Broadcast.SmsRequest;
import com.codewithben.schoolmanagementsystem.Service.BroadcastService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/message")
public class MessagingController {

    private final BroadcastService broadcastService;

    @PostMapping("/v1/broadcast-sms")
    public ResponseEntity<?> smsRequest(@Valid @RequestBody SmsRequest smsRequest) {

        broadcastService.broadcastCustomBulkSms(smsRequest);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PostMapping("/v1/broadcast-email")
    public ResponseEntity<?> emailRequest() {
        return ResponseEntity.notFound().build();
    }
}
