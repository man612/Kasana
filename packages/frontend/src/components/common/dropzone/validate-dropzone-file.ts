export const validateDropzoneFile = ({
  file,
  maxSize,
  runValidator,
  oversizedMessage,
}: {
  file: Pick<File, 'size'>;
  maxSize?: number;
  runValidator: () => string | null | undefined;
  oversizedMessage: (maxSize: number) => string;
}): string | null => {
  if (maxSize !== undefined && file.size > maxSize) return oversizedMessage(maxSize);
  const result = runValidator();
  return typeof result === 'string' && result.length > 0 ? result : null;
};
