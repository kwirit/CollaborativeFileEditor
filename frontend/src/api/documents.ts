import { apiDelete, apiGet, apiPost, apiPut } from './client'

export interface DocumentSummary {
  id: string
  title: string
  excerpt: string
  updatedAt: string
  createdAt: string
  ownerId?: string
}

export interface DocumentDetail extends DocumentSummary {
  content: string
}

export interface DocumentUpsertRequest {
  title: string
  content: string
}

export interface Collaborator {
  id: number
  documentId: string
  userId: string
  role: string
  addedAt: string
}

export interface AddCollaboratorRequest {
  userId: string
  role: string
}

const MOCK_KEY = 'mock_documents_v1'

const seedDocuments: DocumentDetail[] = [
  {
    id: 'doc-q2-report',
    title: 'Квартальный отчет Q2',
    excerpt: 'Выручка выросла на 18%, удержание пользователей стабилизировалось.',
    content:
      'Квартальный отчет Q2\n\nИтоги периода\nВыручка выросла на 18%, удержание пользователей стабилизировалось, а скорость подготовки отчетов улучшилась благодаря единому шаблону документа.\n\nПлан действий на следующий спринт: упростить процесс ревью, добавить комментарии на полях и подключить реальные эндпоинты после согласования схемы данных.',
    createdAt: new Date(Date.now() - 1000 * 60 * 60 * 24 * 8).toISOString(),
    updatedAt: new Date(Date.now() - 1000 * 60 * 34).toISOString(),
  },
  {
    id: 'doc-product-notes',
    title: 'Заметки по продукту',
    excerpt: 'Список улучшений редактора, комментарии и история версий.',
    content:
      'Заметки по продукту\n\nДобавить совместное редактирование, историю версий, права доступа и быстрый поиск по документам.',
    createdAt: new Date(Date.now() - 1000 * 60 * 60 * 24 * 21).toISOString(),
    updatedAt: new Date(Date.now() - 1000 * 60 * 60 * 5).toISOString(),
  },
]

function normalizeDocument(raw: Partial<DocumentDetail>): DocumentDetail {
  const content = raw.content ?? ''
  const title = raw.title?.trim() || content.split('\n')[0]?.trim() || 'Новый документ'
  const updatedAt = raw.updatedAt ?? new Date().toISOString()
  const createdAt = raw.createdAt ?? updatedAt

  return {
    id: raw.id ?? crypto.randomUUID(),
    title,
    content,
    excerpt: raw.excerpt ?? makeExcerpt(content),
    createdAt,
    updatedAt,
    ownerId: raw.ownerId,
  }
}

function makeExcerpt(content: string): string {
  const text = content.replace(/\s+/g, ' ').trim()
  if (!text) return 'Пустой документ'
  return text.length > 96 ? `${text.slice(0, 96)}...` : text
}

function readMockDocuments(): DocumentDetail[] {
  const raw = localStorage.getItem(MOCK_KEY)
  if (!raw) {
    localStorage.setItem(MOCK_KEY, JSON.stringify(seedDocuments))
    return seedDocuments
  }

  try {
    const parsed = JSON.parse(raw) as Partial<DocumentDetail>[]
    return parsed.map(normalizeDocument)
  } catch {
    localStorage.setItem(MOCK_KEY, JSON.stringify(seedDocuments))
    return seedDocuments
  }
}

function writeMockDocuments(documents: DocumentDetail[]) {
  localStorage.setItem(MOCK_KEY, JSON.stringify(documents))
}

function shouldUseMock(err: unknown) {
  return err instanceof TypeError || err instanceof Error
}

async function withMockFallback<T>(request: () => Promise<T>, fallback: () => T): Promise<T> {
  try {
    return await request()
  } catch (err) {
    if (shouldUseMock(err)) return fallback()
    throw err
  }
}

export function listDocuments(token: string): Promise<DocumentSummary[]> {
  return withMockFallback(
    () => apiGet<DocumentSummary[]>('/documents', token),
    () =>
      readMockDocuments()
        .sort((a, b) => Date.parse(b.updatedAt) - Date.parse(a.updatedAt))
        .map(({ content: _content, ...summary }) => summary),
  )
}

export function getDocument(id: string, token: string): Promise<DocumentDetail> {
  return withMockFallback(
    () => apiGet<DocumentDetail>(`/documents/${id}`, token),
    () => {
      const document = readMockDocuments().find(item => item.id === id)
      if (!document) throw new Error('Document not found')
      return document
    },
  )
}

export function createDocument(
  data: DocumentUpsertRequest,
  token: string,
): Promise<DocumentDetail> {
  return withMockFallback(
    () => apiPost<DocumentDetail>('/documents', data, token),
    () => {
      const now = new Date().toISOString()
      const document = normalizeDocument({
        ...data,
        id: crypto.randomUUID(),
        createdAt: now,
        updatedAt: now,
      })
      writeMockDocuments([document, ...readMockDocuments()])
      return document
    },
  )
}

export function updateDocument(
  id: string,
  data: DocumentUpsertRequest,
  token: string,
): Promise<DocumentDetail> {
  return withMockFallback(
    () => apiPut<DocumentDetail>(`/documents/${id}`, data, token),
    () => {
      const documents = readMockDocuments()
      const index = documents.findIndex(item => item.id === id)
      if (index === -1) throw new Error('Document not found')

      const updated = normalizeDocument({
        ...documents[index],
        ...data,
        excerpt: makeExcerpt(data.content),
        updatedAt: new Date().toISOString(),
      })
      documents[index] = updated
      writeMockDocuments(documents)
      return updated
    },
  )
}

export function deleteDocument(id: string, token: string): Promise<void> {
  return withMockFallback(
    () => apiDelete(`/documents/${id}`, token),
    () => {
      writeMockDocuments(readMockDocuments().filter(item => item.id !== id))
    },
  )
}

export function listCollaborators(id: string, token: string): Promise<Collaborator[]> {
  return apiGet<Collaborator[]>(`/documents/${id}/collaborators`, token)
}

export function addCollaborator(id: string, data: AddCollaboratorRequest, token: string): Promise<Collaborator> {
  return apiPost<Collaborator>(`/documents/${id}/collaborators`, data, token)
}

export function removeCollaborator(id: string, userId: string, token: string): Promise<void> {
  return apiDelete(`/documents/${id}/collaborators/${userId}`, token)
}

export interface FileAttachment {
  id: number
  documentId: string
  fileKey: string
  fileName: string
  fileSize: number
  mimeType: string
  uploadedBy: string
  uploadedAt: string
}

export interface AttachFileRequest {
  fileKey: string
  fileName: string
  fileSize: number
  mimeType: string
}

export function listFiles(id: string, token: string): Promise<FileAttachment[]> {
  return apiGet<FileAttachment[]>(`/documents/${id}/files`, token)
}

export function attachFile(id: string, data: AttachFileRequest, token: string): Promise<FileAttachment> {
  return apiPost<FileAttachment>(`/documents/${id}/files`, data, token)
}

export function detachFile(id: string, fileId: number, token: string): Promise<void> {
  return apiDelete(`/documents/${id}/files/${fileId}`, token)
}

export interface VersionInfo {
  id: number
  version: number
  content: string
  createdAt: string
}

export function getVersions(id: string, token: string): Promise<VersionInfo[]> {
  return apiGet<VersionInfo[]>(`/documents/${id}/versions`, token)
}

export function getVersion(id: string, version: number, token: string): Promise<VersionInfo> {
  return apiGet<VersionInfo>(`/documents/${id}/versions/${version}`, token)
}
