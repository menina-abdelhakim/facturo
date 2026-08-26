package dev.facturo.api.client;

import dev.facturo.api.common.BusinessRuleException;
import dev.facturo.api.common.NotFoundException;
import dev.facturo.api.invoice.InvoiceRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClientService {

	private final ClientRepository clients;
	private final InvoiceRepository invoices;

	@Transactional(readOnly = true)
	public List<ClientDtos.Response> findAll() {
		return clients.findAllByOrderByNameAsc().stream().map(ClientDtos.Response::from).toList();
	}

	@Transactional(readOnly = true)
	public ClientDtos.Response findById(Long id) {
		return ClientDtos.Response.from(load(id));
	}

	@Transactional
	public ClientDtos.Response create(ClientDtos.Request request) {
		Client client = new Client();
		apply(client, request);
		return ClientDtos.Response.from(clients.save(client));
	}

	@Transactional
	public ClientDtos.Response update(Long id, ClientDtos.Request request) {
		Client client = load(id);
		apply(client, request);
		return ClientDtos.Response.from(clients.save(client));
	}

	@Transactional
	public void delete(Long id) {
		Client client = load(id);
		// Supprimer un client facturé rendrait ses factures orphelines, alors
		// qu'une facture émise doit rester consultable des années durant.
		if (invoices.existsByClientId(client.getId())) {
			throw new BusinessRuleException(
					"Ce client possède des factures et ne peut pas être supprimé.");
		}
		clients.delete(client);
	}

	private Client load(Long id) {
		return clients.findById(id).orElseThrow(() -> NotFoundException.of("Client", id));
	}

	private void apply(Client client, ClientDtos.Request request) {
		client.setName(request.name().trim());
		client.setEmail(blankToNull(request.email()));
		client.setSiret(blankToNull(request.siret()));
		client.setAddressLine(blankToNull(request.addressLine()));
		client.setPostalCode(blankToNull(request.postalCode()));
		client.setCity(blankToNull(request.city()));
	}

	/** Une chaîne vide venant d'un formulaire doit devenir NULL, pas "". */
	private String blankToNull(String value) {
		return (value == null || value.isBlank()) ? null : value.trim();
	}
}
