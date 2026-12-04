package br.project.mywallet.application.auth;

import java.util.UUID;
import br.project.mywallet.application.dto.AccessTokenResponse;

public interface AccessTokenIssuer {
    AccessTokenResponse issue(UUID userUuid);
}
