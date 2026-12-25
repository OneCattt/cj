'use client';

import { useState } from 'react';
import type { PublicProductImageItem } from '@cj/shared';

interface ProductGalleryProps {
  productName: string;
  images: PublicProductImageItem[];
  primaryColor: string;
}

export function ProductGallery({ productName, images, primaryColor }: ProductGalleryProps) {
  const [activeIndex, setActiveIndex] = useState(0);
  const current = images[activeIndex] || images[0] || null;

  if (!current) {
    return (
      <div
        style={{
          aspectRatio: '4 / 3',
          width: '100%',
          borderRadius: '12px',
          border: '1px solid #e2e8f0',
          backgroundColor: '#f8fafc',
          display: 'grid',
          placeItems: 'center',
          color: '#94a3b8',
          fontSize: '0.9rem',
        }}
      >
        No product image
      </div>
    );
  }

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
      <div
        style={{
          aspectRatio: '4 / 3',
          width: '100%',
          borderRadius: '12px',
          border: '1px solid #e2e8f0',
          backgroundColor: '#ffffff',
          overflow: 'hidden',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <img
          src={current.url}
          alt={productName}
          style={{
            width: '100%',
            height: '100%',
            objectFit: 'contain',
            display: 'block',
          }}
        />
      </div>

      {images.length > 1 && (
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fill, minmax(64px, 1fr))',
            gap: '8px',
          }}
        >
          {images.map((img, idx) => {
            const selected = idx === activeIndex;
            return (
              <button
                key={img.assetId}
                type="button"
                onClick={() => setActiveIndex(idx)}
                aria-label={`View image ${idx + 1}`}
                style={{
                  padding: 0,
                  aspectRatio: '1 / 1',
                  borderRadius: '8px',
                  overflow: 'hidden',
                  border: selected ? `2px solid ${primaryColor}` : '1px solid #e2e8f0',
                  backgroundColor: '#ffffff',
                  cursor: 'pointer',
                }}
              >
                <img
                  src={img.url}
                  alt={img.originalName || `${productName} ${idx + 1}`}
                  style={{
                    width: '100%',
                    height: '100%',
                    objectFit: 'cover',
                    display: 'block',
                  }}
                />
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}
