import { useState } from 'react';
import { Card, CardContent, Typography, TextField, Button, Box } from '@mui/material';
import { z } from 'zod';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { toast } from 'sonner';

import { register as apiRegister } from '@/api/stepupApi';
import { toErrorMessage } from '@/ui/lib/errors';

const schema = z.object({
  username: z.string().min(3).max(100),
  password: z.string().min(8).max(100)
});
type Form = z.infer<typeof schema>;

export function RegisterPage() {
  const [loading, setLoading] = useState(false);
  const { register, handleSubmit, formState: { errors } } = useForm<Form>({
    resolver: zodResolver(schema),
    defaultValues: { username: '', password: '' }
  });

  return (
    <Card sx={{ maxWidth: 520 }}>
      <CardContent>
        <Typography variant="h6" sx={{ fontWeight: 800 }}>
          Register
        </Typography>

        <Box
          component="form"
          onSubmit={handleSubmit(async (v) => {
            setLoading(true);
            try {
              await apiRegister(v);
              toast.success('User registered. Now login.');
            } catch (e) {
              toast.error(toErrorMessage(e));
            } finally {
              setLoading(false);
            }
          })}
          sx={{ display: 'grid', gap: 2, mt: 2 }}
        >
          <TextField
            label="Username"
            {...register('username')}
            error={Boolean(errors.username)}
            helperText={errors.username?.message}
            inputProps={{ 'data-testid': 'register-username' }}
          />
          <TextField
            label="Password"
            type="password"
            {...register('password')}
            error={Boolean(errors.password)}
            helperText={errors.password?.message}
            inputProps={{ 'data-testid': 'register-password' }}
          />

          <Button type="submit" variant="contained" disabled={loading} data-testid="register-submit">
            {loading ? 'Registering…' : 'Register'}
          </Button>
        </Box>
      </CardContent>
    </Card>
  );
}
