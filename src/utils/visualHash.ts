export interface ImageFingerprint {
  visualHash: string;
  sharpnessScore: number;
  width: number;
  height: number;
  fileSizeKb: number;
  compressedDataUrl: string;
}

/**
 * Computes a 64-bit difference hash (dHash) and Laplacian-like edge sharpness score
 * directly on the device using HTML5 Canvas — zero cloud upload required for duplicate checks.
 */
export async function computeImageFingerprint(file: File): Promise<ImageFingerprint> {
  const dataUrl = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(new Error('Could not read image file'));
    reader.readAsDataURL(file);
  });

  const img = await new Promise<HTMLImageElement>((resolve, reject) => {
    const el = new Image();
    el.onload = () => resolve(el);
    el.onerror = () => reject(new Error('Invalid image file'));
    el.src = dataUrl;
  });

  // 1. Compute 9x8 grayscale dHash (64 bits -> 16 hex chars)
  const hashCanvas = document.createElement('canvas');
  hashCanvas.width = 9;
  hashCanvas.height = 8;
  const hctx = hashCanvas.getContext('2d');
  let visualHash = 'a0b1c2d3e4f50617';

  if (hctx) {
    hctx.drawImage(img, 0, 0, 9, 8);
    const pixels = hctx.getImageData(0, 0, 9, 8).data;
    const gray = (x: number, y: number) => {
      const idx = (y * 9 + x) * 4;
      return pixels[idx] * 0.299 + pixels[idx + 1] * 0.587 + pixels[idx + 2] * 0.114;
    };
    let bits = '';
    for (let y = 0; y < 8; y++) {
      for (let x = 0; x < 8; x++) {
        bits += gray(x, y) > gray(x + 1, y) ? '1' : '0';
      }
    }
    let hex = '';
    for (let i = 0; i < 64; i += 4) {
      hex += parseInt(bits.slice(i, i + 4), 2).toString(16);
    }
    visualHash = hex;
  }

  // 2. Estimate sharpness via edge gradient energy on a 128px sample
  const sharpCanvas = document.createElement('canvas');
  sharpCanvas.width = 128;
  sharpCanvas.height = 128;
  const sctx = sharpCanvas.getContext('2d');
  let sharpnessScore = 78;

  if (sctx) {
    sctx.drawImage(img, 0, 0, 128, 128);
    const data = sctx.getImageData(0, 0, 128, 128).data;
    let edgeSum = 0;
    for (let y = 1; y < 127; y++) {
      for (let x = 1; x < 127; x++) {
        const i = (y * 128 + x) * 4;
        const left = data[i - 4];
        const right = data[i + 4];
        const up = data[i - 128 * 4];
        const down = data[i + 128 * 4];
        edgeSum += Math.abs(left - right) + Math.abs(up - down);
      }
    }
    const meanEdge = edgeSum / (126 * 126);
    sharpnessScore = Math.max(35, Math.min(99, Math.round(meanEdge * 1.45)));
  }

  // 3. Create compressed preview data URL for local viewing / API analysis
  const maxDim = 960;
  const scale = Math.min(1, maxDim / Math.max(img.naturalWidth || 1, img.naturalHeight || 1));
  const outW = Math.max(1, Math.round((img.naturalWidth || 600) * scale));
  const outH = Math.max(1, Math.round((img.naturalHeight || 1000) * scale));

  const previewCanvas = document.createElement('canvas');
  previewCanvas.width = outW;
  previewCanvas.height = outH;
  const pctx = previewCanvas.getContext('2d');
  let compressedDataUrl = dataUrl;
  if (pctx) {
    pctx.drawImage(img, 0, 0, outW, outH);
    compressedDataUrl = previewCanvas.toDataURL('image/jpeg', 0.82);
  }

  return {
    visualHash,
    sharpnessScore,
    width: img.naturalWidth || outW,
    height: img.naturalHeight || outH,
    fileSizeKb: Math.max(12, Math.round(file.size / 1024)),
    compressedDataUrl,
  };
}

/**
 * Computes a deterministic pseudo-perceptual hash from OCR text for text-paste imports.
 */
export function computeTextVisualHash(text: string): string {
  const normalized = text.trim().toLowerCase().replace(/\s+/g, ' ');
  let h1 = 0x811c9dc5;
  let h2 = 0x1000193;
  for (let i = 0; i < normalized.length; i++) {
    const c = normalized.charCodeAt(i);
    h1 ^= c;
    h1 = Math.imul(h1, 0x01000193);
    h2 ^= c + i;
    h2 = Math.imul(h2, 0x85ebca6b);
  }
  const partA = (h1 >>> 0).toString(16).padStart(8, '0');
  const partB = (h2 >>> 0).toString(16).padStart(8, '0');
  return `${partA}${partB}`;
}
