package dev.facturo.api.invoice;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/invoices")
@RequiredArgsConstructor
public class InvoiceController {

	private final InvoiceService service;

	@GetMapping
	public List<InvoiceDtos.Response> list() {
		return service.findAll();
	}

	@GetMapping("/{id}")
	public InvoiceDtos.Response get(@PathVariable Long id) {
		return service.findById(id);
	}

	@PostMapping
	public ResponseEntity<InvoiceDtos.Response> create(
			@Valid @RequestBody InvoiceDtos.CreateRequest request) {
		InvoiceDtos.Response created = service.create(request);
		return ResponseEntity.created(URI.create("/api/invoices/" + created.id())).body(created);
	}

	@PatchMapping("/{id}/status")
	public InvoiceDtos.Response changeStatus(
			@PathVariable Long id, @Valid @RequestBody InvoiceDtos.StatusRequest request) {
		return service.changeStatus(id, request.status());
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}
}
