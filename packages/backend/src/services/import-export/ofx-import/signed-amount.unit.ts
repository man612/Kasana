import { parseOfx } from './parse-ofx';
import { OfxParseError } from './types';

function statement({ amounts, balance = '0' }: { amounts: string[]; balance?: string }): Buffer {
  const rows = amounts
    .map(
      (amount, index) =>
        `<STMTTRN><TRNTYPE>OTHER<DTPOSTED>20260801<TRNAMT>${amount}<FITID>t${index}<NAME>Example</STMTTRN>`,
    )
    .join('');
  const body = `<OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>USD<BANKACCTFROM><BANKID>1<ACCTID>1234<ACCTTYPE>CHECKING</BANKACCTFROM><BANKTRANLIST>${rows}</BANKTRANLIST><LEDGERBAL><BALAMT>${balance}<DTASOF>20260801</LEDGERBAL></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>`;
  return Buffer.from(
    `OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\nENCODING:USASCII\nCHARSET:1252\nCOMPRESSION:NONE\n\n${body}`,
    'latin1',
  );
}

describe('OFX signed amounts at the import entry', () => {
  it('accepts the already validated leading plus without losing decimal precision', () => {
    const result = parseOfx({
      bytes: statement({ amounts: ['+2150.00', '-42.50', '+0.123456'], balance: '+2107.50' }),
    });
    expect(result.transactions.map((row) => row.amount)).toEqual(['2150', '-42.5', '0.123456']);
    expect(result.accounts[0]?.ledgerBalance).toBe('2107.5');
  });

  it.each(['1,000', '-42,50', '1,234,567', '1.234,56', '++42', '+-42', '--42'])(
    'retains invalid-amount rejection for %s',
    (value) => {
      expect.assertions(1);
      try {
        parseOfx({ bytes: statement({ amounts: ['1', value] }) });
      } catch (error) {
        expect(error).toEqual(
          expect.objectContaining<Partial<OfxParseError>>({
            code: 'invalid-amount',
            key: 'ofxImport.errors.invalidAmount',
            params: { value },
          }),
        );
      }
    },
  );
});
