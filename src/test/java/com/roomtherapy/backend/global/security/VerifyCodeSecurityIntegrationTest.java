package com.roomtherapy.backend.global.security;

import com.roomtherapy.backend.domain.user.entity.Role;
import com.roomtherapy.backend.domain.user.entity.User;
import com.roomtherapy.backend.domain.user.repository.UserRepository;
import com.roomtherapy.backend.global.security.jwt.JwtProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class VerifyCodeSecurityIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    private MockMvc mockMvc;
    private User user;
    private String accessToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        user = userRepository.save(User.builder()
                .kakaoId("verify-sec-" + UUID.randomUUID())
                .nickname("검증보안유저")
                .role(Role.USER)
                .build());
        accessToken = jwtProvider.createAccessToken(user.getId(), user.getEmail(), user.getRole().name());
        redisTemplate.delete("rate:verify-code:user:" + user.getId());
    }

    @Test
    @DisplayName("비로그인 상태에서 /api/goods/verify-code 호출 시 401 Unauthorized로 차단된다")
    void verifyCode_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/goods/verify-code")
                        .param("code", "ANY-CODE"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("인증코드 사전 검증 API를 1분에 15회 초과 호출 시 429 Too Many Requests로 차단된다")
    void verifyCode_exceedsRateLimit_returns429() throws Exception {
        for (int i = 0; i < 15; i++) {
            mockMvc.perform(get("/api/goods/verify-code")
                            .cookie(new Cookie("accessToken", accessToken))
                            .param("code", "CODE-" + i))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/goods/verify-code")
                        .cookie(new Cookie("accessToken", accessToken))
                        .param("code", "CODE-OVER"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_429_01"));
    }
}
