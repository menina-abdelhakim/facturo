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
	public List<InvoiceDtos.Response> findAll() {
		LocalDate today = today();
		return invoices.findAllWithClient().stream().map(i -> InvoiceDtos.Response.summary(i, today)).toList();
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
