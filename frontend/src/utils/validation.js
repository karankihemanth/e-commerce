export function sanitizeText(value) {
  if (typeof value !== 'string') return '';
  return value.normalize('NFKC').replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, '').trim();
}

export function sanitizeEmail(value) {
  return sanitizeText(value).toLowerCase();
}

export async function validateImageFilesClient(fileList) {
  const files = Array.from(fileList || []);
  if (files.length === 0) return 'Select at least one JPG, JPEG, or PNG image.';
  if (files.length > 10) return 'You can upload up to 10 images per request.';

  for (const file of files) {
    const name = file.name || '';
    if (name.includes('..') || name.includes('/') || name.includes('\\')) {
      return `Unsafe filename: ${name}`;
    }
    const dotCount = (name.match(/\./g) || []).length;
    if (dotCount !== 1) {
      return `Invalid filename (multiple extensions disallowed): ${name}`;
    }
    const ext = name.split('.').pop().toLowerCase();
    if (!['jpg', 'jpeg', 'png'].includes(ext)) {
      return `Unsupported format (${ext}). Only JPG, JPEG, and PNG are allowed.`;
    }
    if (!['image/jpeg', 'image/jpg', 'image/png'].includes(file.type)) {
      return `Invalid MIME type for ${name}. Only JPEG and PNG images are allowed.`;
    }
    if (file.size > 5 * 1024 * 1024) {
      return `${name} exceeds the 5 MB file limit.`;
    }
    const header = new Uint8Array(await file.slice(0, 8).arrayBuffer());
    const isJpeg = header.length >= 3 && header[0] === 0xff && header[1] === 0xd8 && header[2] === 0xff;
    const isPng =
      header.length >= 8 &&
      header[0] === 0x89 && header[1] === 0x50 && header[2] === 0x4e && header[3] === 0x47 &&
      header[4] === 0x0d && header[5] === 0x0a && header[6] === 0x1a && header[7] === 0x0a;
    if (!isJpeg && !isPng) {
      return `${name} does not contain valid JPEG or PNG image data.`;
    }
  }
  return null;
}

export function generateIdempotencyKey(orderId) {
  const rand = crypto.randomUUID ? crypto.randomUUID().replace(/-/g, '') : `${Date.now()}${Math.random().toString(16).slice(2)}`;
  return `PAY_${orderId}_${rand.slice(0, 20)}`;
}
