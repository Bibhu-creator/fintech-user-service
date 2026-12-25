package com.fintech.user.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.Set;

@Getter
@Builder
public class UserRolesResponse {

    private Long userId;
    private Set<String> roles;
    private Set<String> permissions;
}