/** Change the caller's query sorting before scrolling its currently mounted table. */
export const createOptimizationSortHandler = <Sorting>({
  setSorting,
  tableRef,
}: {
  setSorting: (value: Sorting) => void;
  tableRef: { readonly value: { scrollToTop: () => void } | null };
}) => {
  return (value: Sorting) => {
    setSorting(value);
    tableRef.value?.scrollToTop();
  };
};
