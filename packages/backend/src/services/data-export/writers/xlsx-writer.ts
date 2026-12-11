import ExcelJS from 'exceljs';
import { PassThrough } from 'node:stream';
import { finished } from 'node:stream/promises';

import { columnsFor } from '../registry';
import { totalRowCount } from '../transformers/utils';
import type { BuiltFile, ExportTable } from '../types';
import { rowToValues } from './row-encoder';
import type { ExportWriter, ExportWriterInput } from './types';

const XLSX_MAX_SHEET_NAME = 31;

async function writeXlsx({ tables, signal }: { tables: ExportTable[]; signal?: AbortSignal }): Promise<BuiltFile> {
  signal?.throwIfAborted();
  const chunks: Buffer[] = [];
  const stream = new PassThrough();
  stream.on('data', (chunk: Buffer) => chunks.push(chunk));
  const streamDone = finished(stream, { cleanup: true });
  // Observe early close while row production is still awaiting the ZIP input.
  void streamDone.catch(() => undefined);

  // The streaming writer serializes each row on commit() and drops it, instead
  // of holding a cell object per value (~4 KB/row) plus the whole sheet XML
  // until writeBuffer(). Timestamps are pinned to the epoch so the same input
  // produces the same bytes; SHA-256 round-trip tests assert that.
  const workbook = new ExcelJS.stream.xlsx.WorkbookWriter({ stream, useStyles: true });
  workbook.created = new Date(0);
  workbook.modified = new Date(0);

  const cancel = () => workbook.abortWriting(signal?.reason);
  signal?.addEventListener('abort', cancel, { once: true });
  try {
    const sheetNames = new Set<string>();
    for (const table of tables) {
      const columns = columnsFor({ name: table.name });
      const baseName = table.name.length > XLSX_MAX_SHEET_NAME ? table.name.slice(0, XLSX_MAX_SHEET_NAME) : table.name;
      let sheetName = baseName;
      let suffix = 2;
      while (sheetNames.has(sheetName)) {
        const sliceLen = Math.max(0, XLSX_MAX_SHEET_NAME - String(suffix).length - 1);
        sheetName = `${baseName.slice(0, sliceLen)}_${suffix}`;
        suffix += 1;
      }
      sheetNames.add(sheetName);
      const sheet = workbook.addWorksheet(sheetName);

      const header = sheet.addRow(columns.map((c) => c.header));
      header.font = { bold: true };
      header.commit();
      await workbook.waitForWorksheetDrain(sheet, signal);

      // Money columns get `0.00` so Excel renders two decimals while keeping
      // the cell numeric (sortable, sumable). Per-column to avoid mixed-type
      // bracket-formatting bugs in older Excel.
      columns.forEach((col, index) => {
        if (col.kind === 'money') sheet.getColumn(index + 1).numFmt = '0.00';
      });

      for (const row of table.rows as unknown as Record<string, unknown>[]) {
        sheet.addRow(rowToValues({ columns, row })).commit();
        await workbook.waitForWorksheetDrain(sheet, signal);
      }
      sheet.commit();
    }

    await Promise.all([workbook.commit(), streamDone]);
    signal?.throwIfAborted();

    return {
      filename: 'data-export.xlsx',
      buffer: Buffer.concat(chunks),
      rowCount: totalRowCount({ tables }),
    };
  } catch (error) {
    workbook.abortWriting(error);
    chunks.length = 0;
    signal?.throwIfAborted();
    throw error;
  } finally {
    signal?.removeEventListener('abort', cancel);
  }
}

export const xlsxWriter: ExportWriter = {
  async write({ tables, xlsxSignal }: ExportWriterInput) {
    return [await writeXlsx({ tables, signal: xlsxSignal })];
  },
};
