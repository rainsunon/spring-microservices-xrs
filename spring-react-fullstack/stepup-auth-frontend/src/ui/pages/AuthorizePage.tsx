import { useMemo, useState } from 'react';
import { Card, CardContent, Typography, TextField, Button, Box, Chip, Divider } from '@mui/material';
import { z } from 'zod';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { toast } from 'sonner';
import { Link } from 'react-router-dom';

import { authorize as apiAuthorize } from '@/api/stepupApi';
import { toErrorMessage } from '@/ui/lib/errors';
import type { AuthorizeTransactionResponse } from '@/api/types';

const schema = z.object({
  actionType: z.string().min(1),
  amount: z.string().regex(/^\d+(\.\d{1,2})?$/, 'Use decimal number, e.g. 10.00'),
  deviceId: z.string().min(3),
  country: z.string().length(2)
});

type Form = z.infer<typeof schema>;

export function AuthorizePage() {
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<AuthorizeTransactionResponse | null>(null);

  const defaults = useMemo<Form>(() => ({
    actionType: 'TRANSFER',
    amount: '10.00',
    deviceId: 'device-abc-1',
    country: 'PL'
  }), []);

  const { register, handleSubmit, formState: { errors } } = useForm<Form>({
    resolver: zodResolver(schema),
    defaultValues: defaults
  });

  return (
    <Box sx={{ display: 'grid', gap: 2 }}>
      <Card sx={{ maxWidth: 760 }}>
        <CardContent>
          <Typography variant="h6" sx={{ fontWeight: 800 }}>
            Authorize action
          </Typography>
          <Typography color="text.secondary" sx={{ mt: 1 }}>
            Sends a request to backend risk engine. Risky actions require OTP step-up.
          </Typography>

          <Box
            component="form"
            onSubmit={handleSubmit(async (v) => {
              setLoading(true);
              setResult(null);
              try {
                const r = await apiAuthorize(v.deviceId, v.country.toUpperCase(), {
                  actionType: v.actionType,
                  amount: v.amount
                });
                setResult(r);
                toast.success(`Decision: ${r.decision}`);
              } catch (e) {
                toast.error(toErrorMessage(e));
              } finally {
                setLoading(false);
              }
            })}
            sx={{ display: 'grid', gap: 2, mt: 2 }}
          >
            <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 2 }}>
              <TextField
                label="Action type"
                {...register('actionType')}
                error={Boolean(errors.actionType)}
                helperText={errors.actionType?.message}
                inputProps={{ 'data-testid': 'auth-actionType' }}
              />
              <TextField
                label="Amount"
                {...register('amount')}
                error={Boolean(errors.amount)}
                helperText={errors.amount?.message}
                inputProps={{ 'data-testid': 'auth-amount' }}
              />
              <TextField
                label="Device id (X-Device-Id)"
                {...register('deviceId')}
                error={Boolean(errors.deviceId)}
                helperText={errors.deviceId?.message}
                inputProps={{ 'data-testid': 'auth-deviceId' }}
              />
              <TextField
                label="Country (X-Country, ISO-2)"
                {...register('country')}
                error={Boolean(errors.country)}
                helperText={errors.country?.message}
                inputProps={{ 'data-testid': 'auth-country' }}
              />
            </Box>

            <Button type="submit" variant="contained" disabled={loading} data-testid="auth-submit">
              {loading ? 'Authorizing…' : 'Authorize'}
            </Button>
          </Box>
        </CardContent>
      </Card>

      {result && (
        <Card sx={{ maxWidth: 760 }}>
          <CardContent>
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              Result
            </Typography>

            <Box sx={{ display: 'flex', gap: 1, mt: 1, flexWrap: 'wrap' }}>
              <Chip label={`Decision: ${result.decision}`} color={result.decision === 'APPROVED' ? 'success' : 'warning'} />
              <Chip label={`Risk: ${result.riskLevel} (${result.riskScore})`} />
              <Chip label={`DecisionId: ${result.decisionId.slice(0, 8)}…`} variant="outlined" />
            </Box>

            <Divider sx={{ my: 2 }} />

            {result.decision === 'STEP_UP_REQUIRED' && result.challengeId ? (
              <Box sx={{ display: 'grid', gap: 1 }}>
                <Typography>
                  Step-up required. Challenge:
                  <Typography component="span" sx={{ fontFamily: 'monospace', ml: 1 }}>
                    {result.challengeId}
                  </Typography>
                </Typography>

                {result.otpPreview ? (
                  <Typography color="text.secondary">
                    Dev OTP preview: <b>{result.otpPreview}</b>
                  </Typography>
                ) : (
                  <Typography color="text.secondary">
                    OTP preview is disabled (use real OTP delivery).
                  </Typography>
                )}

                <Button component={Link} to={`/stepup/${result.challengeId}/verify`} variant="outlined" data-testid="go-verify">
                  Go to OTP verification
                </Button>
              </Box>
            ) : (
              <Typography color="text.secondary">
                Approved (no step-up required).
              </Typography>
            )}
          </CardContent>
        </Card>
      )}
    </Box>
  );
}
