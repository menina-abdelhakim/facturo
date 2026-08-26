package dev.facturo.api.common;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.DispatcherType;
import dev.facturo.api.auth.JwtProperties;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

	private static final String HMAC = "HmacSHA256";

	@Bean
	SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationConverter converter)
			throws Exception {
		return http
				// Sans argument, Spring Security prend le bean nommé exactement
				// "corsConfigurationSource". L'injecter par type serait ambigu :
				// HandlerMappingIntrospector implémente la même interface.
				.cors(org.springframework.security.config.Customizer.withDefaults())
				// Aucun cookie de session : un jeton porté par l'en-tête Authorization
				// n'est pas envoyé automatiquement par le navigateur, il n'y a donc pas
				// de CSRF à protéger.
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(
						auth ->
								// Spring redirige une erreur vers /error, qui ne correspond pas à
								// /api/** et tomberait donc sur le denyAll final : chaque 404 ou 500
								// ressortirait en 403, masquant la cause réelle.
								auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
										.requestMatchers("/api/auth/login").permitAll()
										// Supprimer efface définitivement : réservé aux administrateurs.
										.requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("ADMIN")
										.requestMatchers("/api/**").authenticated()
										.anyRequest().denyAll())
				.oauth2ResourceServer(
						oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
				.build();
	}

	/** Traduit la revendication {@code roles} en autorités Spring Security. */
	@Bean
	JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName("roles");
		authorities.setAuthorityPrefix("ROLE_");

		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}

	@Bean
	JwtEncoder jwtEncoder(JwtProperties properties) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey(properties)));
	}

	@Bean
	JwtDecoder jwtDecoder(JwtProperties properties) {
		return NimbusJwtDecoder.withSecretKey(secretKey(properties))
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
	}

	private SecretKeySpec secretKey(JwtProperties properties) {
		return new SecretKeySpec(properties.jwtSecret().getBytes(), HMAC);
	}

	@Bean
	AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
			throws Exception {
		return configuration.getAuthenticationManager();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
