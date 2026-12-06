package com.nikkssy.library_management.config.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nikkssy.library_management.config.rateLimit.RateLimitIpFilter;
import com.nikkssy.library_management.config.rateLimit.RateLimitPolicyResolver;
import com.nikkssy.library_management.config.rateLimit.RateLimitUserFilter;
import com.nikkssy.library_management.security.jwthandler.CustomAccessDeniedHandler;
import com.nikkssy.library_management.security.jwthandler.CustomAuthenticationEntryPoint;
import com.nikkssy.library_management.security.oAuthHandler.GoogleAuthFailureHandler;
import com.nikkssy.library_management.security.oAuthHandler.GoogleAuthSuccessHandler;
import com.nikkssy.library_management.services.helper.ratelimit.RateLimitEnforcer;
import com.nikkssy.library_management.services.helper.security.jwt.CustomUserDetailsService;
import com.nikkssy.library_management.services.helper.security.oAuth.CustomOidcUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomAuthenticationEntryPoint authenticationEntryPoint;
    private final CustomAccessDeniedHandler accessDeniedHandler;
    private final CustomOidcUserService customOidcUserService;
    private final GoogleAuthSuccessHandler googleAuthSuccessHandler;
    private final GoogleAuthFailureHandler googleAuthFailureHandler;

    @Bean
    public PasswordEncoder bCryptPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider(
            CustomUserDetailsService customUserDetailsService,
            PasswordEncoder passwordEncoder
    ) {

        DaoAuthenticationProvider provider =
                new DaoAuthenticationProvider(customUserDetailsService);

        provider.setPasswordEncoder(passwordEncoder);

        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration configuration
    ) throws Exception {
        return configuration.getAuthenticationManager();
    }


    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            DaoAuthenticationProvider authenticationProvider,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            @Qualifier("auth-jwtDecoder") JwtDecoder jwtDecoder,
            RateLimitIpFilter rateLimitIpFilter,
            RateLimitUserFilter rateLimitUserFilter
    ) throws Exception {

        return http

                // JWT API: stateless authentication
                .csrf(csrf -> csrf.disable())

                .authenticationProvider(authenticationProvider)

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(authorize -> authorize

                        // ==================================
                        // PUBLIC AUTHENTICATION ENDPOINTS
                        // ==================================

                        .requestMatchers(
                                "/api/auth/signup",
                                "/api/auth/login",
                                "/api/auth/refresh-token",
                                "/api/auth/logout",

                                // Password reset
                                "/api/auth/forgot-password",
                                "/api/auth/reset-password",

                                // Local email and phone OTP
                                "/api/auth/otp/email/resend",
                                "/api/auth/otp/email/verify",
                                "/api/auth/otp/phone/send",
                                "/api/auth/otp/phone/verify",

                                // OTP authentication
                                "/api/auth/otp/login/email/send",
                                "/api/auth/otp/login/email/verify",
                                "/api/auth/otp/login/phone/send",
                                "/api/auth/otp/login/phone/verify",

                                // Admin authentication
                                "/api/admin/auth/login",
                                "/api/auth/registration/resume",
                                "/api/admin/auth/refresh-token",
                                "/api/admin/auth/logout",

                                // Public subscription plans
                                "/api/subscription-plans"
                        ).permitAll()

                        // ==================================
                        // SWAGGER DOCUMENTATION
                        // ==================================

                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**"
                        ).permitAll()

                        // ==================================
                        // PAYMENT GATEWAY WEBHOOKS
                        // ==================================

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/payments/webhook/razorpay",
                                "/api/payments/webhook/stripe"
                        ).permitAll()

                        // ==================================
                        // AUTHENTICATED ENDPOINTS
                        // ==================================

                        .requestMatchers(
                                "/api/auth/logout-all"
                        ).authenticated()

                        // ==================================
                        // ADMIN ENDPOINTS
                        // ==================================

                        .requestMatchers(
                                "/api/admin/**"
                        ).hasRole("ADMIN")

                        // ==================================
                        // ALL OTHER API ENDPOINTS
                        // ==================================

                        .requestMatchers(
                                "/api/**"
                        ).authenticated()

                        .anyRequest().permitAll()
                )

                // ==================================
                // CUSTOM EXCEPTION HANDLERS
                // ==================================

                .exceptionHandling(exception -> exception

                        .authenticationEntryPoint(
                                authenticationEntryPoint
                        )

                        .accessDeniedHandler(
                                accessDeniedHandler
                        )
                )

                // ==================================
                // JWT VALIDATION
                // ==================================

                .oauth2ResourceServer(oauth2 -> oauth2

                        .authenticationEntryPoint(
                                authenticationEntryPoint
                        )

                        .jwt(jwt -> jwt

                                .decoder(jwtDecoder)

                                .jwtAuthenticationConverter(
                                        jwtAuthenticationConverter
                                )
                        )
                )

                // ==================================
                // CORS CONFIGURATION
                // ==================================

                .cors(cors ->
                        cors.configurationSource(
                                corsConfigurationSource()
                        )
                )

                // ==================================
                // CUSTOM RATE LIMITING FILTERS
                // ==================================

                .addFilterBefore(
                        rateLimitIpFilter,
                        UsernamePasswordAuthenticationFilter.class
                )

                .addFilterAfter(
                        rateLimitUserFilter,
                        BearerTokenAuthenticationFilter.class
                )

                .build();
    }



    @Bean
    @Order(1)
    public SecurityFilterChain oauth2SecurityFilterChain(
            HttpSecurity http,
            RateLimitIpFilter rateLimitIpFilter,
            RateLimitUserFilter rateLimitUserFilter
    ) throws Exception {

        return http

                .securityMatcher(
                        "/oauth2/**",
                        "/login/oauth2/**",

                        // Google phone registration and verification
                        "/api/auth/phone/register",
                        "/api/auth/phone/verify"
                )
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.IF_REQUIRED
                        )
                )

                .authorizeHttpRequests(auth -> auth

                        // Google phone registration requires
                        // an authenticated Google session.
                        .requestMatchers(
                                "/api/auth/phone/register",
                                          "/api/auth/phone/verify"
                        ).authenticated()

                        // OAuth2 authorization and callback endpoints.
                        .anyRequest().permitAll()
                )

                .oauth2Login(oauth2 -> oauth2

                        .userInfoEndpoint(userInfo ->
                                userInfo.oidcUserService(
                                        customOidcUserService
                                )
                        )

                        .successHandler(googleAuthSuccessHandler)

                        .failureHandler(googleAuthFailureHandler)
                )

                .cors(cors ->
                        cors.configurationSource(
                                corsConfigurationSource()
                        )
                )

                .addFilterBefore(
                        rateLimitIpFilter,
                        OAuth2AuthorizationRequestRedirectFilter.class
                )

                .addFilterAfter(
                        rateLimitUserFilter,
                        SecurityContextHolderFilter.class
                )

                .build();
    }

    @Value("${app.frontend.base-url}")
    private String frontendBaseUrl;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        return request -> {
            CorsConfiguration cfs = new CorsConfiguration();
            cfs.setAllowCredentials(true);
            cfs.addAllowedOrigin(frontendBaseUrl);
            cfs.setAllowedMethods(List.of("*"));
            cfs.setAllowedHeaders(List.of("*"));
            cfs.setExposedHeaders(List.of("Authorization"));
            cfs.setMaxAge(3600L);
            return cfs;
        };
    }



    // =========================
    // JWT Authorities Converter
    // =========================

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("roles");

        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        return converter;
    }



    @Bean
    public RateLimitIpFilter rateLimitIpFilter(
            RateLimitPolicyResolver policyResolver,
            RateLimitEnforcer rateLimitEnforcer,
            ObjectMapper objectMapper
    ) {
        return new RateLimitIpFilter(
                policyResolver,
                rateLimitEnforcer,
                objectMapper
        );
    }

    @Bean
    public FilterRegistrationBean<RateLimitIpFilter>
    rateLimitIpFilterRegistration(RateLimitIpFilter filter) {

        FilterRegistrationBean<RateLimitIpFilter> registration =
                new FilterRegistrationBean<>(filter);

        // The filter must run through Spring Security only.
        registration.setEnabled(false);

        return registration;
    }

    @Bean
    public RateLimitUserFilter rateLimitUserFilter(
            RateLimitPolicyResolver policyResolver,
            RateLimitEnforcer rateLimitEnforcer,
            ObjectMapper objectMapper
    ) {
        return new RateLimitUserFilter(
                policyResolver,
                rateLimitEnforcer,
                objectMapper
        );
    }

    @Bean
    public FilterRegistrationBean<RateLimitUserFilter>
    rateLimitUserFilterRegistration(RateLimitUserFilter filter) {

        FilterRegistrationBean<RateLimitUserFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }

}