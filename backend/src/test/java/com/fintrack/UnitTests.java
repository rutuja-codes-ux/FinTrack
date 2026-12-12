package com.fintrack;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.security.AuthRateLimitFilter;
import com.fintrack.security.JwtService;
import com.fintrack.service.CurrencyService;
import com.fintrack.service.MailNotificationService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnitTests {

    @Mock private JavaMailSender mailSender;
    @Mock private FilterChain filterChain;

    @Test
    void currencyServiceConvertsAccurately() {
        CurrencyService service = new CurrencyService();
        assertThat(service.listSupported()).hasSizeGreaterThanOrEqualTo(10);
        assertThat(service.isSupported("usd")).isTrue();
        assertThat(service.isSupported("XYZ")).isFalse();

        BigDecimal same = service.convert(new BigDecimal("100"), "USD", "USD");
        assertThat(same).isEqualByComparingTo("100.00");

        BigDecimal usdToInr = service.convert(new BigDecimal("10.00"), "USD", "INR");
        assertThat(usdToInr).isEqualByComparingTo("845.00");

        BigDecimal nullAmount = service.convert(null, "USD", "EUR");
        assertThat(nullAmount).isEqualByComparingTo("0");
    }

    @Test
    void jwtServiceGeneratesAndValidatesTokens() {
        assertThatThrownBy(() -> new JwtService("too-short", 60000))
            .isInstanceOf(IllegalArgumentException.class);

        JwtService jwt = new JwtService("super-secure-secret-key-at-least-32-bytes-long-1234", 900000);
        UUID userId = UUID.randomUUID();
        String token = jwt.generateAccessToken(userId, "test@fintrack.io", "USER");

        assertThat(jwt.isTokenValid(token)).isTrue();
        assertThat(jwt.extractUserId(token)).isEqualTo(userId);
        assertThat(jwt.getAccessExpirationSeconds()).isEqualTo(900L);
        assertThat(jwt.isTokenValid("malformed.token.here")).isFalse();
    }

    @Test
    void authRateLimiterEnforcesLimitOnAuthPaths() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(2, new ObjectMapper().findAndRegisterModules());

        // Non-auth endpoint skips filter
        MockHttpServletRequest apiReq = new MockHttpServletRequest("GET", "/api/v1/accounts");
        apiReq.setRemoteAddr("10.0.0.1");
        filter.doFilter(apiReq, new MockHttpServletResponse(), filterChain);

        // Auth endpoint allows first 2, blocks 3rd with 429
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest authReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            authReq.setRemoteAddr("10.0.0.2");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(authReq, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedReq.setRemoteAddr("10.0.0.2");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, filterChain);
        assertThat(blockedRes.getStatus()).isEqualTo(429);
        verify(filterChain, times(3)).doFilter(any(), any());
    }

    @Test
    void mailNotificationServiceRespectsEnabledFlag() {
        MailNotificationService mailService = new MailNotificationService(mailSender);
        ReflectionTestUtils.setField(mailService, "mailEnabled", false);
        mailService.sendEmail("user@fintrack.io", "Subject", "Body");
        verifyNoInteractions(mailSender);

        ReflectionTestUtils.setField(mailService, "mailEnabled", true);
        ReflectionTestUtils.setField(mailService, "mailFrom", "noreply@fintrack.local");
        mailService.sendEmail("user@fintrack.io", "Subject", "Body");
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }
}
