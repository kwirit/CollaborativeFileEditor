import { apiPost, apiGet } from './client'

export interface LoginRequest {
  email: string
  password: string
}

export interface RegisterRequest {
  username: string
  email: string
  password: string
}

export interface TokenResponse {
  token: string
}

export interface UserResponse {
  id: string
  username: string
  email: string
  createdAt: string
}

export function login(data: LoginRequest): Promise<TokenResponse> {
  return apiPost<TokenResponse>('/users/login', data)
}

export function register(data: RegisterRequest): Promise<TokenResponse> {
  return apiPost<TokenResponse>('/users/register', data)
}

export function getMe(token: string): Promise<UserResponse> {
  return apiGet<UserResponse>('/users/me', token)
}

export function searchUserByEmail(email: string, token: string): Promise<UserResponse> {
  return apiGet<UserResponse>(`/users/search?email=${encodeURIComponent(email)}`, token)
}

export function getUserById(id: string, token: string): Promise<UserResponse> {
  return apiGet<UserResponse>(`/users/${id}`, token)
}
