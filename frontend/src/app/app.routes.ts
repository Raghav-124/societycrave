import { Routes } from '@angular/router';
import { adminGuard, adminPasswordGuard, authGuard, chefGuard, homeGuard, onboardingGuard, residentGuard, superAdminGuard } from './guards/auth.guard';

// Lazy page imports keep the initial bundle limited to sign-in and shared application setup.
export const routes: Routes = [
  { path: '', canActivate: [homeGuard], loadComponent: () => import('./pages/home.page').then((m) => m.HomePage) },
  ...[
    ['about', 'about'], ['how-it-works', 'how'], ['contact', 'contact'], ['faqs', 'faqs'],
    ['privacy', 'privacy'], ['terms', 'terms'], ['cancellation-refund', 'cancellation'], ['not-found', 'not-found'],
  ].map(([path, kind]) => ({ path, loadComponent: () => import('./pages/public-info.page').then(m => m.PublicInfoPage), data: { kind } })),
  { path: 'login', loadComponent: () => import('./pages/auth.page').then((m) => m.AuthPage), data: { mode: 'login' } },
  { path: 'signup', loadComponent: () => import('./pages/auth.page').then((m) => m.AuthPage), data: { mode: 'signup' } },
  { path: 'auth/callback', loadComponent: () => import('./pages/callback.page').then((m) => m.CallbackPage) },
  { path: 'join', canActivate: [authGuard, onboardingGuard], loadComponent: () => import('./pages/join.page').then((m) => m.JoinPage) },
  { path: 'profile', canActivate: [authGuard], loadComponent: () => import('./pages/profile.page').then((m) => m.ProfilePage) },
  { path: 'admin/login', loadComponent: () => import('./pages/admin-login.page').then((m) => m.AdminLoginPage) },
  { path: 'admin/password', canActivate: [adminPasswordGuard], loadComponent: () => import('./pages/admin-password.page').then((m) => m.AdminPasswordPage) },
  { path: 'admin', pathMatch: 'full', redirectTo: 'admin/dashboard' },
  { path: 'admin/accounts', canActivate: [adminGuard, superAdminGuard], loadComponent: () => import('./pages/admin-accounts.page').then((m) => m.AdminAccountsPage) },
  { path: 'admin/dashboard', canActivate: [adminGuard], loadComponent: () => import('./pages/admin-overview.page').then((m) => m.AdminOverviewPage) },
  ...['users', 'societies', 'memberships', 'chefs', 'listings', 'orders', 'payments', 'refunds', 'settlements', 'complaints', 'reviews', 'audit'].map(path => ({
    path: `admin/${path}`, canActivate: [adminGuard], loadComponent: () => import('./pages/admin.page').then((m) => m.AdminPage),
  })),
  { path: 'dashboard', canActivate: [authGuard, residentGuard], loadComponent: () => import('./pages/dashboard.page').then((m) => m.DashboardPage) },
  { path: 'marketplace', canActivate: [authGuard, residentGuard], loadComponent: () => import('./pages/marketplace.page').then((m) => m.MarketplacePage) },
  { path: 'orders', canActivate: [authGuard, residentGuard], loadComponent: () => import('./pages/orders.page').then((m) => m.OrdersPage) },
  { path: 'inbox', canActivate: [authGuard], loadComponent: () => import('./pages/community.page').then((m) => m.CommunityPage) },
  { path: 'assistant', canActivate: [authGuard, residentGuard], loadComponent: () => import('./pages/ai-workspace.page').then((m) => m.AiWorkspacePage) },
  { path: 'complaints', canActivate: [authGuard], loadComponent: () => import('./pages/complaints.page').then((m) => m.ComplaintsPage) },
  { path: 'chef', canActivate: [authGuard], loadComponent: () => import('./pages/chef.page').then((m) => m.ChefPage) },
  { path: 'chef/dashboard', canActivate: [authGuard, chefGuard], loadComponent: () => import('./pages/chef-dashboard.page').then((m) => m.ChefDashboardPage) },
  { path: 'chef/listings', canActivate: [authGuard, chefGuard], loadComponent: () => import('./pages/chef-listings.page').then((m) => m.ChefListingsPage) },
  { path: 'chef/orders', canActivate: [authGuard, chefGuard], loadComponent: () => import('./pages/chef-orders.page').then((m) => m.ChefOrdersPage) },
  { path: 'chef/earnings', canActivate: [authGuard, chefGuard], loadComponent: () => import('./pages/chef-earnings.page').then((m) => m.ChefEarningsPage) },
  { path: '**', redirectTo: 'not-found' },
];
