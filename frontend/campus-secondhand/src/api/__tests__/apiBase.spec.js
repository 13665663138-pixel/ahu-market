import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

describe('configured public API root', () => {
  beforeEach(() => {
    vi.resetModules()
    localStorage.clear()
    sessionStorage.clear()
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true, status: 200,
      json: async () => ({ code: 200, data: { id: 1 } }),
    }))
  })
  afterEach(() => { vi.unstubAllEnvs(); vi.unstubAllGlobals() })

  it.each(['/api', 'https://backend.example/api/'])('uses %s consistently for auth, profile and products', async (root) => {
    vi.stubEnv('VITE_API_BASE', root)
    const base = root.replace(/\/+$/, '')
    const auth = await import('../auth')
    const user = await import('../user')
    const product = await import('../product')
    await auth.login({ username: 'demo', password: 'test-only' })
    await user.getProfile()
    await product.getProductList()
    expect(fetch.mock.calls.map(([url]) => url)).toEqual([
      `${base}/auth/login`, `${base}/user/profile`, `${base}/products/list`,
    ])
  })
})
