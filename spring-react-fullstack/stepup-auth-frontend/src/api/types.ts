export type ErrorResponse = {
  timestamp: string | number;
  status: number;
  error: string;
  message: string;
  path: string;
};

export type RegisterRequest = { username: string; password: string };
export type LoginRequest = { username: string; password: string };
export type LoginResponse = { userId: string; token: string };

export type AuthorizeTransactionRequest = { actionType: string; amount: string };

export type AuthorizeTransactionResponse = {
  decision: 'APPROVED' | 'STEP_UP_REQUIRED';
  decisionId: string;
  riskScore: number;
  riskLevel: string;
  challengeId?: string | null;
  otpPreview?: string | null;
};

export type StepUpVerifyRequest = { otp: string };
export type StepUpVerifyResponse = { status: string; decisionId: string };
