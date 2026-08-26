package dev.facturo.api.auth;

import dev.facturo.api.user.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AppUserDetailsService implements UserDetailsService {

	private final AppUserRepository users;

	@Override
	public UserDetails loadUserByUsername(String email) {
		return users
				.findByEmail(email)
				.map(
						user ->
								User.withUsername(user.getEmail())
										.password(user.getPasswordHash())
										.roles(user.getRole().name())
										.build())
				// Message volontairement identique quel que soit le cas : distinguer
				// « compte inconnu » de « mot de passe faux » permettrait d'énumérer
				// les adresses enregistrées.
				.orElseThrow(() -> new UsernameNotFoundException("Identifiants invalides."));
	}
}
