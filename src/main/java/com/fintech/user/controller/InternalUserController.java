package com.fintech.user.controller;

import com.fintech.common.response.ApiResponse;
import com.fintech.user.dto.response.UserRolesResponse;
import com.fintech.user.dto.response.UserStatusResponse;
import com.fintech.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/internal/users")
@RequiredArgsConstructor
public class InternalUserController {

    private final UserService userService;

    /**
     * Called by account-service before opening an account.
     * Checks if user is ACTIVE and can transact.
     */
    @GetMapping("/{id}/status")
    public ResponseEntity<ApiResponse<UserStatusResponse>> getUserStatus(
            @PathVariable Long id) {

        log.info("Internal status check for user: {}", id);

        UserStatusResponse response = userService.getUserStatus(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * Called by loan-service before processing loan application.
     * Returns user's roles and permissions.
     */
    @GetMapping("/{id}/roles")
    public ResponseEntity<ApiResponse<UserRolesResponse>> getUserRoles(
            @PathVariable Long id) {

        log.info("Internal roles check for user: {}", id);

        UserRolesResponse response = userService.getUserRoles(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
