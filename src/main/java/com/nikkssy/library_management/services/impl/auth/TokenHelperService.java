package com.nikkssy.library_management.services.impl.auth;

public interface TokenHelperService {

    String generateSecureToken();

    String hashToken(String rawToken);
}
