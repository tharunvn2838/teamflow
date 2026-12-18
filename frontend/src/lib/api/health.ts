import { apiClient } from '@/lib/api/client'
import type { ApiResponse, HealthStatus } from '@/types/api'

export async function fetchSystemHealth(): Promise<ApiResponse<HealthStatus>> {
  const response = await apiClient.get<ApiResponse<HealthStatus>>('/health')
  return response.data
}
