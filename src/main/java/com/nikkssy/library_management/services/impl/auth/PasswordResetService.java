package com.nikkssy.library_management.services.impl.auth;

public interface PasswordResetService {
    void forgotPassword(String email);
    void resetPassword(String token, String newPassword);
}
