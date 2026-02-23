import { useState } from 'react'
import { v4 as uuidv4 } from 'uuid'
import { useAppDispatch } from '@/hooks'
import { addReport } from './reportsSlice'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

export function ReportForm() {
    const dispatch = useAppDispatch()
    const [type, setType] = useState('transactions')
    const [from, setFrom] = useState('')
    const [to, setTo] = useState('')
    const [lotIds, setLotIds] = useState('')
    const [paymentStatus, setPaymentStatus] = useState('')

    const handleSubmit = (e: React.FormEvent) => {
        e.preventDefault()

        // Construct ISO strings
        const fromIso = new Date(from).toISOString()
        const toIso = new Date(to).toISOString()

        // Parse filters
        const filters: any = {}
        if (lotIds.trim()) {
            filters.lotIds = lotIds.split(',').map(s => s.trim())
        }
        if (paymentStatus.trim()) {
            filters.paymentStatus = paymentStatus.split(',').map(s => s.trim())
        }

        // Generate a new idempotency key for this request
        const idempotencyKey = uuidv4()

        dispatch(addReport({
            data: {
                reportType: type,
                from: fromIso,
                to: toIso,
                format: 'CSV',
                compression: 'GZIP',
                filters: Object.keys(filters).length ? filters : undefined
            },
            idempotencyKey
        })).then(() => {
            // Reset or notify
        })
    }

    return (
        <form onSubmit={handleSubmit} className="space-y-4">
            <div>
                <Label>Report Type</Label>
                <Input value={type} onChange={e => setType(e.target.value)} placeholder="transactions" required />
            </div>
            <div className="grid grid-cols-2 gap-4">
                <div>
                    <Label>From</Label>
                    <Input type="datetime-local" value={from} onChange={e => setFrom(e.target.value)} required />
                </div>
                <div>
                    <Label>To</Label>
                    <Input type="datetime-local" value={to} onChange={e => setTo(e.target.value)} required />
                </div>
            </div>
            <div>
                <Label>Lot IDs (comma separated)</Label>
                <Input value={lotIds} onChange={e => setLotIds(e.target.value)} placeholder="lot1, lot2" />
            </div>
            <div>
                <Label>Payment Status (comma separated)</Label>
                <Input value={paymentStatus} onChange={e => setPaymentStatus(e.target.value)} placeholder="PAID, PENDING" />
            </div>
            <Button type="submit" className="w-full">Create Report Job</Button>
        </form>
    )
}
