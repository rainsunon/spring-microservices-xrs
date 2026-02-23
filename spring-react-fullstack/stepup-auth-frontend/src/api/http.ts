import axios from 'axios';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080';

export const http = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15_000
});

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('stepup_auth_token_v1');
  if (token) {
    config.headers = config.headers ?? {};
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});
