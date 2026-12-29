/** Compose measures its host in whole CSS pixels, before the display transform. */
export function landscapeSize(name, expanded, width, height) {
  if (!expanded || name !== 'SnowUnderALamp' || width <= 0 || height <= 0) return;
  const unit = Math.max(1, Math.round(width * 0.7 / 3));
  const w = 3 * unit;
  const h = 2 * unit;
  return { width: w, height: h, scaleX: width / w, scaleY: height / h };
}
