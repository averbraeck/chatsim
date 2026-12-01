// Client-side image preparation: big photos are scaled down before upload; screenshots stay untouched.
const MAX_DIM = 2000;          // longest side after scaling
const KEEP_BELOW_BYTES = 1_500_000;
const KEEP_BELOW_DIM = 2560;

async function decode(file) {
  try { return await createImageBitmap(file, { imageOrientation: 'from-image' }); }
  catch { return await createImageBitmap(file); }
}

const toBlob = (canvas, type, quality) => new Promise(resolve => canvas.toBlob(resolve, type, quality));

/** Returns the original file when it is small enough (or a GIF), else a JPEG scaled to MAX_DIM. */
export async function prepareImage(file) {
  if (file.type === 'image/gif') return file;
  let bmp;
  try { bmp = await decode(file); } catch { return file; }        // let the server judge formats we cannot decode
  const longest = Math.max(bmp.width, bmp.height);
  if (longest <= KEEP_BELOW_DIM && file.size <= KEEP_BELOW_BYTES) { bmp.close?.(); return file; }
  const scale = Math.min(1, MAX_DIM / longest);
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(bmp.width * scale));
  canvas.height = Math.max(1, Math.round(bmp.height * scale));
  canvas.getContext('2d').drawImage(bmp, 0, 0, canvas.width, canvas.height);
  bmp.close?.();
  const blob = await toBlob(canvas, 'image/jpeg', 0.88);
  if (!blob || blob.size >= file.size) return file;
  const name = (file.name || 'image').replace(/\.[^.]+$/, '') + '.jpg';
  return new File([blob], name, { type: 'image/jpeg' });
}

/** Centre-cropped square JPEG for profile pictures. */
export async function squareAvatar(file, size = 256) {
  const bmp = await decode(file);
  const side = Math.min(bmp.width, bmp.height);
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = size;
  canvas.getContext('2d').drawImage(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side, 0, 0, size, size);
  bmp.close?.();
  const blob = await toBlob(canvas, 'image/jpeg', 0.9);
  if (!blob) throw new Error('Could not process the image');
  return blob;
}
