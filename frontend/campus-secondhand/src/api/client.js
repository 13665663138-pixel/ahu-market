import axios from 'axios'
import { API_BASE } from './base'

// Existing admin calls include /api; resolve them against the same configured root.
const client = axios.create()
client.interceptors.request.use((config) => {
  if (config.url?.startsWith('/api/')) config.url = `${API_BASE}${config.url.slice(4)}`
  return config
})
export default client
