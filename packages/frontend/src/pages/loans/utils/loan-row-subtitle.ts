import type { LoanApi } from '@/api/loans';

export function formatLoanRowSubtitle({
  loan,
  translate,
}: {
  loan: Pick<LoanApi, 'currencyCode' | 'loanDetails'>;
  translate: (key: string) => string;
}): string {
  const typeLabel = translate(`loans.types.${loan.loanDetails.loanType}`);
  return `${typeLabel} · ${loan.loanDetails.lenderName || loan.currencyCode}`;
}
