package dev.facturo.api.invoice;

import dev.facturo.api.client.Client;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "invoice")
@Getter
@Setter
@NoArgsConstructor
public class Invoice {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 20)
	private String number;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "client_id", nullable = false)
	private Client client;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private InvoiceStatus status = InvoiceStatus.DRAFT;

	@Column(name = "issue_date", nullable = false)
	private LocalDate issueDate;

	@Column(name = "due_date", nullable = false)
	private LocalDate dueDate;

	@Column(name = "total_excl_vat_cents", nullable = false)
	private long totalExclVatCents;

	@Column(name = "total_vat_cents", nullable = false)
	private long totalVatCents;

	@Column(name = "total_incl_vat_cents", nullable = false)
	private long totalInclVatCents;

	@Column(name = "paid_at")
	private Instant paidAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("lineOrder ASC")
	private List<InvoiceLine> lines = new ArrayList<>();

	public void addLine(InvoiceLine line) {
		line.setInvoice(this);
		line.setLineOrder(lines.size() + 1);
		lines.add(line);
	}

	/**
	 * Recalcule et fige les trois totaux. Appelé lorsque les lignes changent, et
	 * uniquement tant que la facture est modifiable.
	 */
	public void recomputeTotals() {
		InvoiceTotals totals =
				InvoiceTotals.of(
						lines.stream()
								.map(l -> new InvoiceTotals.Line(l.getQuantity(), l.getUnitPriceCents(), l.getVatRateBp()))
								.toList());

		this.totalExclVatCents = totals.totalExclVatCents();
		this.totalVatCents = totals.totalVatCents();
		this.totalInclVatCents = totals.totalInclVatCents();
	}

	/** Une facture envoyée dont l'échéance est dépassée. Dérivé, jamais stocké. */
	public boolean isLate(LocalDate today) {
		return status == InvoiceStatus.SENT && dueDate.isBefore(today);
	}

	/** Seul un brouillon peut encore être modifié : une facture envoyée est un document émis. */
	public boolean isEditable() {
		return status == InvoiceStatus.DRAFT;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}
}
