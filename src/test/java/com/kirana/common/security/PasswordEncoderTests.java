package com.kirana.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordEncoderTests {

    @Test
    void passwordHashCanBeVerifiedWithoutStoringPlaintext() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        String rawPassword = "Correct-Horse-Battery-123!";
        String encodedPassword = encoder.encode(rawPassword);

        assertThat(encodedPassword).isNotEqualTo(rawPassword);
        assertThat(encoder.matches(rawPassword, encodedPassword)).isTrue();
        assertThat(encoder.matches("wrong-password", encodedPassword)).isFalse();
    }
}
