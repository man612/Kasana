export const sanitizeColumnOrder = <Id extends string>({
  storedOrder,
  defaults,
  isKnownColumnId,
}: {
  storedOrder: readonly string[];
  defaults: readonly Id[];
  isKnownColumnId: (id: string) => id is Id;
}): Id[] => {
  const known = storedOrder.filter(isKnownColumnId);
  return [...known, ...defaults.filter((id) => !known.includes(id))];
};

/** Null means no change; a caller must not persist a rejected edit. */
export const toggleColumnVisibility = <Id extends string>({
  id,
  visible,
  isKnownColumnId,
}: {
  id: string;
  visible: readonly Id[];
  isKnownColumnId: (id: string) => id is Id;
}): Id[] | null => {
  if (!isKnownColumnId(id)) return null;
  if (!visible.includes(id)) return [...visible, id];
  if (visible.length === 1) return null;
  return visible.filter((columnId) => columnId !== id);
};
