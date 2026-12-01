import { describe, expect, it } from 'vitest'
import { parseProductImages } from '../productImages'

describe('现有商品图片兼容', () => {
  it('保留JPEG的MIME逗号和以斜杠开头的内容', () => {
    const jpeg = 'data:image/jpeg;base64,/9j/4AAQ/TEST=='
    const other = 'data:image/jpeg;base64,/9j/SECOND=='
    expect(parseProductImages(jpeg)).toEqual([jpeg])
    expect(parseProductImages(`${jpeg},${other},/sample/cup.png`)).toEqual([jpeg, other, '/sample/cup.png'])
    expect(parseProductImages(JSON.stringify([jpeg, other]))).toEqual([jpeg, other])
  })
  it('兼容旧URL列表与空值，不把损坏JSON当作图片', () => {
    expect(parseProductImages('https://example.org/a.jpg,/sample/b.png')).toEqual(['https://example.org/a.jpg', '/sample/b.png'])
    expect(parseProductImages('[invalid')).toEqual([])
    expect(parseProductImages(null)).toEqual([])
  })
})
