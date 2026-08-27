package dev.facturo.api.invoice;

import dev.facturo.api.client.Client;
import dev.facturo.api.client.ClientRepository;
import dev.facturo.api.common.BusinessRuleException;
import dev.facturo.api.common.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InvoiceService {

	private final InvoiceRepository invoices;
	private final ClientRepository clients;
	private final InvoiceNumberGenerator numbers;
	/** Injectée pour que les tests puissent figer « aujourd'hui ». */
	private final Clock clock;

	@Transactional(readOnly = true)
	public List<InvoiceDtos.Response> findAll(InvoiceStatus status, Long clientId, String term) {
		LocalDate today = today();
		// Chaîne vide plutôt que null : voir InvoiceRepository.search.
		String cleaned = (term == null || term.isBlank()) ? "" : term.trim();

		return invoices.search(status, clientId, cleaned).stream()
				.map(i -> InvoiceDtos.Response.summary(i, today))
				.toList();
	}

	@Transactional(readOnly = true)
	public InvoiceDtos.Response findById(Long id) {
		return InvoiceDtos.Response.detail(load(id), today());
	}

	@Transactional
	public InvoiceDtos.Response create(InvoiceDtos.CreateRequest request) {
		if (request.dueDate().isBefore(request.issueDate())) {
			throw new BusinessRuleException("L'échéance ne peut pas précéder la date d'émission.");
		}

		Client client =
				clients
						.findById(request.clientId())
						.orElseThrow(() -> NotFoundException.of("Client", request.clientId()));

		Invoice invoice = new Invoice();
		invoice.setClient(client);
		invoice.setIssueDate(request.issueDate());
		invoice.setDueDate(request.dueDate());
		invoice.setStatus(InvoiceStatus.DRAFT);
		invoice.setNumber(numbers.next(request.issueDate()));

		for (InvoiceDtos.LineRequest line : request.lines()) {
			InvoiceLine entity = new InvoiceLine();
			entity.setDescription(line.description().trim());
			entity.setQuantity(line.quantity());
			entity.setUnitPriceCents(line.unitPriceCents());
			entity.setVatRateBp(line.vatRateBp());
			invoice.addLine(entity);
		}

		invoice.recomputeTotals();
		return InvoiceDtos.Response.detail(invoices.save(invoice), today());
	}

	/**
	 * Modifie un brouillon. Le numéro et la date d'émission ne bougent pas : le
	 * numéro est déjà consommé dans la séquence, et le renuméroter créerait un
	 * trou.
	 */
	@Transactional
	public InvoiceDtos.Response update(Long id, InvoiceDtos.CreateRequest request) {
		Invoice invoice = load(id);

		if (!invoice.isEditable()) {
			throw new BusinessRuleException(
					"Seul un brouillon peut être modifié. Une facture envoyée est un document émis.");
		}
		if (request.dueDate().isBefore(request.issueDate())) {
			throw new BusinessRuleException("L'échéance ne peut pas précéder la date d'émission.");
		}

		Client client =
				clients
						.findById(request.clientId())
						.orElseThrow(() -> NotFoundException.of("Client", request.clientId()));

		invoice.setClient(client);
		invoice.setIssueDate(request.issueDate());
		invoice.setDueDate(request.dueDate());

		// orphanRemoval supprime les anciennes lignes ; les recréer est plus sûr
		// que d'apparier ligne à ligne un contenu que l'utilisateur a réordonné.
		//
		// Le flush intermédiaire est indispensable : dans une même transaction,
		// Hibernate ordonne les insertions avant les suppressions. Les nouvelles
		// lignes repartiraient à line_order = 1 alors que les anciennes existent
		// encore, ce que la contrainte d'unicité (invoice_id, line_order) refuse.
		invoice.getLines().clear();
		invoices.saveAndFlush(invoice);

		for (InvoiceDtos.LineRequest line : request.lines()) {
			InvoiceLine entity = new InvoiceLine();
			entity.setDescription(line.description().trim());
			entity.setQuantity(line.quantity());
			entity.setUnitPriceCents(line.unitPriceCents());
			entity.setVatRateBp(line.vatRateBp());
			invoice.addLine(entity);
		}

		invoice.recomputeTotals();
		return InvoiceDtos.Response.detail(invoices.save(invoice), today());
	}

	/**
	 * Duplique une facture en nouveau brouillon. Facturer le même client aux
	 * mêmes conditions est le geste le plus fréquent d'un abonnement ou d'une
	 * prestation récurrente.
	 */
	@Transactional
	public InvoiceDtos.Response duplicate(Long id) {
		Invoice source = load(id);
		LocalDate today = today();

		Invoice copy = new Invoice();
		copy.setClient(source.getClient());
		copy.setIssueDate(today);
		// L'écart d'échéance d'origine est conservé : un client à 45 jours le reste.
		copy.setDueDate(today.plusDays(
				java.time.temporal.ChronoUnit.DAYS.between(source.getIssueDate(), source.getDueDate())));
		copy.setStatus(InvoiceStatus.DRAFT);
		copy.setNumber(numbers.next(today));

		for (InvoiceLine line : source.getLines()) {
			InvoiceLine entity = new InvoiceLine();
			entity.setDescription(line.getDescription());
			entity.setQuantity(line.getQuantity());
			entity.setUnitPriceCents(line.getUnitPriceCents());
			entity.setVatRateBp(line.getVatRateBp());
			copy.addLine(entity);
		}

		copy.recomputeTotals();
		return InvoiceDtos.Response.detail(invoices.save(copy), today);
	}

	@Transactional
	public InvoiceDtos.Response changeStatus(Long id, InvoiceStatus target) {
		Invoice invoice = load(id);

		// Les transitions légales sont des données, pas une cascade de if : la
		// même table sert à valider ici et à afficher les actions possibles.
		if (!invoice.getStatus().canMoveTo(target)) {
			throw new BusinessRuleException(
					"Transition impossible de %s vers %s. Transitions permises : %s."
							.formatted(invoice.getStatus(), target, invoice.getStatus().allowedTargets()));
		}

		if (target == InvoiceStatus.SENT && invoice.getLines().isEmpty()) {
			throw new BusinessRuleException("Une facture sans ligne ne peut pas être envoyée.");
		}

		invoice.setStatus(target);
		invoice.setPaidAt(target == InvoiceStatus.PAID ? Instant.now(clock) : null);

		return InvoiceDtos.Response.detail(invoices.save(invoice), today());
	}

	@Transactional
	public void delete(Long id) {
		Invoice invoice = load(id);
		// Une facture émise porte un numéro consommé : la supprimer créerait un
		// trou dans une numérotation qui doit rester continue.
		if (!invoice.isEditable()) {
			throw new BusinessRuleException(
					"Seul un brouillon peut être supprimé. Annulez la facture à la place.");
		}
		invoices.delete(invoice);
	}

	private Invoice load(Long id) {
		return invoices.findByIdWithLines(id).orElseThrow(() -> NotFoundException.of("Facture", id));
	}

	private LocalDate today() {
		return LocalDate.now(clock);
	}
}
