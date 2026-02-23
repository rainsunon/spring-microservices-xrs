import { useState } from 'react'
import { useDispatch } from 'react-redux'
import { useNavigate } from 'react-router-dom'
import { login } from '@/features/auth/authSlice'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Label } from '@/components/ui/label'

export default function LoginPage() {
    const [token, setToken] = useState('')
    const [tenantId, setTenantId] = useState('')
    const dispatch = useDispatch()
    const navigate = useNavigate()

    const handleLogin = (e: React.FormEvent) => {
        e.preventDefault()
        if (token && tenantId) {
            dispatch(login({ token, tenantId }))
            navigate('/reports')
        }
    }

    return (
        <div className="flex h-screen items-center justify-center bg-gray-100">
            <Card className="w-[400px]">
                <CardHeader>
                    <CardTitle>Login / Configure</CardTitle>
                </CardHeader>
                <CardContent>
                    <form onSubmit={handleLogin} className="space-y-4">
                        <div className="space-y-2">
                            <Label htmlFor="tenantId">Tenant ID</Label>
                            <Input
                                id="tenantId"
                                placeholder="e.g. tenant-123"
                                value={tenantId}
                                onChange={(e) => setTenantId(e.target.value)}
                                required
                            />
                        </div>
                        <div className="space-y-2">
                            <Label htmlFor="token">JWT Token</Label>
                            <Input
                                id="token"
                                type="password"
                                placeholder="eyJh..."
                                value={token}
                                onChange={(e) => setToken(e.target.value)}
                                required
                            />
                        </div>
                        <Button type="submit" className="w-full">
                            Enter
                        </Button>
                    </form>
                </CardContent>
            </Card>
        </div>
    )
}
