package com.kirana.identity.infrastructure;

import com.kirana.identity.domain.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    @Query("select u from UserAccount u where (u.email is not null and lower(u.email) = lower(:identifier)) or (u.phone is not null and u.phone = :identifier)")
    Optional<UserAccount> findByLoginIdentifier(@Param("identifier") String identifier);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByPhone(String phone);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);
    boolean existsByPhoneAndIdNot(String phone, UUID id);
}
