import { createSlice, createAsyncThunk } from '@reduxjs/toolkit'
import { getReports, ReportJob, createReport, ReportCreateRequest } from '@/api/reports'

interface ReportsState {
  jobs: ReportJob[]
  loading: boolean
  error: string | null
}

const initialState: ReportsState = {
  jobs: [],
  loading: false,
  error: null,
}

export const fetchReports = createAsyncThunk('reports/fetch', async () => {
  const response = await getReports()
  return response
})

export const addReport = createAsyncThunk(
  'reports/add',
  async ({ data, idempotencyKey }: { data: ReportCreateRequest; idempotencyKey?: string }) => {
    const response = await createReport(data, idempotencyKey)
    return response
  }
)

const reportsSlice = createSlice({
  name: 'reports',
  initialState,
  reducers: {},
  extraReducers: (builder) => {
    builder
      .addCase(fetchReports.pending, (state) => {
        state.loading = true
        state.error = null
      })
      .addCase(fetchReports.fulfilled, (state, action) => {
        state.loading = false
        state.jobs = action.payload || []
      })
      .addCase(fetchReports.rejected, (state, action) => {
        state.loading = false
        state.error = action.error.message || 'Failed to fetch reports'
      })
      .addCase(addReport.fulfilled, (state, action) => {
        // Add the newly created job to the list
        state.jobs.unshift(action.payload)
      })
  },
})

export default reportsSlice.reducer
