package dev.facturo.api.common;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {

	/**
	 * Le temps est injecté plutôt que lu via {@code Instant.now()} au fil du code :
	 * un test peut alors figer « aujourd'hui » et vérifier qu'une facture bascule
	 * en retard le bon jour, sans attendre.
	 */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}
}
