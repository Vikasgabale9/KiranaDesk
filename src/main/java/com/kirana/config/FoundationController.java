package com.kirana.config;

import com.kirana.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/foundation")
public class FoundationController {

    @GetMapping("/status")
    public ApiResponse<FoundationStatus> status(HttpServletRequest request) {
        return ApiResponse.success(
                "Backend foundation is available.",
                new FoundationStatus("AVAILABLE", "backend-foundation"),
                request.getRequestURI()
        );
    }

    @GetMapping("/owner-check")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<FoundationStatus> ownerCheck(HttpServletRequest request) {
        return ApiResponse.success(
                "Owner authorization confirmed.",
                new FoundationStatus("AUTHORIZED", "owner-only"),
                request.getRequestURI()
        );
    }

    public record FoundationStatus(String status, String milestone) {
    }
}
