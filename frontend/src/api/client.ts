const BASE_URL = '/api'

export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

async function request<T>(
  method: string,
  path: string,
  body?: unknown,
  token?: string,
): Promise<T> {
  const headers: Record<string, string> = {}
  if (body) headers['Content-Type'] = 'application/json'
  if (token) headers['Authorization'] = `Bearer ${token}`

  const res = await fetch(`${BASE_URL}${path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  })

  if (!res.ok) {
    const text = await res.text().catch(() => 'Unknown error')
    throw new ApiError(res.status, text)
  }

  const contentType = res.headers.get('content-type')
  if (contentType?.includes('application/json')) {
    return res.json()
  }
  return undefined as T
}

export function apiPost<T>(path: string, body: unknown, token?: string) {
  return request<T>('POST', path, body, token)
}

export function apiGet<T>(path: string, token?: string) {
  return request<T>('GET', path, undefined, token)
}

export function apiPut<T>(path: string, body: unknown, token?: string) {
  return request<T>('PUT', path, body, token)
}

export function apiDelete(path: string, token?: string) {
  return request<void>('DELETE', path, undefined, token)
}
