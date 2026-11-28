package com.cravedash.auth.dto;

public record AuthResponse(String token, String username, String role) {
}
