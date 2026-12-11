export type AttachmentPreviewState = {
  blobUrl: string | null;
  isLoading: boolean;
  isError: boolean;
};

type BlobUrls = {
  createObjectURL: (blob: Blob) => string;
  revokeObjectURL: (url: string) => void;
};

export const createAttachmentPreviewLifecycle = (
  publish: (state: AttachmentPreviewState) => void,
  urls: BlobUrls = URL,
) => {
  let generation = 0;
  let blobUrl: string | null = null;
  let disposed = false;

  // Invalidate before revoking: a late response must never allocate its own URL.
  const invalidate = () => {
    generation += 1;
    const previous = blobUrl;
    blobUrl = null;
    if (previous !== null) urls.revokeObjectURL(previous);
  };

  const clear = () => {
    invalidate();
    publish({ blobUrl: null, isLoading: false, isError: false });
  };

  const load = async (read: () => Promise<Blob>) => {
    if (disposed) return;
    invalidate();
    const request = generation;
    publish({ blobUrl: null, isLoading: true, isError: false });
    try {
      const blob = await read();
      if (request !== generation) return;
      blobUrl = urls.createObjectURL(blob);
      publish({ blobUrl, isLoading: false, isError: false });
    } catch {
      if (request === generation) publish({ blobUrl: null, isLoading: false, isError: true });
    }
  };

  const dispose = () => {
    disposed = true;
    clear();
  };

  return { clear, load, dispose };
};

// Controlled previews have no DialogTrigger. Only remember their keyboard invoker.
export const createAttachmentPreviewFocus = () => {
  let opener: HTMLElement | null = null;

  const remember = (event: MouseEvent) => {
    opener = event.detail === 0 && event.currentTarget instanceof HTMLElement ? event.currentTarget : null;
  };

  const restore = (event: Event, parentOpen = true) => {
    const target = opener;
    opener = null;
    if (!parentOpen || !target?.isConnected || target.closest('[inert]') || target.matches(':disabled')) return;
    event.preventDefault();
    target.focus({ preventScroll: true });
  };

  return { remember, restore };
};
