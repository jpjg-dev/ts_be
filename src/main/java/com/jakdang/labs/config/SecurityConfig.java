package com.jakdang.labs.config;

import com.fasterxml.jackson.databind.ObjectMapper;
//import com.jakdang.labs.security.oauth.service.CustomOAuth2UserService;
//import com.jakdang.labs.security.oauth.handler.OAuth2AuthenticationFailureHandler;
//import com.jakdang.labs.security.oauth.handler.OAuth2AuthenticationSuccessHandler;
//import com.jakdang.labs.security.oauth.service.HttpCookieOAuth2AuthorizationRequestRepository;
import com.jakdang.labs.security.service.CustomUserDetailsService;
import com.jakdang.labs.api.jungeun.service.AdminLjeSvc;
import com.jakdang.labs.api.jungeun.service.CmsAccessLogLjeSvc;
import com.jakdang.labs.api.jungeun.service.UserTesserisLjeSvc;
import com.jakdang.labs.entity.UserTesseris;
import com.jakdang.labs.security.jwt.*;
import com.jakdang.labs.security.jwt.service.LogoutService;
import com.jakdang.labs.security.jwt.service.TokenService;
import com.jakdang.labs.security.jwt.utils.JwtUtil;
import com.jakdang.labs.security.jwt.utils.TokenUtils;
import com.jakdang.labs.api.auth.service.RefreshTokenService;
import com.jakdang.labs.api.auth.repository.UserTokenRepository;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    // 상수로 public URL 패턴 정의
    public static final String[] PUBLIC_URLS = {
        "/api/auth/signUp",
        "/api/auth/refresh",
        "/api/auth/join-sns",
        "/api/auth/join-sns2",
        "/refresh",
        "/api/public/**",
        "/oauth2/authorization/**",
        "/oauth/callback", 
        "/login/oauth2/code/**",
        "/ws/**", "/ws/chat/**",
        "/api/channel/all",
        "/api/channel/active",
        "/api/signin/**",
        "/api/address/**",
        "/api/passwordfind/**"  
    };
    // .requestMatchers("/ws/**").permitAll()
    public static final String[] SWAGGER_URLS = {
            "/swagger-ui/**",
            "/api-docs/**",
            "/swagger-resources/**",
            "/v3/api-docs/**"
    };

    public static final String[] ACTUATOR_URLS = {
            "/actuator/health",
            "/actuator/metrics",
            "/actuator/metrics/**"
    };

    public static final String[] GET_PUBLIC_URLS = {
            "/api/posts",
            "/api/posts/comments/*",
            "/api/organizations/recommended",
            "/api/organizations/detail/*"
    };

    public static final String[] POST_PUBLIC_URLS = {
            "/api/v2/file/findAll"
    };

    private final JwtUtil jwtUtil;
    private final TokenUtils tokenUtils;
    private final TokenService tokenService;
    private final LogoutService logoutService;
    private final ObjectMapper objectMapper;
    private final CustomUserDetailsService userDetailsService;
    // (**0715 정은 추가...service 호출하려고 LoginFilter에 생성자 추가했더니 이것도 수정해야된대용..)
    private final UserTesserisLjeSvc userTesserisSvc;
    private final AdminLjeSvc adminSvc;
    private final CmsAccessLogLjeSvc cmsLogSvc;
    private final RefreshTokenService refreshTokenService;
    private final UserTokenRepository userTokenRepository;

    // private final CustomOAuth2UserService customOAuth2UserService;
    // private final OAuth2AuthenticationSuccessHandler
    // oAuth2AuthenticationSuccessHandler;
    // private final OAuth2AuthenticationFailureHandler
    // oAuth2AuthenticationFailureHandler;

    // private final HttpCookieOAuth2AuthorizationRequestRepository
    // httpCookieOAuth2AuthorizationRequestRepository;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(32, 32, 1, 1 << 12, 3);
    }

    @Bean
    public AuthenticationManager authenticationManager() throws Exception {
        DaoAuthenticationProvider userAuthProvider = new DaoAuthenticationProvider();
        userAuthProvider.setUserDetailsService(userDetailsService);
        userAuthProvider.setPasswordEncoder(passwordEncoder());
        return new ProviderManager(List.of(userAuthProvider));
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, AuthenticationManager authenticationManager)
            throws Exception {
        // CSRF 비활성화 및 세션 관리 설정
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        http
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setContentType("application/json;charset=UTF-8");
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.getWriter().write("{\"error\": \"Unauthorized\", \"message\": \"인증되지 않은 사용자.\"}");
                        }));

        // OAUTH 설정
        // http
        // .oauth2Login(oauth2 -> oauth2
        // .authorizationEndpoint(endpoint -> endpoint
        // .baseUri("/oauth2/authorization")
        // .authorizationRequestRepository(httpCookieOAuth2AuthorizationRequestRepository))
        // .redirectionEndpoint(endpoint -> endpoint
        // .baseUri("/login/oauth2/code/*"))
        // .userInfoEndpoint(userInfo -> userInfo
        // .userService(customOAuth2UserService))
        // .loginPage("/api/auth/login"));
        // .successHandler(oAuth2AuthenticationSuccessHandler)
        // .failureHandler(oAuth2AuthenticationFailureHandler));

        // 인증/인가 설정
        http
                .authorizeHttpRequests(auth -> auth
                        // 비동기 디스패치(StreamingResponseBody 등)는 최초 REQUEST에서 이미 인가됨.
                        // SS6는 기본적으로 ASYNC 디스패치도 재검사하는데, JWTFilter(OncePerRequestFilter)는
                        // async 디스패치를 스킵해 SecurityContext가 비어 Access Denied가 난다 → ASYNC는 통과시킨다.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers(PUBLIC_URLS).permitAll()
                        .requestMatchers(SWAGGER_URLS).permitAll()
                        .requestMatchers(HttpMethod.GET, ACTUATOR_URLS).permitAll()
                        .requestMatchers(HttpMethod.GET, GET_PUBLIC_URLS).permitAll()
                        .requestMatchers(HttpMethod.POST, POST_PUBLIC_URLS).permitAll()
                        .requestMatchers("/api/master/**").hasAnyRole("ADMIN", "TEACHER")
                        .requestMatchers("/ws/**", "/ws/adminchat/**", "/api/ws/adminchat/**",
                                "/api/springboot/ws/adminchat/**", "/springboot/api/ws/adminchat/**",
                                "/api/ws/notifications/**", "/ws/notifications/**",
                                "/springboot/api/ws/notifications/**", "/api/springboot/ws/notifications/**")
                        .permitAll()
                        .anyRequest().authenticated());

        // 필터 설정
        http
                .addFilterBefore(new JWTFilter(jwtUtil, tokenUtils, refreshTokenService), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new LogoutFilter(logoutService, tokenUtils, objectMapper, jwtUtil, userTesserisSvc, cmsLogSvc, userTokenRepository), JWTFilter.class)
                // (**0715 정은 수정...service 호출하려고 LoginFilter에 생성자 추가했더니 이것도 수정해야된대용..)
                .addFilterAt(new LoginFilter(authenticationManager, tokenService, tokenUtils, objectMapper,
                        userTesserisSvc, adminSvc, cmsLogSvc), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(frontendUrl, "http://localhost:7001", "https://jakdanglabs.com",
                "https://admin.jakdanglabs.com", "http://localhost:3000", "http://localhost:3001")); // 프론트엔드 도메인 설정
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(Arrays.asList(
                "Authorization",
                "Content-Type",
                "X-Requested-With",
                "Accept",
                "Origin",
                "Access-Control-Request-Method",
                "Access-Control-Request-Headers",
                "User-Type"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        configuration.setExposedHeaders(Arrays.asList(
                "Set-Cookie",
                "Authorization",
                "Access-Control-Allow-Credentials",
                "Access-Control-Allow-Origin"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
