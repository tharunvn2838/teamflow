import { apiClient } from '@/lib/api/client'
import type { ApiResponse, DashboardSummary } from '@/types/api'

export async function getDashboardSummaryApi(workspaceId: string): Promise<DashboardSummary> {
  const res = await apiClient.get<ApiResponse<DashboardSummary>>(
    `/workspaces/${workspaceId}/dashboard`,
  )
  return res.data.data
}
