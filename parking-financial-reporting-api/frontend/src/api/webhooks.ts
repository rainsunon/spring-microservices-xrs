import api from '@/services/api'

export interface WebhookConfig {
  url: string
  secret: string
  enabled: boolean
}

export type WebhookUpsert = WebhookConfig

export interface WebhookTestRequest {
  nonce?: string
}

export interface WebhookTestResult {
  statusCode: number
  body: string
}

export const getWebhook = async () => {
  const response = await api.get<WebhookConfig>('/v1/webhooks')
  return response.data
}

export const upsertWebhook = async (data: WebhookUpsert) => {
  const response = await api.post<WebhookConfig>('/v1/webhooks', data)
  return response.data
}

export const testWebhook = async (data?: WebhookTestRequest) => {
  const response = await api.post<WebhookTestResult>('/v1/webhooks/test', data)
  return response.data
}
