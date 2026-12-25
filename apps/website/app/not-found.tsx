export default function NotFoundPage() {
  return (
    <main
      style={{
        minHeight: '100vh',
        display: 'grid',
        placeItems: 'center',
        padding: '24px',
        backgroundColor: '#f8fafc',
        color: '#0f172a',
      }}
    >
      <div style={{ textAlign: 'center', maxWidth: '420px' }}>
        <div style={{ fontSize: '0.85rem', fontWeight: 600, color: '#64748b', letterSpacing: '0.08em' }}>
          404
        </div>
        <h1 style={{ margin: '8px 0 0', fontSize: '1.5rem', fontWeight: 700 }}>
          Page Not Found
        </h1>
        <p style={{ marginTop: '10px', fontSize: '0.92rem', color: '#64748b', lineHeight: 1.6 }}>
          The requested site or page is unavailable or has not been published.
        </p>
      </div>
    </main>
  );
}
