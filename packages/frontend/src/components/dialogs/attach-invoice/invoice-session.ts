export type InvoiceWork = 'analyze' | 'rematch' | 'link';
type IsCurrent = () => boolean;

/** Receipt work is scoped to an input and an open generation, not to the mounted dialog. */
export function createInvoiceSession({
  isOpen,
  onBusyChange,
}: {
  isOpen: () => boolean;
  onBusyChange: (work: InvoiceWork | null) => void;
}) {
  let generation = 0;
  let busy: InvoiceWork | null = null;
  let disposed = false;
  const capture = (): IsCurrent => {
    const owner = generation;
    return () => !disposed && isOpen() && owner === generation;
  };
  const setBusy = (work: InvoiceWork | null) => {
    busy = work;
    onBusyChange(work);
  };
  const invalidate = () => {
    generation++;
    setBusy(null);
  };
  const dispose = () => {
    disposed = true;
    invalidate();
  };
  const begin = (work: InvoiceWork): IsCurrent | null => {
    if (disposed || !isOpen() || (busy && !(busy === 'analyze' && work === 'analyze'))) return null;
    generation++;
    setBusy(work);
    return capture();
  };
  const finish = (current: IsCurrent) => {
    if (current()) setBusy(null);
  };

  async function analyze<TFile, TResult>({
    start,
    prepare,
    prepared,
    match,
    success,
    failure,
    accepted,
  }: {
    start: () => void;
    prepare: () => Promise<TFile>;
    prepared: (file: TFile) => void;
    match: (file: TFile, current: IsCurrent) => Promise<TResult | undefined>;
    success: (result: TResult) => void;
    failure: () => void;
    accepted: () => Promise<unknown>;
  }) {
    const current = begin('analyze');
    if (!current) return;
    let matched = false;
    try {
      start();
      const file = await prepare();
      if (!current()) return;
      prepared(file);
      if (!current()) return;
      const result = await match(file, current);
      if (result === undefined) return;
      matched = true;
      if (current()) success(result);
    } catch {
      if (current()) failure();
    } finally {
      finish(current);
    }
    // A dispatched successful match consumes its trial even if its UI is obsolete.
    if (matched) await accepted();
  }

  async function rematch<TResult>({
    request,
    success,
  }: {
    request: (current: IsCurrent) => Promise<TResult | undefined>;
    success: (result: TResult) => void;
  }) {
    const current = begin('rematch');
    if (!current) return;
    try {
      const result = await request(current);
      if (current() && result !== undefined) success(result);
    } catch {
      // Request-level notification owns errors.
    } finally {
      finish(current);
    }
  }

  async function link<T>({
    intent,
    commit,
    success,
  }: {
    intent: T;
    commit: (intent: T) => Promise<unknown>;
    success: (current: IsCurrent, intent: T) => void;
  }) {
    const current = begin('link');
    if (!current) return;
    try {
      // An accepted write must finish with its captured payload, even after dismissal.
      await commit(intent);
      success(current, intent);
    } catch {
      // Request-level notification owns errors.
    } finally {
      finish(current);
    }
  }

  return { capture, invalidate, dispose, analyze, rematch, link };
}

/** Toast readback is independent of receipt visibility, but only its latest intent may open a detail. */
export function createInvoiceReadback() {
  let generation = 0;
  let disposed = false;
  const invalidate = () => {
    generation++;
  };
  const dispose = () => {
    disposed = true;
    invalidate();
  };
  async function load<T>({
    request,
    success,
    failure,
  }: {
    request: () => Promise<T>;
    success: (value: T) => void;
    failure: (error: unknown) => void;
  }) {
    if (disposed) return;
    const owner = ++generation;
    const current = () => !disposed && owner === generation;
    try {
      const value = await request();
      if (current()) success(value);
    } catch (error) {
      if (current()) failure(error);
    }
  }
  return { invalidate, dispose, load };
}

/** Gate at actual mutation dispatch as well as at the caller's await boundary. */
export async function runInvoiceRead<T>({
  current,
  request,
  failure,
}: {
  current: IsCurrent;
  request: () => Promise<T>;
  failure: (error: unknown) => void;
}): Promise<T | undefined> {
  if (!current()) return undefined;
  try {
    return await request();
  } catch (error) {
    if (current()) failure(error);
    throw error;
  }
}

/** A retiring child can report its accepted creation, but cannot close a newer intent. */
export function bindInvoiceCreation<TEvent>({
  current,
  isActive,
  completed,
  close,
}: {
  current: IsCurrent;
  isActive: () => boolean;
  completed: (event: TEvent, closeReceipt: boolean) => void;
  close: () => void;
}) {
  return {
    created: (event: TEvent) => completed(event, current() && isActive()),
    close: () => {
      if (isActive()) close();
    },
  };
}
