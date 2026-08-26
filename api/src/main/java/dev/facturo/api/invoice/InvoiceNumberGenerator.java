package dev.facturo.api.invoice;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Attribue les numéros de facture, séquentiels et sans trou par année.
 *
 * <p>Un {@code MAX(numéro) + 1} donnerait le même numéro à deux requêtes
 * concurrentes : les deux liraient la même valeur avant que l'une n'écrive. Ici
 * l'incrément se fait dans une seule instruction {@code INSERT … ON CONFLICT DO
 * UPDATE … RETURNING}, que PostgreSQL sérialise sur la ligne du compteur.
 *
 * <p>{@code Propagation.MANDATORY} : la méthode refuse de s'exécuter hors d'une
 * transaction. Un numéro consommé alors que la facture échoue à l'insertion
 * créerait un trou dans la numérotation.
 */
@Component
@RequiredArgsConstructor
public class InvoiceNumberGenerator {

	private static final String NEXT_VALUE =
			"""
			INSERT INTO invoice_sequence (year, last_value)
			VALUES (?, 1)
			ON CONFLICT (year) DO UPDATE SET last_value = invoice_sequence.last_value + 1
			RETURNING last_value
			""";

	private final JdbcTemplate jdbcTemplate;

	@Transactional(propagation = Propagation.MANDATORY)
	public String next(LocalDate issueDate) {
		int year = issueDate.getYear();
		Integer value = jdbcTemplate.queryForObject(NEXT_VALUE, Integer.class, year);
		if (value == null) {
			throw new IllegalStateException("Le compteur de factures n'a pas renvoyé de valeur.");
		}
		return "FA-%d-%04d".formatted(year, value);
	}
}
