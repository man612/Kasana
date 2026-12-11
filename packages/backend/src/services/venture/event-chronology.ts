interface VentureEventChronology {
  eventDate: string;
  createdAt: Date;
}

/** Ascending event date, then creation time. Equal keys retain the input order. */
export function compareVentureEventChronology(a: VentureEventChronology, b: VentureEventChronology): number {
  const dateCmp = a.eventDate.localeCompare(b.eventDate);
  if (dateCmp !== 0) return dateCmp;
  return new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime();
}
