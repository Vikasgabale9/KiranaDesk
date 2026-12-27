package com.kirana.identity.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ApplicationException;
import com.kirana.identity.api.IdentityRequests;
import com.kirana.identity.api.IdentityResponses;
import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.infrastructure.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
public class AccountService {
    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final IdentityMapper mapper;
    private final AuditService audit;
    private final RefreshTokenService refreshTokens;
    public AccountService(UserAccountRepository users, PasswordEncoder encoder, IdentityMapper mapper, AuditService audit, RefreshTokenService refreshTokens) {
        this.users=users; this.encoder=encoder; this.mapper=mapper; this.audit=audit; this.refreshTokens=refreshTokens;
    }
    @Transactional(readOnly=true)
    public IdentityResponses.UserView getProfile(UUID userId) { return mapper.user(requireUser(userId)); }
    @Transactional
    public IdentityResponses.UserView updateProfile(UUID userId, IdentityRequests.UpdateProfileRequest request) {
        UserAccount user=requireUser(userId);
        user.updateProfile(request.fullName());
        audit.record(null,userId,"PROFILE_UPDATED","USER",userId,"User profile updated");
        return mapper.user(user);
    }
    @Transactional
    public void changePassword(UUID userId, IdentityRequests.ChangePasswordRequest request) {
        AuthService.validatePasswordBytes(request.newPassword());
        UserAccount user=requireUser(userId);
        if (!encoder.matches(request.currentPassword(),user.getPasswordHash())) throw new ApplicationException("CURRENT_PASSWORD_INVALID","Current password is incorrect.",HttpStatus.BAD_REQUEST);
        if (encoder.matches(request.newPassword(),user.getPasswordHash())) throw new ApplicationException("PASSWORD_UNCHANGED","New password must be different from the current password.",HttpStatus.BAD_REQUEST);
        user.changePassword(encoder.encode(request.newPassword()));
        refreshTokens.revokeAllForUser(userId);
        audit.record(null,userId,"PASSWORD_CHANGED","USER",userId,"Password changed");
    }
    private UserAccount requireUser(UUID id) { return users.findById(id).orElseThrow(() -> new ApplicationException("USER_NOT_FOUND","User account was not found.",HttpStatus.NOT_FOUND)); }
}
