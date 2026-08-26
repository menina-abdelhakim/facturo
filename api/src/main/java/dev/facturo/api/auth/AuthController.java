package dev.facturo.api.auth;

import dev.facturo.api.common.NotFoundException;
import dev.facturo.api.user.AppUser;
import dev.facturo.api.user.AppUserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AuthenticationManager authenticationManager;
	private final TokenService tokens;
	private final AppUserRepository users;

	@PostMapping("/login")
	public ResponseEntity<AuthDtos.LoginResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
		Authentication authentication;
		try {
			authentication =
					authenticationManager.authenticate(
							new UsernamePasswordAuthenticationToken(request.email(), request.password()));
		} catch (BadCredentialsException | org.springframework.security.core.userdetails.UsernameNotFoundException exception) {
			// Même réponse dans les deux cas, pour ne pas révéler quelles adresses
			// existent.
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}

		AppUser user =
				users
						.findByEmail(authentication.getName())
						.orElseThrow(() -> NotFoundException.of("Utilisateur", authentication.getName()));

		TokenService.IssuedToken token = tokens.issue(authentication);

		return ResponseEntity.ok(
				new AuthDtos.LoginResponse(
						token.value(),
						token.expiresAt(),
						user.getEmail(),
						user.getFullName(),
						user.getRole().name()));
	}

	/** Permet à un front de vérifier un jeton et de récupérer le profil courant. */
	@GetMapping("/me")
	public AuthDtos.MeResponse me(Authentication authentication) {
		AppUser user =
				users
						.findByEmail(authentication.getName())
						.orElseThrow(() -> NotFoundException.of("Utilisateur", authentication.getName()));
		return new AuthDtos.MeResponse(user.getEmail(), user.getFullName(), user.getRole().name());
	}
}
