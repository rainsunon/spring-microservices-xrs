import { useState, useEffect } from 'react'
import { getWebhook, upsertWebhook, testWebhook } from '@/api/webhooks'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from '@/components/ui/card'

export default function WebhookConfig() {
    const [url, setUrl] = useState('')
    const [secret, setSecret] = useState('')
    const [enabled, setEnabled] = useState(false)
    const [loading, setLoading] = useState(false)
    const [testResult, setTestResult] = useState<any>(null)

    useEffect(() => {
        loadConfig()
    }, [])

    const loadConfig = async () => {
        try {
            setLoading(true)
            const config = await getWebhook()
            setUrl(config.url)
            setSecret(config.secret) // often masked
            setEnabled(config.enabled)
        } catch (e) {
            // ignore 404 if not configured
        } finally {
            setLoading(false)
        }
    }

    const handleSave = async (e: React.FormEvent) => {
        e.preventDefault()
        setLoading(true)
        try {
            await upsertWebhook({ url, secret, enabled })
            alert('Saved!')
        } catch (e) {
            alert('Error saving')
        } finally {
            setLoading(false)
        }
    }

    const handleTest = async () => {
        try {
            const res = await testWebhook()
            setTestResult(res)
        } catch (e) {
            alert('Test failed')
        }
    }

    return (
        <div className="space-y-6">
            <Card>
                <CardHeader>
                    <CardTitle>Webhook Configuration</CardTitle>
                    <CardDescription>Configure where to receive job completion events.</CardDescription>
                </CardHeader>
                <CardContent>
                    <form onSubmit={handleSave} className="space-y-4">
                        <div>
                            <Label>Callback URL</Label>
                            <Input value={url} onChange={e => setUrl(e.target.value)} required />
                        </div>
                        <div>
                            <Label>Secret</Label>
                            <Input type="password" value={secret} onChange={e => setSecret(e.target.value)} required />
                        </div>
                        <div className="flex items-center space-x-2">
                            <input
                                type="checkbox"
                                checked={enabled}
                                onChange={e => setEnabled(e.target.checked)}
                                className="h-4 w-4 rounded border-gray-300"
                            />
                            <Label>Enabled</Label>
                        </div>
                        <div className="flex space-x-4">
                            <Button type="submit" disabled={loading}>Save Configuration</Button>
                            <Button type="button" variant="secondary" onClick={handleTest}>Test Webhook</Button>
                        </div>
                    </form>
                </CardContent>
            </Card>

            {testResult && (
                <Card>
                    <CardHeader>
                        <CardTitle>Test Result</CardTitle>
                    </CardHeader>
                    <CardContent>
                        <pre className="bg-gray-100 p-4 rounded text-sm overflow-auto">
                            {JSON.stringify(testResult, null, 2)}
                        </pre>
                    </CardContent>
                </Card>
            )}
        </div>
    )
}
