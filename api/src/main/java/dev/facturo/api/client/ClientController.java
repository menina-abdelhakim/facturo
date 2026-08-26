package dev.facturo.api.client;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clients")
@RequiredArgsConstructor
public class ClientController {

	private final ClientService service;

	@GetMapping
	public List<ClientDtos.Response> list() {
		return service.findAll();
	}

	@GetMapping("/{id}")
	public ClientDtos.Response get(@PathVariable Long id) {
		return service.findById(id);
	}

	@PostMapping
	public ResponseEntity<ClientDtos.Response> create(@Valid @RequestBody ClientDtos.Request request) {
		ClientDtos.Response created = service.create(request);
		return ResponseEntity.created(URI.create("/api/clients/" + created.id())).body(created);
	}

	@PutMapping("/{id}")
	public ClientDtos.Response update(
			@PathVariable Long id, @Valid @RequestBody ClientDtos.Request request) {
		return service.update(id, request);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}
}
