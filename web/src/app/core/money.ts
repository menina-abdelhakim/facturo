const EUROS = new Intl.NumberFormat('fr-FR', { style: 'currency', currency: 'EUR' });

/**
 * Les montants circulent en centimes entiers, comme côté serveur : convertir en
 * nombre à virgule dès la réception rouvrirait la porte aux erreurs d'arrondi
 * que le stockage en centimes existe précisément pour éviter.
 */
export function formatCents(cents: number): string {
  return EUROS.format(cents / 100);
}

/** Saisie utilisateur en euros (« 1234,56 ») vers centimes. */
export function parseEurosToCents(input: string): number | null {
  const normalised = input.replace(/\s/g, '').replace(',', '.');
  if (!/^\d+(\.\d{1,2})?$/.test(normalised)) return null;
  return Math.round(parseFloat(normalised) * 100);
}

export function formatVatRate(basisPoints: number): string {
  return `${(basisPoints / 100).toLocaleString('fr-FR')} %`;
}

const DATE_FR = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'long' });
const DATE_SHORT_FR = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short' });

/**
 * L'API renvoie des dates ISO (« 2026-08-26 »). Les afficher telles quelles
 * donnerait un format que personne n'écrit en français.
 */
export function formatDate(iso: string): string {
  return DATE_FR.format(new Date(`${iso}T00:00:00`));
}

export function formatDateShort(iso: string): string {
  return DATE_SHORT_FR.format(new Date(`${iso}T00:00:00`));
}
