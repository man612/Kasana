import type { Server } from 'node:http';

const E2E_HTTP_CLOSE_TIMEOUT_MS = 5000;

/** Await the per-suite test listener; surface a leak rather than waiting forever. */
export function closeE2eServer(
  server: Pick<Server, 'close' | 'closeAllConnections'>,
  { timeoutMs = E2E_HTTP_CLOSE_TIMEOUT_MS }: { timeoutMs?: number } = {},
): Promise<void> {
  return new Promise((resolve, reject) => {
    const deadline = setTimeout(() => {
      const message = `E2E HTTP server did not close within ${timeoutMs} ms`;
      try {
        // Only the disposable suite server; call after close() stops new requests.
        server.closeAllConnections();
        reject(new Error(message));
      } catch (cause) {
        reject(new Error(message, { cause }));
      }
    }, timeoutMs);

    try {
      server.close((error) => {
        clearTimeout(deadline);
        if (error) reject(error);
        else resolve();
      });
    } catch (error) {
      clearTimeout(deadline);
      reject(error);
    }
  });
}
