import { Routes, Route, Navigate } from 'react-router-dom'
import { useSelector } from 'react-redux'
import { RootState } from './store'
import Layout from './components/layout/Layout'
import LoginPage from './pages/LoginPage'
import ReportsPage from './pages/ReportsPage'
import WebhooksPage from './pages/WebhooksPage'

function PrivateRoute({ children }: { children: JSX.Element }) {
    const { isAuthenticated } = useSelector((state: RootState) => state.auth)
    return isAuthenticated ? children : <Navigate to="/login" />
}

export default function App() {
    return (
        <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/" element={
                <PrivateRoute>
                    <Layout />
                </PrivateRoute>
            }>
                <Route index element={<Navigate to="/reports" />} />
                <Route path="reports" element={<ReportsPage />} />
                <Route path="webhooks" element={<WebhooksPage />} />
            </Route>
        </Routes>
    )
}
