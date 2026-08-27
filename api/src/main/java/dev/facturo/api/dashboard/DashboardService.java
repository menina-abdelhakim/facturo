package dev.facturo.api.dashboard;

import dev.facturo.api.client.ClientRepository;
import dev.facturo.api.invoice.Invoice;
import dev.facturo.api.invoice.InvoiceRepository;
import dev.facturo.api.invoice.InvoiceStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DashboardService {

	/** Profondeur de l'histogramme, mois courant inclus. */
	private static final int MONTHS = 6;

	/** Au-delà, la liste des retards devient une liste de travail, pas une alerte. */
	private static final int MAX_OVERDUE_SHOWN = 5;

	private final InvoiceRepository invoices;
	private final ClientRepository clients;
	private final Clock clock;

	@Transactional(readOnly = true)
	public DashboardDtos.Summary summary() {
		LocalDate today = LocalDate.now(clock);
		List<Invoice> all = invoices.findAllWithClient();

		long invoiced = 0;
		long paid = 0;
		long outstanding = 0;
		long overdue = 0;

		Map<InvoiceStatus, Integer> counts = new EnumMap<>(InvoiceStatus.class);
		for (InvoiceStatus status : InvoiceStatus.values()) counts.put(status, 0);

		List<DashboardDtos.OverdueInvoice> late = new ArrayList<>();

		for (Invoice invoice : all) {
			counts.merge(invoice.getStatus(), 1, Integer::sum);

			// Une facture annulée n'a jamais été due : l'inclure gonflerait le
			// chiffre d'affaires avec des montants que personne ne paiera.
			if (invoice.getStatus() == InvoiceStatus.CANCELLED
					|| invoice.getStatus() == InvoiceStatus.DRAFT) {
				continue;
			}

			invoiced += invoice.getTotalInclVatCents();

			if (invoice.getStatus() == InvoiceStatus.PAID) {
				paid += invoice.getTotalInclVatCents();
			} else {
				outstanding += invoice.getTotalInclVatCents();
				if (invoice.isLate(today)) {
					overdue += invoice.getTotalInclVatCents();
					late.add(
							new DashboardDtos.OverdueInvoice(
									invoice.getId(),
									invoice.getNumber(),
									invoice.getClient().getName(),
									invoice.getDueDate().toString(),
									invoice.getTotalInclVatCents(),
									ChronoUnit.DAYS.between(invoice.getDueDate(), today)));
				}
			}
		}

		// Les plus en retard d'abord : c'est l'ordre dans lequel on relance.
		late.sort(Comparator.comparingLong(DashboardDtos.OverdueInvoice::daysLate).reversed());

		return new DashboardDtos.Summary(
				invoiced,
				paid,
				outstanding,
				overdue,
				late.size(),
				counts,
				(int) clients.count(),
				monthlySeries(all, today),
				late.stream().limit(MAX_OVERDUE_SHOWN).toList());
	}

	/**
	 * Série des six derniers mois. Les mois sans facture sont présents avec des
	 * montants nuls : un histogramme qui saute les mois vides raconte une
	 * activité régulière qui n'existe pas.
	 */
	private List<DashboardDtos.MonthlyRevenue> monthlySeries(List<Invoice> all, LocalDate today) {
		Map<YearMonth, long[]> byMonth = new LinkedHashMap<>();
		YearMonth start = YearMonth.from(today).minusMonths(MONTHS - 1L);

		for (int i = 0; i < MONTHS; i++) {
			byMonth.put(start.plusMonths(i), new long[] {0, 0});
		}

		for (Invoice invoice : all) {
			if (invoice.getStatus() == InvoiceStatus.CANCELLED
					|| invoice.getStatus() == InvoiceStatus.DRAFT) {
				continue;
			}
			YearMonth month = YearMonth.from(invoice.getIssueDate());
			long[] bucket = byMonth.get(month);
			if (bucket == null) continue;

			bucket[0] += invoice.getTotalInclVatCents();
			if (invoice.getStatus() == InvoiceStatus.PAID) {
				bucket[1] += invoice.getTotalInclVatCents();
			}
		}

		return byMonth.entrySet().stream()
				.map(e -> new DashboardDtos.MonthlyRevenue(e.getKey().toString(), e.getValue()[0], e.getValue()[1]))
				.toList();
	}
}
