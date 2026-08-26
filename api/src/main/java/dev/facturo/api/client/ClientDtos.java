package dev.facturo.api.client;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ClientDtos {

	private ClientDtos() {}

	public record Request(
			@NotBlank(message = "Le nom est obligatoire.") @Size(max = 160) String name,
			@Email(message = "L'adresse email n'est pas valide.") String email,
			@Pattern(regexp = "^$|^[0-9]{14}$", message = "Le SIRET doit comporter 14 chiffres.") String siret,
			@Size(max = 255) String addressLine,
			@Size(max = 10) String postalCode,
			@Size(max = 120) String city) {}

	public record Response(
			Long id,
			String name,
			String email,
			String siret,
			String addressLine,
			String postalCode,
			String city) {

		static Response from(Client client) {
			return new Response(
					client.getId(),
					client.getName(),
					client.getEmail(),
					client.getSiret(),
					client.getAddressLine(),
					client.getPostalCode(),
					client.getCity());
		}
	}
}
