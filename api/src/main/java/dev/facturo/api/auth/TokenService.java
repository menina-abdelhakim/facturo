package dev.facturo.api.auth;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TokenService {

	private final JwtEncoder encoder;
	private final JwtProperties properties;
	private final Clock clock;

	/**
	 * Émet un jeton signé pour l'utilisateur authentifié.
	 *
	 * <p>Les rôles sont placés dans une revendication {@code roles} sans le
	 * préfixe {@code ROLE_} : le préfixe est une convention interne à Spring
	 * Security, il n'a pas à fuir dans le contrat du jeton.
	 */
	public IssuedToken issue(Authentication authentication) {
		Instant now = Instant.now(clock);
		Instant expiresAt = now.plus(properties.jwtTtlMinutes(), ChronoUnit.MINUTES);

		String roles =
				authentication.getAuthorities().stream()
						.map(GrantedAuthority::getAuthority)
						.map(authority -> authority.replaceFirst("^ROLE_", ""))
						.reduce((a, b) -> a + " " + b)
						.orElse("");

		JwtClaimsSet claims =
				JwtClaimsSet.builder()
						.issuer("facturo")
						.issuedAt(now)
						.expiresAt(expiresAt)
						.subject(authentication.getName())
						.claim("roles", roles)
						.build();

		// L'en-tête doit déclarer HS256 : sans lui, NimbusJwtEncoder cherche une clé
		// RSA et échoue avec « Failed to select a JWK signing key ».
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new IssuedToken(value, expiresAt);
	}

	public record IssuedToken(String value, Instant expiresAt) {}
}
