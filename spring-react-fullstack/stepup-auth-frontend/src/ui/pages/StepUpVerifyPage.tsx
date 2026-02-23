import { useMemo, useState } from 'react';
import { useParams, useNavigate, Link as RouterLink } from 'react-router-dom';
import { Card, CardContent, Typography, TextField, Button, Box, Alert, Link } from '@mui/material';
import { z } from 'zod';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { toast } from 'sonner';

import { verifyOtp } from '@/api/stepupApi';
import { toErrorMessage } from '@/ui/lib/errors';

const schema = z.object({
  otp: z.string().min(1, 'OTP is required').regex(/^\d{6}$/, 'OTP must be 6 digits')
});
type Form = z.infer<typeof schema>;

export function StepUpVerifyPage() {
  const { challengeId } = useParams();
  const nav = useNavigate();
  const [loading, setLoading] = useState(false);

  const defaults = useMemo<Form>(() => ({ otp: '' }), []);

  const { register, handleSubmit, formState: { errors } } = useForm<Form>({
    resolver: zodResolver(schema),
    defaultValues: defaults
  });

  if (!challengeId) {
    return (
      <Alert severity="error">
        Missing challengeId. Go back to <Link component={RouterLink} to="/authorize">Authorize</Link>.
      </Alert>
    );
  }

  return (
    <Card sx={{ maxWidth: 560 }}>
      <CardContent>
        <Typography variant="h6" sx={{ fontWeight: 800 }}>
          Verify OTP
        </Typography>

        <Typography color="text.secondary" sx={{ mt: 1 }}>
          Challenge id:
          <Typography component="span" sx={{ fontFamily: 'monospace', ml: 1 }}>
            {challengeId}
          </Typography>
        </Typography>

        <Box
          component="form"
          onSubmit={handleSubmit(async (v) => {
            setLoading(true);
            try {
              const r = await verifyOtp(challengeId, { otp: v.otp });
              toast.success(`Verified: ${r.status}`);
              nav('/authorize');
            } catch (e) {
              toast.error(toErrorMessage(e));
            } finally {
              setLoading(false);
            }
          })}
          sx={{ display: 'grid', gap: 2, mt: 2 }}
        >
          <TextField
            label="OTP (6 digits)"
            {...register('otp')}
            error={Boolean(errors.otp)}
            helperText={errors.otp?.message}
            inputProps={{ 'data-testid': 'verify-otp' }}
          />

          <Button type="submit" variant="contained" disabled={loading} data-testid="verify-submit">
            {loading ? 'Verifying…' : 'Verify'}
          </Button>

          <Button component={RouterLink} to="/authorize" variant="text">
            Back to authorize
          </Button>
        </Box>
      </CardContent>
    </Card>
  );
}
