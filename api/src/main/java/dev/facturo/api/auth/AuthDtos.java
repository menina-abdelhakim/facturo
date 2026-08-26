package dev.facturo.api.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public final class AuthDtos {

	private AuthDtos() {}

	public record LoginRequest(
			@NotBlank @Email(message = "L'adresse email n'est pas valide.") String email,
			@NotBlank(message = "Le mot de passe est obligatoire.") String password) {}

	public record LoginResponse(
			String token, Instant expiresAt, String email, String fullName, String role) {}

	public record MeResponse(String email, String fullName, String role) {}
}
