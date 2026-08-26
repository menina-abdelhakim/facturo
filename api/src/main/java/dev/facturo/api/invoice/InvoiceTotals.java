package dev.facturo.api.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes the totals of an invoice.
 *
 * <p>Two rules drive this class, and both are the kind of detail that decides
 * whether an invoice reconciles to the cent:
 *
 * <ol>
 *   <li><b>VAT is rounded per rate, not per line.</b> French practice computes
 *       the taxable base for each rate, sums it, and rounds the resulting VAT
 *       once. Rounding every line separately accumulates the error and can shift
 *       the total by several cents on a long invoice.</li>
 *   <li><b>Everything is integer cents.</b> Intermediate arithmetic uses
 *       {@link BigDecimal}; binary floating point cannot represent 0.10 exactly
 *       and would drift.</li>
 * </ol>
 *
 * <p>Rounding is HALF_UP — commercial rounding — rather than Java's default
 * HALF_EVEN, which would round 0.005 down half the time and surprise an
 * accountant.
 */
public final class InvoiceTotals {

	private static final BigDecimal BASIS_POINTS = BigDecimal.valueOf(10_000);

	private final long totalExclVatCents;
	private final long totalVatCents;
	private final Map<Integer, Long> vatByRate;

	private InvoiceTotals(long totalExclVatCents, long totalVatCents, Map<Integer, Long> vatByRate) {
		this.totalExclVatCents = totalExclVatCents;
		this.totalVatCents = totalVatCents;
		this.vatByRate = Map.copyOf(vatByRate);
	}

	/** A single billable line: a quantity, a unit price in cents, a VAT rate in basis points. */
	public record Line(BigDecimal quantity, long unitPriceCents, int vatRateBasisPoints) {

		public Line {
			if (quantity == null || quantity.signum() <= 0) {
				throw new IllegalArgumentException("La quantité doit être strictement positive.");
			}
			if (unitPriceCents < 0) {
				throw new IllegalArgumentException("Le prix unitaire ne peut pas être négatif.");
			}
			if (vatRateBasisPoints < 0 || vatRateBasisPoints > 10_000) {
				throw new IllegalArgumentException("Le taux de TVA doit être compris entre 0 et 100 %.");
			}
		}

		/** Line total excluding VAT, rounded to the cent. */
		public long amountExclVatCents() {
			return quantity
					.multiply(BigDecimal.valueOf(unitPriceCents))
					.setScale(0, RoundingMode.HALF_UP)
					.longValueExact();
		}
	}

	public static InvoiceTotals of(List<Line> lines) {
		// LinkedHashMap so the per-rate breakdown keeps a stable order when displayed.
		Map<Integer, Long> baseByRate = new LinkedHashMap<>();
		long totalExclVat = 0;

		for (Line line : lines) {
			long amount = line.amountExclVatCents();
			totalExclVat += amount;
			baseByRate.merge(line.vatRateBasisPoints(), amount, Long::sum);
		}

		Map<Integer, Long> vatByRate = new LinkedHashMap<>();
		long totalVat = 0;

		for (Map.Entry<Integer, Long> entry : baseByRate.entrySet()) {
			long vat = BigDecimal.valueOf(entry.getValue())
					.multiply(BigDecimal.valueOf(entry.getKey()))
					.divide(BASIS_POINTS, 0, RoundingMode.HALF_UP)
					.longValueExact();
			vatByRate.put(entry.getKey(), vat);
			totalVat += vat;
		}

		return new InvoiceTotals(totalExclVat, totalVat, vatByRate);
	}

	public long totalExclVatCents() {
		return totalExclVatCents;
	}

	public long totalVatCents() {
		return totalVatCents;
	}

	public long totalInclVatCents() {
		return totalExclVatCents + totalVatCents;
	}

	/** VAT owed per rate, for the breakdown a French invoice must display. */
	public Map<Integer, Long> vatByRate() {
		return vatByRate;
	}
}
