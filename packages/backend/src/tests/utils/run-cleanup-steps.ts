interface CleanupStep {
  name: string;
  run: () => unknown;
}

export async function runCleanupSteps(steps: readonly CleanupStep[]): Promise<void> {
  const failures: Error[] = [];

  for (const { name, run } of steps) {
    try {
      await run();
    } catch (cause) {
      failures.push(new Error(`Cleanup step failed: ${name}`, { cause }));
    }
  }

  if (failures.length > 0) {
    throw new AggregateError(failures, `E2E cleanup failed: ${failures.map((failure) => failure.message).join('; ')}`);
  }
}
