import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    title: 'MyBank',
    loadComponent: () => import('./pages/landing/landing').then((m) => m.Landing),
  },
  {
    path: 'cadastro',
    title: 'Abrir conta | MyBank',
    loadComponent: () => import('./pages/register/register').then((m) => m.Register),
  },
  {
    // Everything that needs an account. The shell loads it and waits until it is open.
    path: '',
    loadComponent: () => import('./shell/shell').then((m) => m.Shell),
    children: [
      {
        path: 'inicio',
        title: 'Início | MyBank',
        loadComponent: () => import('./pages/home/home').then((m) => m.Home),
      },
      {
        path: 'transferir',
        title: 'Transferir | MyBank',
        loadComponent: () => import('./pages/transfer/transfer').then((m) => m.Transfer),
      },
      {
        path: 'extrato',
        title: 'Extrato | MyBank',
        loadComponent: () => import('./pages/statement/statement').then((m) => m.Statement),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
