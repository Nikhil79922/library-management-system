package com.nikkssy.library_management.services.businessLogic.auth;

import com.nikkssy.library_management.dto.users.UserResponse;
import com.nikkssy.library_management.dto.auth.request.*;
import com.nikkssy.library_management.dto.auth.response.RegistrationResponse;
import com.nikkssy.library_management.entity.UserAuthProvider;
import com.nikkssy.library_management.entity.enums.AuthProvider;
import com.nikkssy.library_management.entity.enums.OtpPurpose;
import com.nikkssy.library_management.entity.enums.Role;
import com.nikkssy.library_management.exception.*;
import com.nikkssy.library_management.dto.auth.response.AuthResult;
import com.nikkssy.library_management.entity.RefreshToken;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.exception.IllegalArgumentException;
import com.nikkssy.library_management.mapper.auth.AuthResultMapper;
import com.nikkssy.library_management.mapper.UserMapper;
import com.nikkssy.library_management.model.CustomUserDetails;
import com.nikkssy.library_management.repository.UserAuthProviderRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.helper.otp.OtpService;
import com.nikkssy.library_management.services.helper.security.jwt.JwtService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import com.nikkssy.library_management.services.impl.auth.RefreshTokenService;
import com.nikkssy.library_management.services.impl.email.EmailService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.lang.IllegalStateException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final AuthResultMapper authResultMapper;
    private final UserAuthProviderRepository userAuthProviderRepository;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final EmailService emailService;
    private final OtpService otpService;

    @Value("${app.frontend.base-url}")
    private String frontendBaseUrl;

    // SIGNUP
    @Override
    @Transactional
    public RegistrationResponse register(RegisterRequest registerRequest) {

        if (userRepository.existsByUsername(registerRequest.username())) {
            throw new IllegalArgumentException("Username already exists");
        }

        if (userRepository.existsByEmail(registerRequest.email())) {
            throw new IllegalArgumentException("Email already exists");
        }

        Users user = userMapper.toEntity(registerRequest);

        // CHANGED: a phone number can belong to only one account.
        if (userRepository.existsByCountryCodeAndPhone(
                user.getCountryCode(),
                user.getPhone()
        )) {
            throw new IllegalArgumentException("Phone number is already registered");
        }

        user.setPassword(
                passwordEncoder.encode(registerRequest.password())
        );

        // 1. Save user
        Users savedUser = userRepository.save(user);

        // 2. Create LOCAL authentication mapping
        UserAuthProvider authProvider =
                userMapper.toLocalAuthProvider(savedUser);

        savedUser.addAuthProvider(authProvider);
        userAuthProviderRepository.save(authProvider);

        // 3. Generate and send registration email OTP
        otpService.generateAndSendRegistrationEmailOtp(savedUser);

        // 4. Return pending registration response
        return authResultMapper.toRegistrationResponse(
                savedUser.getEmail(),
                false,
                false
        );
    }

    @Override
    @Transactional
    public void resendRegistrationOtp(String email) {

        Users user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        if (user.isEmailVerified()) {
            throw new IllegalArgumentException(
                    "Email is already verified"
            );
        }

        otpService.generateAndSendRegistrationEmailOtp(user);
    }


    @Override
    @Transactional
    public RegistrationResponse verifyEmailOtp(
            String email,
            String otp
    ) {

        // 1. Find user
        Users user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        // 2. Check whether email is already verified
        if (user.isEmailVerified()) {
            throw new IllegalArgumentException(
                    "Email is already verified"
            );
        }

        // 3. Verify registration email OTP
        otpService.verifyOtp(
                OtpPurpose.REGISTRATION_EMAIL,
                user.getEmail(),
                otp
        );

        // 4. Update verification status
        user.setEmailVerified(true);

        Users savedUser = userRepository.save(user);

        // 5. Return updated registration status
        return authResultMapper.toRegistrationResponse(
                savedUser.getEmail(),
                savedUser.isEmailVerified(),
                savedUser.isPhoneVerified()
        );
    }

    @Override
    @Transactional
    public RegistrationResponse sendPhoneOtp(String email) {

        Users user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        if (!user.isEmailVerified()) {
            throw new IllegalArgumentException(
                    "Please verify your email first"
            );
        }

        if (user.isPhoneVerified()) {
            throw new IllegalArgumentException(
                    "Phone number is already verified"
            );
        }

        if (user.getPhone() == null || user.getPhone().isBlank()) {
            throw new IllegalArgumentException(
                    "Phone number is not registered"
            );
        }

        otpService.generateAndLogRegistrationPhoneOtp(user);

        return authResultMapper.toRegistrationResponse(
                user.getEmail(),
                user.isEmailVerified(),
                user.isPhoneVerified()
        );
    }


    @Override
    @Transactional
    public AuthResult verifyPhoneOtp(
            String email,
            String otp
    ) {

        Users user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        if (!user.isEmailVerified()) {
            throw new IllegalArgumentException(
                    "Please verify your email first"
            );
        }

        if (user.isPhoneVerified()) {
            throw new IllegalArgumentException(
                    "Phone number is already verified"
            );
        }

        String identifier =
                user.getCountryCode() + ":" + user.getPhone();

        // 1. Verify phone OTP
        otpService.verifyOtp(
                OtpPurpose.REGISTRATION_PHONE,
                identifier,
                otp
        );

        // 2. Mark phone as verified
        user.setPhoneVerified(true);

        Users savedUser = userRepository.save(user);

        // 3. Generate access token
        String accessToken = jwtService.generateToken(savedUser);

        // 4. Generate refresh token
        var refreshToken =
                refreshTokenService.createRefreshToken(savedUser);

        // 5. Send welcome email
        sendWelcomeEmail(savedUser);

        // 6. Return authentication result
        return authResultMapper.toAuthResult(
                accessToken,
                refreshToken,
                savedUser
        );
    }


    @Override
    @Transactional
    public RegistrationResponse registerPhone(
            String googleSub,
            RegisterPhoneRequest request
    ) {

        UserAuthProvider provider = userAuthProviderRepository
                .findByProviderAndProviderId(
                        AuthProvider.GOOGLE,
                        googleSub
                )
                .orElseThrow(() ->
                        new OAuth2AuthenticationException(
                                "Google account not found"
                        )
                );

        Users user = provider.getUser();

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new IllegalArgumentException("Your account is disabled");
        }

        if (user.isPhoneVerified()) {
            throw new IllegalArgumentException(
                    "Phone number is already verified"
            );
        }

        // Prevent a phone number from being assigned to another user.
        boolean phoneExists = userRepository.existsByCountryCodeAndPhone(
                request.countryCode(),
                request.phone()
        );

        if (phoneExists) {
            throw new IllegalArgumentException(
                    "Phone number is already registered"
            );
        }

        user.setCountry(request.country());
        user.setCountryCode(request.countryCode());
        user.setCountrySortCode(request.countrySortCode());
        user.setPhone(request.phone());

        Users savedUser = userRepository.save(user);

        otpService.generateAndLogRegistrationPhoneOtp(savedUser);

        return authResultMapper.toRegistrationResponse(
                savedUser.getEmail(),
                savedUser.isEmailVerified(),
                savedUser.isPhoneVerified()
        );
    }


    // LOGIN
    @Override
    @Transactional
    public AuthResult login(LoginRequest loginRequest) {
try {
        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                loginRequest.usernameOrEmail(),
                                loginRequest.password()
                        )
                );

        CustomUserDetails userDetails =
                (CustomUserDetails) authentication.getPrincipal();

        Users user = userDetails.getUser();

        // CHANGED: tell the frontend which step is pending.
        if (!user.isEmailVerified()) {
            throw new RegistrationIncompleteException("EMAIL");
        }

        if (!user.isPhoneVerified()) {
            throw new RegistrationIncompleteException("PHONE");
        }

        // Generate access token.
        String accessToken = jwtService.generateToken(authentication);

        // Generate and persist refresh token.
        var refreshToken =
                refreshTokenService.createRefreshToken(user);

        return authResultMapper.toAuthResult(
                accessToken,
                refreshToken,
                user
        );
}catch (AuthenticationException exception) {
        throw new BadCredentialsException("Invalid username or password");
    }
    }

    // RESUME INCOMPLETE REGISTRATION
    @Override
    @Transactional
    public RegistrationResponse resumeRegistration(LoginRequest request) {

        // Password check first: only the account owner can trigger OTPs.
        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.usernameOrEmail(),
                                request.password()
                        )
                );

        Users user = ((CustomUserDetails) authentication.getPrincipal()).getUser();

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new AccessDeniedException("Account is disabled.");
        }

        if (user.isEmailVerified() && user.isPhoneVerified()) {
            throw new IllegalArgumentException(
                    "Registration is already complete. Please log in."
            );
        }

        // Start from the first pending step.
        if (!user.isEmailVerified()) {
            otpService.generateAndSendRegistrationEmailOtp(user);
        } else {
            return sendPhoneOtp(user.getEmail());
        }

        return authResultMapper.toRegistrationResponse(
                user.getEmail(),
                user.isEmailVerified(),
                user.isPhoneVerified()
        );
    }

    // REFRESH TOKEN
    @Override
    @Transactional
    public AuthResult refreshToken(String rawToken) {

        RefreshToken existingToken =
                refreshTokenService.validateRefreshToken(rawToken);

        Users user = existingToken.getUser();

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new IllegalStateException("User account is disabled");
        }

        refreshTokenService.revokeToken(rawToken);

        String accessToken = jwtService.generateToken(user);

        var newRefreshToken =
                refreshTokenService.createRefreshToken(user);

        return authResultMapper.toAuthResult(
                accessToken,
                newRefreshToken,
                user
        );
    }

    // LOGOUT
    @Override
    @Transactional
    public void logOut(String rawToken) {
        refreshTokenService.revokeToken(rawToken);
    }

    // LOGOUT ALL
    @Override
    @Transactional
    public int logOutAll(String userName) {
        return refreshTokenService.revokeAllUserTokens(userName);
    }

    // LOGIN WITH EMAIL OTP: SEND
    @Override
    @Transactional
    public void sendEmailLoginOtp(EmailOtpLoginRequest request) {
        // Any verification state is allowed; silent for unknown or disabled users.
        userRepository.findByEmailIgnoreCase(request.email().trim())
                .filter(user -> Boolean.TRUE.equals(user.getEnabled()))
                .ifPresent(otpService::generateAndSendLoginEmailOtp);
    }

    // LOGIN WITH EMAIL OTP: VERIFY
    // CHANGED: noRollbackFor also covers AccessDeniedException, so the
    // email stays verified when the phone step can't continue.
    @Override
    @Transactional(noRollbackFor = {
            RegistrationIncompleteException.class,
            AccessDeniedException.class
    })
    public AuthResult verifyEmailLoginOtp(VerifyEmailOtpLoginRequest request) {

        Users user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired OTP"));

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new IllegalArgumentException("Invalid or expired OTP");
        }

        otpService.verifyOtp(OtpPurpose.LOGIN_EMAIL, user.getEmail(), request.otp());

        // The OTP proves email ownership.
        user.setEmailVerified(true);

        // Phone pending (both unverified, or only the phone left): ask for the phone OTP.
        if (!user.isPhoneVerified()) {

            // CHANGED: Google user who never added a phone number.
            if (user.getPhone() == null || user.getPhone().isBlank()) {
                throw new AccessDeniedException(
                        "Please sign in with Google to finish adding your phone number."
                );
            }

            otpService.generateAndLogRegistrationPhoneOtp(user);
            throw new RegistrationIncompleteException("PHONE");
        }

        return issueTokens(user);
    }

    // LOGIN WITH PHONE OTP: SEND
    @Override
    @Transactional
    public void sendPhoneLoginOtp(PhoneOtpLoginRequest request) {

        userRepository.findByCountryCodeAndPhone(
                        request.countryCode().trim(),
                        request.phoneNumber().trim()
                )
                .filter(user -> Boolean.TRUE.equals(user.getEnabled()))
                .ifPresent(user -> {
                    // Email not verified: send the user through registration verification.
                    if (!user.isEmailVerified()) {
                        throw new RegistrationIncompleteException("EMAIL");
                    }
                    // Email verified: proceed, whether or not the phone is verified.
                    otpService.generateAndLogLoginPhoneOtp(user);
                });
    }

    // LOGIN WITH PHONE OTP: VERIFY
    @Override
    @Transactional
    public AuthResult verifyPhoneLoginOtp(VerifyPhoneOtpLoginRequest request) {

        Users user = userRepository.findByCountryCodeAndPhone(
                        request.countryCode().trim(),
                        request.phoneNumber().trim()
                )
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired OTP"));

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new IllegalArgumentException("Invalid or expired OTP");
        }

        if (!user.isEmailVerified()) {
            throw new RegistrationIncompleteException("EMAIL");
        }

        otpService.verifyOtp(
                OtpPurpose.LOGIN_PHONE,
                user.getCountryCode() + ":" + user.getPhone(),
                request.otp()
        );

        // The OTP proves phone ownership, so verify it and log in.
        user.setPhoneVerified(true);

        return issueTokens(user);
    }

    private AuthResult issueTokens(Users user) {

        String accessToken = jwtService.generateToken(user);

        var refreshToken = refreshTokenService.createRefreshToken(user);

        return authResultMapper.toAuthResult(
                accessToken,
                refreshToken,
                user
        );
    }

    @Override
    @Transactional
    public AuthResult adminLogin(LoginRequest request) {

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.usernameOrEmail(),
                                request.password()
                        )
                );

        CustomUserDetails userDetails =
                (CustomUserDetails) authentication.getPrincipal();

        Users user = userDetails.getUser();

        // Only ADMIN can log in through Admin authentication
        if (user.getRole() != Role.ADMIN) {
            throw new AccessDeniedException(
                    "You are not authorized to access the Admin portal."
            );
        }

        if (!Boolean.TRUE.equals(user.getEnabled()) ||
                !user.isEmailVerified() ||
                !user.isPhoneVerified()) {
            throw new AccessDeniedException(
                    "Admin account is disabled or not fully verified."
            );
        }

        String accessToken = jwtService.generateToken(authentication);

        var refreshToken = refreshTokenService.createRefreshToken(user);

        return authResultMapper.toAuthResult(
                accessToken,
                refreshToken,
                user
        );
    }

    @Override
    public UserResponse getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName().toString();
        Users userDetail = userRepository.findByUsername(username).orElseThrow(
                () -> new NotFoundException("User not found.")
        );

        if (!userDetail.getEnabled()) {
            throw new UserStatusException("Your account is inactive. Please contact support.");
        }

        return userMapper.toResponse(userDetail);

    }


    private void sendWelcomeEmail(Users user) {

        // A mail failure must not fail a successful registration.
        try {
            emailService.sendWelcomeEmail(
                    user.getEmail(),
                    user.getUsername(),
                    frontendBaseUrl
            );
        } catch (Exception e) {
            log.warn("Welcome email failed for user {}", user.getUsername(), e);
        }
    }
}