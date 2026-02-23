import { Card, CardContent, Typography, Box } from '@mui/material';

export function DashboardPage() {
  return (
    <Box sx={{ display: 'grid', gap: 2 }}>
      <Card>
        <CardContent>
          <Typography variant="h5" sx={{ fontWeight: 800 }}>
            Welcome
          </Typography>
          <Typography color="text.secondary" sx={{ mt: 1 }}>
            This UI demonstrates risk-based step-up authentication (OTP) with a banking-like layout.
          </Typography>
        </CardContent>
      </Card>

      <Card>
        <CardContent>
          <Typography variant="h6" sx={{ fontWeight: 700 }}>
            Typical flow
          </Typography>
          <Typography color="text.secondary" sx={{ mt: 1 }}>
            Register → Login → Authorize. For risky actions, verify OTP (step-up).
          </Typography>
        </CardContent>
      </Card>
    </Box>
  );
}
