import { useEffect } from 'react'
import { useAppDispatch } from '@/hooks'
import { fetchReports } from '@/features/reports/reportsSlice'
import { ReportForm } from '@/features/reports/ReportForm'
import { ReportList } from '@/features/reports/ReportList'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'

export default function ReportsPage() {
    const dispatch = useAppDispatch()

    useEffect(() => {
        dispatch(fetchReports())
    }, [dispatch])

    return (
        <div className="space-y-6">
            <div className="grid gap-6 md:grid-cols-3">
                <div className="md:col-span-1">
                    <Card>
                        <CardHeader>
                            <CardTitle>Create New Report</CardTitle>
                        </CardHeader>
                        <CardContent>
                            <ReportForm />
                        </CardContent>
                    </Card>
                </div>
                <div className="md:col-span-2">
                    <Card>
                        <CardHeader>
                            <CardTitle>Job History</CardTitle>
                        </CardHeader>
                        <CardContent>
                            <ReportList />
                        </CardContent>
                    </Card>
                </div>
            </div>
        </div>
    )
}
