import type { InvoiceLineRequest } from './models';

export interface PreviewTotals {
  exclVat: number;
  vat: number;
  inclVat: number;
  byRate: { rateBp: number; base: number; vat: number }[];
}

/**
 * Aperçu des totaux pendant la saisie.
 *
 * <p>La règle est celle du serveur : arrondi une fois par taux, jamais par
 * ligne. Le serveur reste la source de vérité — ce calcul n'existe que pour
 * afficher un montant immédiatement, sans aller-retour réseau. Si les deux
 * divergeaient, c'est le montant enregistré qui ferait foi.
 */
export function previewTotals(lines: InvoiceLineRequest[]): PreviewTotals {
  const baseByRate = new Map<number, number>();
  let exclVat = 0;

  for (const line of lines) {
    const amount = Math.round(line.quantity * line.unitPriceCents);
    if (!Number.isFinite(amount) || amount < 0) continue;
    exclVat += amount;
    baseByRate.set(line.vatRateBp, (baseByRate.get(line.vatRateBp) ?? 0) + amount);
  }

  const byRate = [...baseByRate.entries()].map(([rateBp, base]) => ({
    rateBp,
    base,
    vat: Math.round((base * rateBp) / 10_000),
  }));

  const vat = byRate.reduce((sum, entry) => sum + entry.vat, 0);
  return { exclVat, vat, inclVat: exclVat + vat, byRate };
}
