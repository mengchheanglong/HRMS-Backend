package com.kit.hrms.security;

import java.util.Optional;
import java.util.UUID;

/** Implemented by the auth module. */
public interface SessionVerifier {

    /** Empty when the session has ended or the account is not active (AUTH-05). */
    Optional<AuthenticatedUser> verify(UUID userId, UUID sessionId);
}
