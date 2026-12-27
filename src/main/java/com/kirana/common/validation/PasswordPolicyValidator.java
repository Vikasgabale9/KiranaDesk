package com.kirana.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public final class PasswordPolicyValidator implements ConstraintValidator<ValidPassword, String> {
    @Override public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) return true; // @NotBlank handles required values.
        if (value.length() < 12 || value.getBytes(StandardCharsets.UTF_8).length > 72) return false;
        boolean upper = value.codePoints().anyMatch(Character::isUpperCase);
        boolean digit = value.codePoints().anyMatch(Character::isDigit);
        boolean special = value.codePoints().anyMatch(cp -> !Character.isLetterOrDigit(cp));
        return upper && digit && special;
    }
}
