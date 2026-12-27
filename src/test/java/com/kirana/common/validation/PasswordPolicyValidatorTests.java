package com.kirana.common.validation;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
class PasswordPolicyValidatorTests {
 private final PasswordPolicyValidator validator=new PasswordPolicyValidator();
 @Test void acceptsCompliantPassword(){assertThat(validator.isValid("Strong-Pass-123",null)).isTrue();}
 @Test void rejectsShortPassword(){assertThat(validator.isValid("Short-1A!",null)).isFalse();}
 @Test void rejectsMissingUppercase(){assertThat(validator.isValid("strong-password-123!",null)).isFalse();}
 @Test void rejectsMissingNumber(){assertThat(validator.isValid("Strong-password!!",null)).isFalse();}
 @Test void rejectsMissingSpecialCharacter(){assertThat(validator.isValid("StrongPassword123",null)).isFalse();}
 @Test void rejectsMoreThan72Utf8Bytes(){assertThat(validator.isValid("A"+"é".repeat(36)+"1!",null)).isFalse();}
 @Test void acceptsExactly72Utf8Bytes(){assertThat(validator.isValid("A"+"é".repeat(34)+"1!",null)).isTrue();}
 @Test void nullIsHandledByNotBlankConstraint(){assertThat(validator.isValid(null,null)).isTrue();}
}
