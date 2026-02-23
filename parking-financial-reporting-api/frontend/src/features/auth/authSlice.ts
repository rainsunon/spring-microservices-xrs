import { createSlice, PayloadAction } from '@reduxjs/toolkit'
import { RootState } from '../../store'

interface AuthState {
  token: string | null
  tenantId: string | null
  isAuthenticated: boolean
}

const initialState: AuthState = {
  token: localStorage.getItem('token'),
  tenantId: localStorage.getItem('tenantId'),
  isAuthenticated: !!localStorage.getItem('token'),
}

export const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    login: (state, action: PayloadAction<{ token: string; tenantId: string }>) => {
      state.token = action.payload.token
      state.tenantId = action.payload.tenantId
      state.isAuthenticated = true
      localStorage.setItem('token', action.payload.token)
      localStorage.setItem('tenantId', action.payload.tenantId)
    },
    logout: (state) => {
      state.token = null
      state.tenantId = null
      state.isAuthenticated = false
      localStorage.removeItem('token')
      localStorage.removeItem('tenantId')
    },
  },
})

export const { login, logout } = authSlice.actions

export const selectAuth = (state: RootState) => state.auth

export default authSlice.reducer
