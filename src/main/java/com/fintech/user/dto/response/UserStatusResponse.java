package com.fintech.user.dto.response;

import com.fintech.user.domain.UserStatus;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class UserStatusResponse {

    private Long userId;
    private UserStatus status;
    private boolean isActive;
    private boolean canTransact;
}