import { ReviewsPage } from '@/pages/ReviewsPage';
import { WorkerDirectory } from '@/features/reviews/Reputation';
import { PageHeader } from '@/components/PageHeader';
import { createBrowserRouter, Navigate, Outlet, type RouteObject } from 'react-router';
import { AdminDashboardLayout } from '@/app/layouts/AdminDashboardLayout';
import { CustomerAccountLayout } from '@/app/layouts/CustomerAccountLayout';
import { PublicLayout } from '@/app/layouts/PublicLayout';
import { WorkerDashboardLayout } from '@/app/layouts/WorkerDashboardLayout';
import { GuestRoute, ProtectedRoute } from '@/features/auth/components/RouteGuards';
import { WORKER_VERIFICATION_PATH } from '@/features/auth/lib/role-routes';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';
import { RequireApprovedWorker } from '@/features/worker-verification/components/RequireApprovedWorker';
import {
  AdminChatDisputesPage,
  AdminChatDisputeDetailPage,
} from '@/pages/admin/AdminChatDisputesPage';
import { AdminHomePage } from '@/pages/admin/AdminHomePage';
import { AdminAuditLogsPage } from '@/pages/admin/AdminAuditLogsPage';
import { AdminReportsPage } from '@/pages/admin/AdminReportsPage';
import { AdminSettingsPage } from '@/pages/admin/AdminSettingsPage';
import { AdminDisputeDetailPage } from '@/pages/admin/disputes/AdminDisputeDetailPage';
import { AdminDisputesPage } from '@/pages/admin/disputes/AdminDisputesPage';
import { AdminBookingDetailPage } from '@/pages/admin/operations/AdminBookingDetailPage';
import { AdminBookingsPage } from '@/pages/admin/operations/AdminBookingsPage';
import { AdminServiceRequestDetailPage } from '@/pages/admin/operations/AdminServiceRequestDetailPage';
import { AdminServiceRequestsPage } from '@/pages/admin/operations/AdminServiceRequestsPage';
import { AdminUserDetailPage } from '@/pages/admin/users/AdminUserDetailPage';
import { AdminUsersPage } from '@/pages/admin/users/AdminUsersPage';
import { DisputeDetailPage } from '@/pages/disputes/DisputeDetailPage';
import { DisputesPage } from '@/pages/disputes/DisputesPage';
import { OpenDisputePage } from '@/pages/disputes/OpenDisputePage';
import { AdminFinancePage } from '@/pages/admin/finance/AdminFinancePage';
import { AdminServiceCategoriesPage } from '@/pages/admin/AdminServiceCategoriesPage';
import { AdminWorkerVerificationDetailPage } from '@/pages/admin/AdminWorkerVerificationDetailPage';
import { AdminWorkerVerificationsPage } from '@/pages/admin/AdminWorkerVerificationsPage';
import { LoginPage } from '@/pages/auth/LoginPage';
import { BecomeWorkerPage } from '@/pages/auth/BecomeWorkerPage';
import { RegisterPage } from '@/pages/auth/RegisterPage';
import { CustomerAccountPage } from '@/pages/customer/CustomerAccountPage';
import { CustomerAddressesPage } from '@/pages/customer/CustomerAddressesPage';
import { CustomerPaymentsPage } from '@/pages/customer/CustomerPaymentsPage';
import { CustomerSettingsPage } from '@/pages/customer/CustomerSettingsPage';
import { CustomerProfilePage } from '@/pages/customer/CustomerProfilePage';
import { EditServiceRequestPage } from '@/pages/customer/requests/EditServiceRequestPage';
import { NewServiceRequestPage } from '@/pages/customer/requests/NewServiceRequestPage';
import { ServiceRequestDetailPage } from '@/pages/customer/requests/ServiceRequestDetailPage';
import { ServiceRequestsPage } from '@/pages/customer/requests/ServiceRequestsPage';
import { ForbiddenPage } from '@/pages/errors/ForbiddenPage';
import { NotFoundPage } from '@/pages/errors/NotFoundPage';
import { HomePage } from '@/pages/HomePage';
import { MarketplacePage } from '@/pages/marketplace/MarketplacePage';
import { PublicWorkerProfilePage } from '@/pages/marketplace/PublicWorkerProfilePage';
import { HowItWorksPage } from '@/pages/marketplace/HowItWorksPage';
import { ServicesPage } from '@/pages/marketplace/ServicesPage';
import { WorkerBookingDetailPage } from '@/pages/worker/bookings/WorkerBookingDetailPage';
import { WorkerBookingsPage } from '@/pages/worker/bookings/WorkerBookingsPage';
import { WorkerHomePage } from '@/pages/worker/WorkerHomePage';
import { WorkerEarningsPage } from '@/pages/worker/WorkerEarningsPage';
import { WorkerWalletPage } from '@/pages/worker/WorkerWalletPage';
import { VnpayMockPage } from '@/pages/payments/VnpayMockPage';
import { VnpayReturnPage } from '@/pages/payments/VnpayReturnPage';
import { WorkerJobDetailPage } from '@/pages/worker/jobs/WorkerJobDetailPage';
import { WorkerJobsPage } from '@/pages/worker/jobs/WorkerJobsPage';
import { WorkerQuotationDetailPage } from '@/pages/worker/quotations/WorkerQuotationDetailPage';
import { WorkerQuotationsPage } from '@/pages/worker/quotations/WorkerQuotationsPage';
import { WorkerProfilePage } from '@/pages/worker/WorkerProfilePage';
import { WorkerSettingsPage } from '@/pages/worker/WorkerSettingsPage';
import { WorkerVerificationPage } from '@/pages/worker/WorkerVerificationPage';

