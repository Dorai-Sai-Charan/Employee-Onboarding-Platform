package com.eop.auth.repository;

import java.util.List;
import java.util.Optional;
import com.eop.auth.entity.Session;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionRepository extends JpaRepository<Session, Long> {

    Optional<Session> findByRefreshTokenHash(String refreshTokenHash);

    List<Session> findByUserIdAndRevokedFalse(Long userId);

}
