package dev.facturo.api.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param jwtSecret clé HMAC ; doit faire au moins 256 bits pour HS256.
 * @param jwtTtlMinutes durée de validité d'un jeton.
 */
@ConfigurationProperties(prefix = "facturo.security")
public record JwtProperties(String jwtSecret, long jwtTtlMinutes) {

	public JwtProperties {
		if (jwtSecret == null || jwtSecret.getBytes().length < 32) {
			throw new IllegalStateException(
					"facturo.security.jwt-secret doit faire au moins 32 octets (256 bits) pour HS256.");
		}
		if (jwtTtlMinutes <= 0) {
			throw new IllegalStateException("facturo.security.jwt-ttl-minutes doit être positif.");
		}
	}
}