import { MessagesPage } from '@/pages/communication/MessagesPage';
import { NotificationsPage } from '@/pages/communication/NotificationsPage';

const customerAccountPages: Record<string, React.ReactNode> = {
  [CUSTOMER_PAGES.profile.to]: <CustomerProfilePage />,
  [CUSTOMER_PAGES.addresses.to]: <CustomerAddressesPage />,
  [CUSTOMER_PAGES.reviews.to]: <ReviewsPage scope="customer" />,
  [CUSTOMER_PAGES.payments.to]: <CustomerPaymentsPage />,
  [CUSTOMER_PAGES.disputes.to]: <DisputesPage side="customer" />,
  [CUSTOMER_PAGES.settings.to]: <CustomerSettingsPage />,
};

export const routes: RouteObject[] = [
  {
    element: <PublicLayout />,
    children: [
      { path: '/', element: <HomePage /> },
      { path: '/services', element: <ServicesPage /> },
      { path: '/how-it-works', element: <HowItWorksPage /> },
      {
        path: '/services/:slug',
        element: (
          <MarketplacePage
            title="Chi tiết dịch vụ"
            backTo="/services"
            backLabel="Xem danh mục dịch vụ"
          />
        ),
      },
      {
        path: '/workers',
        element: (
          <section className="mx-auto grid max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
            <PageHeader
              title="Tìm thợ sửa chữa"
              description="Tham khảo hồ sơ đã xác minh và đánh giá từ khách hàng."
            />
            <WorkerDirectory />
          </section>
        ),
      },
      { path: '/workers/:id', element: <PublicWorkerProfilePage /> },
      // Guests may start describing their need; publishing requires a customer session.
      { path: '/customer/requests/new', element: <NewServiceRequestPage /> },
    ],
  },
  {
    element: <GuestRoute />,
    children: [
      { path: '/login', element: <LoginPage /> },
      { path: '/register', element: <RegisterPage /> },
      { path: '/become-worker', element: <BecomeWorkerPage /> },
    ],
  },
  {
    element: <ProtectedRoute allowedRoles={['CUSTOMER']} />,
    children: [
      { path: '/customer', element: <Navigate to="/" replace /> },
      {
        element: <CustomerAccountLayout />,
        children: Object.values(CUSTOMER_PAGES)
          .filter(
            (page) =>
              page !== CUSTOMER_PAGES.requests &&
              page !== CUSTOMER_PAGES.messages &&
              page !== CUSTOMER_PAGES.notifications,
          )
          .map(({ to, label }): RouteObject => ({
            path: to,
            element: customerAccountPages[to] ?? <CustomerAccountPage title={label} />,
          }))
          .concat([
            { path: '/customer/disputes/new', element: <OpenDisputePage side="customer" /> },
            { path: '/customer/disputes/:id', element: <DisputeDetailPage side="customer" /> },
          ]),
      },
      {
        element: <PublicLayout />,
        children: [
          {
            element: (
              <div className="mx-auto max-w-6xl space-y-6 px-4 py-8 sm:px-6 sm:py-12">
                <Outlet />
              </div>
            ),
            children: [
              { path: CUSTOMER_PAGES.messages.to, element: <MessagesPage /> },
              { path: CUSTOMER_PAGES.notifications.to, element: <NotificationsPage /> },
            ],
          },
          { path: CUSTOMER_PAGES.requests.to, element: <ServiceRequestsPage /> },
          { path: '/customer/requests/:id', element: <ServiceRequestDetailPage /> },
          { path: '/customer/requests/:id/edit', element: <EditServiceRequestPage /> },
        ],
      },
    ],
  },
  {
    element: <ProtectedRoute allowedRoles={['WORKER']} />,
    children: [
      {
        element: <WorkerDashboardLayout />,
        children: [
          { path: WORKER_VERIFICATION_PATH, element: <WorkerVerificationPage /> },
          { path: '/worker/profile', element: <WorkerProfilePage /> },
          { path: '/worker/settings', element: <WorkerSettingsPage /> },
          { path: '/worker/messages', element: <MessagesPage /> },
          { path: '/worker/notifications', element: <NotificationsPage /> },
          // Reachable after a suspension too, so debts can be repaid and balances withdrawn.
          { path: '/worker/wallet', element: <WorkerWalletPage /> },
          { path: '/worker/earnings', element: <WorkerEarningsPage /> },
          {
            element: <RequireApprovedWorker />,
            children: [
              { path: '/worker', element: <WorkerHomePage /> },
              { path: '/worker/reviews', element: <ReviewsPage scope="worker" /> },
              { path: '/worker/jobs', element: <WorkerJobsPage /> },
              { path: '/worker/jobs/:id', element: <WorkerJobDetailPage /> },
              { path: '/worker/quotations', element: <WorkerQuotationsPage /> },
              { path: '/worker/quotations/:id', element: <WorkerQuotationDetailPage /> },
              { path: '/worker/bookings', element: <WorkerBookingsPage /> },
              { path: '/worker/bookings/:id', element: <WorkerBookingDetailPage /> },
              { path: '/worker/disputes', element: <DisputesPage side="worker" /> },
              { path: '/worker/disputes/new', element: <OpenDisputePage side="worker" /> },
              { path: '/worker/disputes/:id', element: <DisputeDetailPage side="worker" /> },
            ],
          },
        ],
      },
    ],
  },
  {
    element: <ProtectedRoute allowedRoles={['ADMIN']} />,
    children: [
      {
        element: <AdminDashboardLayout />,
        children: [
          { path: '/admin', element: <AdminHomePage /> },
          { path: '/admin/reviews', element: <ReviewsPage scope="admin" /> },
          { path: '/admin/notifications', element: <NotificationsPage /> },
          { path: '/admin/chat-disputes', element: <AdminChatDisputesPage /> },
          { path: '/admin/chat-disputes/:id', element: <AdminChatDisputeDetailPage /> },
          { path: '/admin/worker-verifications', element: <AdminWorkerVerificationsPage /> },
          {
            path: '/admin/worker-verifications/:applicationId',
            element: <AdminWorkerVerificationDetailPage />,
          },
          { path: '/admin/service-categories', element: <AdminServiceCategoriesPage /> },
          { path: '/admin/finance', element: <AdminFinancePage /> },
          { path: '/admin/finance/:section', element: <AdminFinancePage /> },
          { path: '/admin/finance/:section/:id', element: <AdminFinancePage /> },
          { path: '/admin/users', element: <AdminUsersPage /> },
          { path: '/admin/users/:id', element: <AdminUserDetailPage /> },
          { path: '/admin/service-requests', element: <AdminServiceRequestsPage /> },
          { path: '/admin/service-requests/:id', element: <AdminServiceRequestDetailPage /> },
          { path: '/admin/bookings', element: <AdminBookingsPage /> },
          { path: '/admin/bookings/:id', element: <AdminBookingDetailPage /> },
          { path: '/admin/disputes', element: <AdminDisputesPage /> },
          { path: '/admin/disputes/:id', element: <AdminDisputeDetailPage /> },
          { path: '/admin/reports', element: <AdminReportsPage /> },
          { path: '/admin/settings', element: <AdminSettingsPage /> },
          { path: '/admin/audit-logs', element: <AdminAuditLogsPage /> },
        ],
      },
    ],
  },
  {
    // VNPay return and the local mock checkout (customers pay invoices, workers deposits).
    element: <ProtectedRoute allowedRoles={['CUSTOMER', 'WORKER']} />,
    children: [
      {
        element: <PublicLayout />,
        children: [
          { path: '/payments/vnpay-return', element: <VnpayReturnPage /> },
          { path: '/payments/vnpay-mock', element: <VnpayMockPage /> },
        ],
      },
    ],
  },
  { path: '/403', element: <ForbiddenPage /> },
  { path: '*', element: <NotFoundPage /> },
];

export const router = createBrowserRouter(routes);
