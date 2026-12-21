package com.kit.hrms.modules.auth.dto;

public record TokenResponse(String accessToken, String tokenType, long expiresIn, boolean mustChangePassword) {
}
