package com.homerepair.auth.google;

/** The verified claims of a Google ID token that the application uses. */
public record GoogleIdentity(String subject, String email, boolean emailVerified, String name) {}
