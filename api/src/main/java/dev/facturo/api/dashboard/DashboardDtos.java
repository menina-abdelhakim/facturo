package dev.facturo.api.dashboard;

import dev.facturo.api.invoice.InvoiceStatus;
import java.util.List;
import java.util.Map;

public final class DashboardDtos {

	private DashboardDtos() {}

	/** Chiffre d'affaires d'un mois, pour l'histogramme. */
	public record MonthlyRevenue(String month, long invoicedCents, long paidCents) {}

	public record OverdueInvoice(
			Long id, String number, String clientName, String dueDate, long amountCents, long daysLate) {}

	public record Summary(
			// Facturé : tout ce qui a été émis, hors annulations.
			long invoicedCents,
			long paidCents,
			/** Émis mais pas encore encaissé. */
			long outstandingCents,
			/** Sous-ensemble de outstanding dont l'échéance est passée. */
			long overdueCents,
			int overdueCount,
			Map<InvoiceStatus, Integer> countByStatus,
			int clientCount,
			List<MonthlyRevenue> monthlyRevenue,
			List<OverdueInvoice> overdueInvoices) {}
}
