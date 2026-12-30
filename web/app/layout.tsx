import type { Metadata, Viewport } from "next";
import { Plus_Jakarta_Sans } from "next/font/google";
import "./globals.css";

const plusJakarta = Plus_Jakarta_Sans({
  subsets: ["latin"],
  weight: ["400", "500", "600", "700", "800"],
  variable: "--font-jakarta",
  display: "swap",
});

export const metadata: Metadata = {
  title: "Nerzo — Fast Local Essentials & Delivery",
  description:
    "Order water cans, rice, dal, oil, and everyday home essentials from trusted local shops. Full Customer and Shop Owner platform.",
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
    <html lang="en" className={plusJakarta.variable}>
      <body className="font-sans antialiased min-h-screen text-nerzo-ink">
        {children}
      </body>
    </html>
  );
}
