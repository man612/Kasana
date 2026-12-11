type AttachmentUploadTarget = Readonly<{
  transactionId?: string;
  mirrorTransactionId?: string;
}>;

export type PersistedAttachmentUpload = Readonly<{
  transactionId: string;
  mirrorTransactionId?: string;
  file: File;
}>;

type UploadFile = { transactionId: string; file: File };

/** A started file keeps its primary and mirror even if the editor moves on. */
export const uploadAttachmentAndShow = async <T>({
  variables: { transactionId, mirrorTransactionId, file },
  upload,
  onPrimaryCreated,
}: {
  variables: PersistedAttachmentUpload;
  upload: (variables: UploadFile) => Promise<T>;
  onPrimaryCreated: (transactionId: string, created: T) => void;
}): Promise<T> => {
  const created = await upload({ transactionId, file });
  onPrimaryCreated(transactionId, created);
  if (mirrorTransactionId) {
    await upload({ transactionId: mirrorTransactionId, file });
  }
  return created;
};

/** Only start another file while the initiating editor still owns the batch. */
export const runAttachmentUploadBatch = async ({
  files,
  target: { transactionId, mirrorTransactionId },
  prepare,
  isCurrent,
  maxFileBytes,
  onTooLarge,
  appendPending,
  upload,
  finishRow,
}: {
  files: File[];
  target: AttachmentUploadTarget;
  prepare: (args: { files: File[] }) => Promise<File[]>;
  isCurrent: () => boolean;
  maxFileBytes: number;
  onTooLarge: (file: File) => void;
  appendPending: (file: File) => void;
  upload: (variables: PersistedAttachmentUpload) => Promise<unknown>;
  finishRow: () => void;
}) => {
  // A failed compression still uploads the originals.
  const prepared = await prepare({ files }).catch(() => files);

  for (const file of prepared) {
    if (!isCurrent()) break;

    if (file.size > maxFileBytes) {
      onTooLarge(file);
      finishRow();
    } else if (!transactionId) {
      appendPending(file);
      finishRow();
    } else {
      try {
        await upload({ transactionId, mirrorTransactionId, file });
      } catch {
        // The mutation already surfaced the server message.
        finishRow();
      }
    }
  }
};
