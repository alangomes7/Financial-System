import type { Metadata } from "next";
import "./globals.css";
import { LocaleProvider } from "@/lib/i18n";
import { ToastProvider } from "@/lib/toast-context";
import { AuthProvider } from "@/lib/auth-context";
import { DesktopRuntimeGate } from "@/components/desktop/DesktopRuntimeGate";

export const metadata: Metadata = {
  title: "FinControl | Multi-Tenant Financial System",
  description:
    "Multi-tenant SaaS for company sales, inventory, installments, payments, and WhatsApp reminders.",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en">
      <body className="min-h-dvh bg-slate-50 font-sans text-slate-900 antialiased">
        <LocaleProvider>
          <ToastProvider>
            <DesktopRuntimeGate>
              <AuthProvider>{children}</AuthProvider>
            </DesktopRuntimeGate>
          </ToastProvider>
        </LocaleProvider>
      </body>
    </html>
  );
}
