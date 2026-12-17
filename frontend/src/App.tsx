import { Route, Routes } from "react-router";
import { RequireAuth } from "./auth";
import { Layout } from "./components/Layout";
import { CalendarPage } from "./pages/CalendarPage";
import { EditEventPage, NewEventPage } from "./pages/EventFormPage";
import { EventPage } from "./pages/EventPage";
import { HomePage } from "./pages/HomePage";
import { LoginPage } from "./pages/LoginPage";
import { MyEventsPage } from "./pages/MyEventsPage";
import { NotFoundPage } from "./pages/NotFoundPage";
import { NotificationsPage } from "./pages/NotificationsPage";
import { ForgotPasswordPage, ResetPasswordPage } from "./pages/PasswordResetPages";
import { ReportsPage } from "./pages/ReportsPage";
import { SettingsPage } from "./pages/SettingsPage";
import { VerifyEmailPage } from "./pages/VerifyEmailPage";

/**
 * 画面の一覧。ログインが要る画面だけ RequireAuth で包む。
 * 画面を足したら、URL を直接開けるように backend の SpaController にも足す
 */
export function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<HomePage />} />
        <Route path="login" element={<LoginPage key="login" mode="login" />} />
        <Route path="register" element={<LoginPage key="register" mode="register" />} />
        <Route path="verify-email" element={<VerifyEmailPage />} />
        <Route path="forgot-password" element={<ForgotPasswordPage />} />
        <Route path="reset-password" element={<ResetPasswordPage />} />
        <Route path="calendar" element={<CalendarPage />} />
        <Route path="events/:id" element={<EventPage />} />
        <Route path="invite/:code" element={<EventPage />} />
        <Route
          path="events/new"
          element={
            <RequireAuth>
              <NewEventPage />
            </RequireAuth>
          }
        />
        <Route
          path="events/:id/edit"
          element={
            <RequireAuth>
              <EditEventPage />
            </RequireAuth>
          }
        />
        <Route
          path="me/events"
          element={
            <RequireAuth>
              <MyEventsPage key="joined" kind="JOINED" />
            </RequireAuth>
          }
        />
        <Route
          path="me/events/hosting"
          element={
            <RequireAuth>
              <MyEventsPage key="hosting" kind="HOSTING" />
            </RequireAuth>
          }
        />
        <Route
          path="me/events/bookmarks"
          element={
            <RequireAuth>
              <MyEventsPage key="bookmarks" kind="BOOKMARKED" />
            </RequireAuth>
          }
        />
        <Route
          path="notifications"
          element={
            <RequireAuth>
              <NotificationsPage />
            </RequireAuth>
          }
        />
        <Route
          path="admin/reports"
          element={
            <RequireAuth>
              <ReportsPage />
            </RequireAuth>
          }
        />
        <Route
          path="settings"
          element={
            <RequireAuth>
              <SettingsPage />
            </RequireAuth>
          }
        />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
