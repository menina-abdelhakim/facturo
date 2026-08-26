package dev.facturo.api.invoice;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "invoice_line")
@Getter
@Setter
@NoArgsConstructor
public class InvoiceLine {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "invoice_id", nullable = false)
	private Invoice invoice;

	@Column(name = "line_order", nullable = false)
	private int lineOrder;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false, precision = 12, scale = 3)
	private BigDecimal quantity;

	@Column(name = "unit_price_cents", nullable = false)
	private long unitPriceCents;

	@Column(name = "vat_rate_bp", nullable = false)
	private int vatRateBp;

	/** Montant HT de la ligne, arrondi au centime. */
	public long amountExclVatCents() {
		return new InvoiceTotals.Line(quantity, unitPriceCents, vatRateBp).amountExclVatCents();
	}
}
