import api from '@/services/api'

export interface ReportJob {
  jobId: string
  tenantId: string
  status: 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED'
  reportType: string
  from: string
  to: string
  format: string
  createdAt: string
  completedAt?: string
  downloadUrl?: string
}

export interface ReportCreateRequest {
  reportType: string
  from: string
  to: string
  format?: 'CSV'
  compression?: 'GZIP' | 'NONE'
  filters?: {
    lotIds?: string[]
    paymentStatus?: string[]
  }
}

export const getReports = async () => {
  const response = await api.get<ReportJob[]>('/v1/reports')
  return response.data
}

export const createReport = async (data: ReportCreateRequest, idempotencyKey?: string) => {
  const config = idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : {}
  const response = await api.post('/v1/reports', data, config)
  return response.data
}

export const getReport = async (jobId: string) => {
  const response = await api.get<ReportJob>(`/v1/reports/${jobId}`)
  return response.data
}
