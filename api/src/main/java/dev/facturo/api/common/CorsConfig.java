package dev.facturo.api.common;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * En développement, le front passe par le proxy du serveur Angular : même
 * origine, aucun préflight. En production il est servi depuis un autre domaine,
 * d'où cette configuration.
 *
 * <p>Les origines sont listées explicitement plutôt qu'ouvertes en {@code *} :
 * l'API porte un jeton d'authentification, et un joker autoriserait n'importe
 * quel site à l'appeler depuis le navigateur d'un utilisateur connecté.
 */
@Configuration
public class CorsConfig {

	@Value("${facturo.cors.allowed-origins:http://localhost:4200}")
	private List<String> allowedOrigins;

	@Bean
	CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(allowedOrigins);
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		configuration.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", configuration);
		return source;
	}
}
