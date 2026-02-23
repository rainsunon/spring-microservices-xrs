import WebhookConfig from '@/features/webhooks/WebhookConfig'

export default function WebhooksPage() {
    return (
        <div className="max-w-2xl mx-auto space-y-6">
            <h1 className="text-3xl font-bold">Webhooks</h1>
            <p className="text-gray-500">
                Manage your webhook configuration to receive real-time updates about report generation.
            </p>
            <WebhookConfig />
        </div>
    )
}
