/** Types miroir du contrat de l'API. */

export type Role = 'ADMIN' | 'USER';
export type InvoiceStatus = 'DRAFT' | 'SENT' | 'PAID' | 'CANCELLED';

export interface LoginResponse {
  token: string;
  expiresAt: string;
  email: string;
  fullName: string;
  role: Role;
}

export interface Client {
  id: number;
  name: string;
  email: string | null;
  siret: string | null;
  addressLine: string | null;
  postalCode: string | null;
  city: string | null;
}

export type ClientRequest = Omit<Client, 'id'>;

export interface InvoiceLine {
  id: number;
  lineOrder: number;
  description: string;
  quantity: number;
  unitPriceCents: number;
  vatRateBp: number;
  amountExclVatCents: number;
}

export interface Invoice {
  id: number;
  number: string;
  clientId: number;
  clientName: string;
  status: InvoiceStatus;
  issueDate: string;
  dueDate: string;
  late: boolean;
  totalExclVatCents: number;
  totalVatCents: number;
  totalInclVatCents: number;
  /** Absent de la vue liste, présent sur le détail. */
  vatByRate?: Record<string, number>;
  lines?: InvoiceLine[];
}

export interface InvoiceLineRequest {
  description: string;
  quantity: number;
  unitPriceCents: number;
  vatRateBp: number;
}

export interface InvoiceRequest {
  clientId: number;
  issueDate: string;
  dueDate: string;
  lines: InvoiceLineRequest[];
}

export const STATUS_LABELS: Record<InvoiceStatus, string> = {
  DRAFT: 'Brouillon',
  SENT: 'Envoyée',
  PAID: 'Payée',
  CANCELLED: 'Annulée',
};

/** Transitions autorisées, alignées sur celles que le serveur accepte. */
export const STATUS_TRANSITIONS: Record<InvoiceStatus, InvoiceStatus[]> = {
  DRAFT: ['SENT', 'CANCELLED'],
  SENT: ['PAID', 'CANCELLED'],
  PAID: [],
  CANCELLED: [],
};

export const VAT_RATES = [
  { bp: 2000, label: '20 % — taux normal' },
  { bp: 1000, label: '10 % — taux intermédiaire' },
  { bp: 550, label: '5,5 % — taux réduit' },
  { bp: 210, label: '2,1 % — taux particulier' },
  { bp: 0, label: '0 % — exonéré' },
];

export interface MonthlyRevenue {
  month: string;
  invoicedCents: number;
  paidCents: number;
}

export interface OverdueInvoice {
  id: number;
  number: string;
  clientName: string;
  dueDate: string;
  amountCents: number;
  daysLate: number;
}

export interface DashboardSummary {
  invoicedCents: number;
  paidCents: number;
  outstandingCents: number;
  overdueCents: number;
  overdueCount: number;
  countByStatus: Record<InvoiceStatus, number>;
  clientCount: number;
  monthlyRevenue: MonthlyRevenue[];
  overdueInvoices: OverdueInvoice[];
}

export interface InvoiceFilters {
  status?: InvoiceStatus;
  clientId?: number;
  q?: string;
}
