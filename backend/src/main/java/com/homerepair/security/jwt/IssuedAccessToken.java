package com.homerepair.security.jwt;

public record IssuedAccessToken(String token, long expiresInSeconds) {}
