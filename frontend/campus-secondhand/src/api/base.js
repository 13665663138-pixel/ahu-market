// VITE_API_BASE is the API root, for example /api or https://host.example/api.
export const API_BASE = (import.meta.env.VITE_API_BASE || '/api').replace(/\/+$/, '')
