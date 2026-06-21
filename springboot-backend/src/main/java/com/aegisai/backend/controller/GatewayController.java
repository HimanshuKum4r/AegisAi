package com.aegisai.backend.controller;

import com.aegisai.backend.service.GatewayService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/gateway")
@CrossOrigin(origins = "*")
public class GatewayController {

    @Autowired
    private GatewayService gatewayService;

    @PostMapping("/chat")
    public ResponseEntity<?> processChat(@RequestBody Map<String, Object> payload, HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        String userEmail = (String) request.getAttribute("userEmail");

        String departmentId = (String) payload.get("departmentId");
        String provider = (String) payload.getOrDefault("provider", "Gemini");
        String model = (String) payload.getOrDefault("model", "gemini-1.5-pro");
        String prompt = (String) payload.get("prompt");

        if (departmentId == null || prompt == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "departmentId and prompt fields are required."));
        }

        try {
            GatewayService.GatewayResponse res = gatewayService.handleChat(userEmail, tenantId, departmentId, provider, model, prompt);
            return ResponseEntity.ok(res);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("message", "Gateway Processing failed: " + e.getMessage()));
        }
    }
}
