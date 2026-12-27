# Password policy

New passwords must contain at least 12 Unicode characters, at least one uppercase letter, at least one digit, and at least one non-letter/digit character. Their UTF-8 representation must be no more than 72 bytes because BCrypt only processes the first 72 input bytes.

The server enforces this policy for owner registration, invitation acceptance, and authenticated password changes. Request DTO validation returns the standard `VALIDATION_FAILED` response with a password field error. Service-layer checks provide defense in depth before BCrypt encoding. Login deliberately does not apply the new-password policy: existing accounts remain able to authenticate with their existing password, subject to BCrypt's byte limit.

No password hashes, plaintext passwords, or submitted password values are included in validation messages or logs. BCrypt remains configured with work factor 12.

## Verification

Run `mvn clean test` from the project root. The focused validator tests are in `src/test/java/com/kirana/common/validation/PasswordPolicyValidatorTests.java`.
