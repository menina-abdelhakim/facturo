import type { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () => import('./pages/login.page').then((m) => m.LoginPage),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/shell.page').then((m) => m.ShellPage),
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () => import('./pages/dashboard.page').then((m) => m.DashboardPage),
      },
      {
        path: 'invoices',
        loadComponent: () => import('./pages/invoice-list.page').then((m) => m.InvoiceListPage),
      },
      {
        path: 'invoices/new',
        loadComponent: () => import('./pages/invoice-new.page').then((m) => m.InvoiceNewPage),
      },
      {
        path: 'invoices/:id/edit',
        loadComponent: () => import('./pages/invoice-new.page').then((m) => m.InvoiceNewPage),
      },
      {
        path: 'invoices/:id',
        loadComponent: () => import('./pages/invoice-detail.page').then((m) => m.InvoiceDetailPage),
      },
      {
        path: 'clients',
        loadComponent: () => import('./pages/client-list.page').then((m) => m.ClientListPage),
      },
      {
        path: 'clients/:id',
        loadComponent: () => import('./pages/client-detail.page').then((m) => m.ClientDetailPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
