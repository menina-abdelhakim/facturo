package dev.facturo.api.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class InvoiceTotalsTest {

	private static final int VAT_20 = 2000;
	private static final int VAT_10 = 1000;
	private static final int VAT_5_5 = 550;

	private static InvoiceTotals.Line line(String quantity, long unitPriceCents, int rate) {
		return new InvoiceTotals.Line(new BigDecimal(quantity), unitPriceCents, rate);
	}

	@Nested
	@DisplayName("cas simples")
	class Simple {

		@Test
		void an_empty_invoice_totals_zero() {
			InvoiceTotals totals = InvoiceTotals.of(List.of());
			assertThat(totals.totalExclVatCents()).isZero();
			assertThat(totals.totalVatCents()).isZero();
			assertThat(totals.totalInclVatCents()).isZero();
		}

		@Test
		void one_line_at_20_percent() {
			// 2 × 100,00 € = 200,00 € HT, TVA 40,00 €, TTC 240,00 €
			InvoiceTotals totals = InvoiceTotals.of(List.of(line("2", 10_000, VAT_20)));

			assertThat(totals.totalExclVatCents()).isEqualTo(20_000);
			assertThat(totals.totalVatCents()).isEqualTo(4_000);
			assertThat(totals.totalInclVatCents()).isEqualTo(24_000);
		}

		@Test
		void a_zero_rate_produces_no_vat() {
			InvoiceTotals totals = InvoiceTotals.of(List.of(line("1", 5_000, 0)));
			assertThat(totals.totalVatCents()).isZero();
			assertThat(totals.totalInclVatCents()).isEqualTo(5_000);
		}
	}

	@Nested
	@DisplayName("arrondis")
	class Rounding {

		@Test
		void vat_is_rounded_half_up_not_half_even() {
			// 0,05 € à 10 % = 0,005 € : l'arrondi commercial monte à 1 centime.
			// HALF_EVEN, le défaut de Java, descendrait à 0.
			InvoiceTotals totals = InvoiceTotals.of(List.of(line("1", 5, VAT_10)));
			assertThat(totals.totalVatCents()).isEqualTo(1);
		}

		@Test
		void vat_is_rounded_once_per_rate_not_once_per_line() {
			// Trois lignes à 0,03 € et 20 % : 0,006 € de TVA chacune.
			// Par ligne : 1 + 1 + 1 = 3 centimes.
			// Par taux  : 0,09 € × 20 % = 0,018 € → 2 centimes. C'est la règle.
			List<InvoiceTotals.Line> lines =
					List.of(line("1", 3, VAT_20), line("1", 3, VAT_20), line("1", 3, VAT_20));

			InvoiceTotals totals = InvoiceTotals.of(lines);

			assertThat(totals.totalExclVatCents()).isEqualTo(9);
			assertThat(totals.totalVatCents())
					.as("arrondi par taux, pas par ligne")
					.isEqualTo(2);
		}

		@Test
		void fractional_quantities_round_to_the_cent() {
			// 0,333 jour × 450,00 € = 149,85 € HT (149,850 arrondi)
			InvoiceTotals totals = InvoiceTotals.of(List.of(line("0.333", 45_000, VAT_20)));
			assertThat(totals.totalExclVatCents()).isEqualTo(14_985);
		}

		@Test
		void the_five_point_five_rate_is_exact() {
			// 5,5 % est représentable en points de base ; il ne le serait pas
			// avec un pourcentage stocké en entier.
			InvoiceTotals totals = InvoiceTotals.of(List.of(line("1", 10_000, VAT_5_5)));
			assertThat(totals.totalVatCents()).isEqualTo(550);
		}
	}

	@Nested
	@DisplayName("taux multiples")
	class MultipleRates {

		@Test
		void each_rate_is_totalled_separately() {
			InvoiceTotals totals = InvoiceTotals.of(
					List.of(line("1", 10_000, VAT_20), line("1", 20_000, VAT_10), line("2", 5_000, VAT_20)));

			// 20 % : 100,00 + 100,00 = 200,00 € → 40,00 €
			// 10 % : 200,00 €               → 20,00 €
			assertThat(totals.vatByRate()).containsEntry(VAT_20, 4_000L).containsEntry(VAT_10, 2_000L);
			assertThat(totals.totalExclVatCents()).isEqualTo(40_000);
			assertThat(totals.totalVatCents()).isEqualTo(6_000);
		}

		@Test
		void the_breakdown_always_sums_to_the_total() {
			InvoiceTotals totals = InvoiceTotals.of(
					List.of(line("3", 1_233, VAT_20), line("7", 899, VAT_5_5), line("1", 4_567, VAT_10)));

			long sum = totals.vatByRate().values().stream().mapToLong(Long::longValue).sum();
			assertThat(sum).isEqualTo(totals.totalVatCents());
			assertThat(totals.totalInclVatCents())
					.isEqualTo(totals.totalExclVatCents() + totals.totalVatCents());
		}
	}

	@Nested
	@DisplayName("entrées invalides")
	class Invalid {

		@Test
		void a_zero_or_negative_quantity_is_refused() {
			assertThatThrownBy(() -> line("0", 100, VAT_20))
					.isInstanceOf(IllegalArgumentException.class)
					.hasMessageContaining("quantité");
			assertThatThrownBy(() -> line("-1", 100, VAT_20))
					.isInstanceOf(IllegalArgumentException.class);
		}

		@Test
		void a_negative_price_is_refused() {
			assertThatThrownBy(() -> new InvoiceTotals.Line(BigDecimal.ONE, -1, VAT_20))
					.isInstanceOf(IllegalArgumentException.class)
					.hasMessageContaining("prix");
		}

		@Test
		void a_rate_above_one_hundred_percent_is_refused() {
			assertThatThrownBy(() -> line("1", 100, 10_001))
					.isInstanceOf(IllegalArgumentException.class)
					.hasMessageContaining("TVA");
		}
	}
}
