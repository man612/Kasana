import * as ExcelJS from 'exceljs';
import { PassThrough } from 'node:stream';

describe('the backend Jest workbook runtime', () => {
  it('loads the real zip/reader packages and round-trips a bounded streamed sheet', async () => {
    const target = new PassThrough();
    const chunks: Buffer[] = [];
    target.on('data', (chunk: Buffer) => chunks.push(chunk));
    const writer = new ExcelJS.stream.xlsx.WorkbookWriter({ stream: target });
    const sheet = writer.addWorksheet('IDR');
    sheet.addRow(['nominal', 125000.5]).commit();
    sheet.commit();
    await writer.commit();

    const reader = new ExcelJS.Workbook();
    const bytes = Buffer.concat(chunks);
    // ExcelJS's Buffer type does not use Node's generic Buffer declaration.
    await reader.xlsx.load(bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer);
    expect(reader.getWorksheet('IDR')?.getCell('A1').value).toBe('nominal');
    expect(reader.getWorksheet('IDR')?.getCell('B1').value).toBe(125000.5);
  });
});
