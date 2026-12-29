import type { Metadata, Viewport } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Nerzo — Fast Local Essentials & Delivery",
  description:
    "Order water cans, rice, dal, oil, and everyday home essentials from trusted local shops. Full Customer, Delivery, and Shop Owner platform.",
};

export const viewport: Viewport = {
  themeColor: "#1F06AC",
  width: "device-width",
  initialScale: 1,
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en">
      <body className="antialiased min-h-screen bg-nerzo-canvas text-nerzo-ink">
        {children}
      </body>
    </html>
  );
}
