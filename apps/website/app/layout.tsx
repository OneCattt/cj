import type { ReactNode } from 'react';
import './globals.css';

export const metadata = {
  title: 'Storefront',
};

export const viewport = {
  width: 'device-width',
  initialScale: 1,
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body
        style={{
          margin: 0,
          fontFamily: 'system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif',
          background: '#ffffff',
          color: '#0f172a',
        }}
      >
        {children}
      </body>
    </html>
  );
}
