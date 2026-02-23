import { Link, Outlet, useNavigate } from 'react-router-dom'
import { useDispatch } from 'react-redux'
import { logout } from '@/features/auth/authSlice'
import { Button } from '@/components/ui/button'

export default function Layout() {
    const dispatch = useDispatch()
    const navigate = useNavigate()

    const handleLogout = () => {
        dispatch(logout())
        navigate('/login')
    }

    return (
        <div className="flex h-screen flex-col">
            <header className="flex h-16 items-center justify-between border-b px-6">
                <div className="flex items-center gap-6">
                    <Link to="/" className="text-xl font-bold">
                        Reporting Portal
                    </Link>
                    <nav className="flex items-center gap-4 text-sm font-medium">
                        <Link to="/reports" className="hover:underline">
                            Reports
                        </Link>
                        <Link to="/webhooks" className="hover:underline">
                            Webhooks
                        </Link>
                    </nav>
                </div>
                <Button variant="outline" onClick={handleLogout}>
                    Logout
                </Button>
            </header>
            <main className="flex-1 overflow-auto bg-gray-50 p-6">
                <Outlet />
            </main>
        </div>
    )
}
