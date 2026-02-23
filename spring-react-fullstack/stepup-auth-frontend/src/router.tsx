import { createBrowserRouter, redirect } from 'react-router-dom';

import { AppLayout } from '@/ui/layout/AppLayout';
import { DashboardPage } from '@/ui/pages/DashboardPage';
import { LoginPage } from '@/ui/pages/LoginPage';
import { RegisterPage } from '@/ui/pages/RegisterPage';
import { AuthorizePage } from '@/ui/pages/AuthorizePage';
import { StepUpVerifyPage } from '@/ui/pages/StepUpVerifyPage';
import { requireAuthLoader } from '@/state/requireAuthLoader';

export const router = createBrowserRouter([
  {
    path: '/',
    element: <AppLayout />,
    children: [
      { index: true, element: <DashboardPage /> },
      { path: 'login', element: <LoginPage /> },
      { path: 'register', element: <RegisterPage /> },
      { path: 'authorize', loader: requireAuthLoader, element: <AuthorizePage /> },
      { path: 'stepup/:challengeId/verify', loader: requireAuthLoader, element: <StepUpVerifyPage /> },
      { path: '*', loader: async () => redirect('/') }
    ]
  }
]);
