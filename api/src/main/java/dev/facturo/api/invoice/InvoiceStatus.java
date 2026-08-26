package dev.facturo.api.invoice;

import java.util.Set;

/**
 * Cycle de vie d'une facture.
 *
 * <p>« En retard » n'est volontairement pas un statut : c'est une propriété
 * dérivée d'une facture envoyée dont l'échéance est passée. En faire un statut
 * imposerait un traitement planifié pour le maintenir à jour, et une facture
 * pourrait être affichée « à jour » simplement parce que le batch n'a pas encore
 * tourné.
 */
public enum InvoiceStatus {
	DRAFT,
	SENT,
	PAID,
	CANCELLED;

	private static final java.util.Map<InvoiceStatus, Set<InvoiceStatus>> TRANSITIONS =
			java.util.Map.of(
					DRAFT, Set.of(SENT, CANCELLED),
					SENT, Set.of(PAID, CANCELLED),
					PAID, Set.of(),
					CANCELLED, Set.of());

	public boolean canMoveTo(InvoiceStatus target) {
		return TRANSITIONS.get(this).contains(target);
	}

	public Set<InvoiceStatus> allowedTargets() {
		return TRANSITIONS.get(this);
	}
}
