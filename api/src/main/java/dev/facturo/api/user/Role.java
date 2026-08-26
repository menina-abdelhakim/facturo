package dev.facturo.api.user;

public enum Role {
	/** Peut tout faire, y compris supprimer un client. */
	ADMIN,
	/** Peut gérer clients et factures, sans les supprimer. */
	USER
}
