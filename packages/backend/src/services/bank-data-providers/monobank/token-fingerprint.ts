import crypto from 'crypto';

/** Domain-separated identity; never use this as an API credential or log its input. */
export function monobankTokenFingerprint(apiToken: string, purpose: 'client-info-cache' | 'sync-job'): string {
  const secret = process.env.APPLICATION_JWT_SECRET;
  if (!secret) throw new Error('APPLICATION_JWT_SECRET is required for Monobank token fingerprints');

  return crypto.createHmac('sha256', secret).update(`lajur:monobank:${purpose}:v1\0`).update(apiToken).digest('hex');
}
