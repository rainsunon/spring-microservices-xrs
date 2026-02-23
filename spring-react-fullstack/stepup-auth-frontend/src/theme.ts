import { createTheme } from '@mui/material/styles';

export const theme = createTheme({
  palette: { mode: 'light', background: { default: '#f6f7fb' } },
  shape: { borderRadius: 10 },
  typography: { fontFamily: ['Inter', 'system-ui', 'Segoe UI', 'Roboto', 'Arial', 'sans-serif'].join(',') }
});
