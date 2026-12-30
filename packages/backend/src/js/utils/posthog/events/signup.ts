import { trackEvent } from '../client';

type SignupMethod = 'email' | 'google' | 'github' | 'apple' | 'passkey';

/**
 * Track user signup event.
 */
export function trackSignup({
  userId,
  method,
  sessionId,
}: {
  userId: string | number;
  method: SignupMethod;
  sessionId?: string | null;
}): void {
  trackEvent({
    userId,
    event: 'user_signed_up',
    properties: {
      signup_method: method,
    },
    sessionId,
  });
}
