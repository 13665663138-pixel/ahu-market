// Accept new JSON arrays and legacy comma-separated URLs without splitting base64 data.
export function parseProductImages(value) {
  if (!value) return []
  if (Array.isArray(value)) return value.filter(item => typeof item === 'string' && item.trim())
  if (typeof value !== 'string') return []
  const text = value.trim()
  if (!text) return []
  if (text.startsWith('[')) {
    try { return parseProductImages(JSON.parse(text)) } catch { return [] }
  }
  const images = []
  const separators = /,(?=data:image\/|https?:\/\/|\/)/gi
  let start = 0
  // JPEG data often starts with /9j: its MIME comma is not an image separator.
  separators.lastIndex = /^data:image\//i.test(text) ? text.indexOf(',') + 1 : 0
  let match
  while ((match = separators.exec(text))) {
    images.push(text.slice(start, match.index).trim())
    start = match.index + 1
    separators.lastIndex = /^data:image\//i.test(text.slice(start))
      ? Math.max(start, text.indexOf(',', start) + 1) : start
  }
  images.push(text.slice(start).trim())
  return images.filter(Boolean)
}
