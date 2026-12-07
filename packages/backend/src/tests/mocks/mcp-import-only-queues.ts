import { jest } from '@jest/globals';

// These suites inspect MCP metadata or list tools; they never execute a tool.
// Leave the real registry, tool handlers and SDK intact, but don't let importing
// them start background Redis consumers. Unexpected queue work must fail.
jest.mock('bullmq', () => {
  const { EventEmitter } = jest.requireActual<typeof import('node:events')>('node:events');
  class ImportOnlyQueue extends EventEmitter {
    add(): never {
      throw new Error('An MCP metadata-only test attempted to enqueue background work');
    }
  }

  return {
    ...jest.requireActual<typeof import('bullmq')>('bullmq'),
    Queue: ImportOnlyQueue,
    Worker: EventEmitter,
  };
});
