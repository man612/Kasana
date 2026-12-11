import type { CustomRequest, CustomResponse } from '@common/types';
import { exportDataController } from '@controllers/data-export/export-data.controller';
import { afterEach, describe, expect, it, jest } from '@jest/globals';
import AdmZip from 'adm-zip';
import ExcelJS from 'exceljs';
import express from 'express';
import { createHash } from 'node:crypto';
import { once } from 'node:events';
import { request } from 'node:http';
import { type AddressInfo, createConnection } from 'node:net';
import type { PassThrough } from 'node:stream';

import * as tableBuilder from './build-export-tables.service';
import type { ExportTable } from './types';

const payload = JSON.stringify({ format: 'xlsx', groups: ['transactions'] });

function materializedAccounts(count: number): ExportTable[] {
  return [
    {
      name: 'accounts',
      rows: Array.from({ length: count }, (_, i) => ({
        name: `fixture-${i}`,
        type: 'cash',
        currency: 'IDR',
        initialBalance: i + 0.25,
        currentBalance: i + 0.5,
        group: '',
        excludedFromStats: false,
        status: 'active',
        bankProvider: '',
      })),
    },
  ];
}

function deferred() {
  let resolve!: () => void;
  const promise = new Promise<void>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

async function fixtureServer() {
  const app = express();
  const closed = deferred();
  const handled = deferred();
  let response: CustomResponse | undefined;
  let handlerError: unknown;
  let endCalls: (() => number) | undefined;
  let jsonCalls: (() => number) | undefined;
  app.use(express.json());
  app.post('/export', (req, res) => {
    // Synthetic identity only: authorization is covered by the retained app E2E suite.
    (req as CustomRequest).user = { id: 1 } as CustomRequest['user'];
    response = res as CustomResponse;
    res.once('close', closed.resolve);
    const end = jest.spyOn(res, 'end');
    const json = jest.spyOn(res, 'json');
    endCalls = () => end.mock.calls.length;
    jsonCalls = () => json.mock.calls.length;
    void exportDataController(req, response)
      .catch((error: unknown) => {
        handlerError = error;
      })
      .finally(handled.resolve);
  });
  const server = app.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const port = (server.address() as AddressInfo).port;
  const send = () =>
    request({
      hostname: '127.0.0.1',
      port,
      path: '/export',
      method: 'POST',
      agent: false,
      headers: { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(payload) },
    });
  return {
    send,
    connect: () => createConnection({ host: '127.0.0.1', port }),
    closed,
    handled,
    state: () => ({ response, ends: endCalls?.() ?? 0, jsons: jsonCalls?.() ?? 0, handlerError }),
    stop: async () => {
      const stopped = new Promise<void>((resolve, reject) =>
        server.close((error) => (error ? reject(error) : resolve())),
      );
      server.closeAllConnections();
      await stopped;
    },
  };
}

// Bounded waits ensure a broken cancellation path fails instead of hanging the suite.
async function bounded<T>(promise: Promise<T>, phase = 'response'): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    return await Promise.race([
      promise,
      new Promise<never>((_, reject) => {
        timer = setTimeout(() => reject(new Error(`export fixture timed out: ${phase}`)), 5000);
      }),
    ]);
  } finally {
    if (timer) clearTimeout(timer);
  }
}

describe('XLSX HTTP disconnect boundary', () => {
  afterEach(() => {
    jest.restoreAllMocks();
  });

  it('cancels real materialized XLSX row production after a TCP disconnect without writing an envelope', async () => {
    const rowCount = 128;
    jest.spyOn(tableBuilder, 'buildExportTables').mockResolvedValue(materializedAccounts(rowCount));
    const fixture = await fixtureServer();
    const entered = deferred();
    const release = deferred();
    const proto = ExcelJS.stream.xlsx.WorkbookWriter.prototype;
    const originalDrain = proto.waitForWorksheetDrain;
    const abort = jest.spyOn(proto, 'abortWriting');
    let calls = 0;
    let outputStream: PassThrough | undefined;
    const drain = jest.spyOn(proto, 'waitForWorksheetDrain').mockImplementation(async function (
      this: InstanceType<typeof ExcelJS.stream.xlsx.WorkbookWriter>,
      ...args
    ) {
      outputStream = (this as unknown as { stream: PassThrough }).stream;
      calls += 1;
      if (calls === 2) {
        entered.resolve();
        await release.promise;
      }
      await originalDrain.apply(this, args);
    });
    // MSW intercepts node:http in the canonical E2E setup. Use a real loopback
    // socket so destroy() closes the connection that Express actually accepted.
    const client = fixture.connect();
    let receivedResponse = false;
    client.on('data', () => {
      receivedResponse = true;
    });
    client.on('error', () => undefined);
    try {
      await bounded(once(client, 'connect'), 'TCP connect');
      client.write(
        'POST /export HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\nContent-Type: application/json\r\n' +
          `Content-Length: ${Buffer.byteLength(payload)}\r\n\r\n${payload}`,
      );
      await bounded(entered.promise, 'writer reached first data row');
      client.destroy();
      await bounded(fixture.closed.promise, 'Express response closed');
      // The actual response close must already have reached the writer's signal.
      expect(drain.mock.calls[1]?.[1]?.aborted).toBe(true);
      release.resolve();
      await bounded(fixture.handled.promise, 'export handler settled');
      expect(calls).toBe(2);
      expect(abort).toHaveBeenCalled();
      expect(outputStream?.destroyed).toBe(true);
      expect(receivedResponse).toBe(false);
      const state = fixture.state();
      expect(state.handlerError).toBeUndefined();
      expect(state.ends).toBe(0);
      expect(state.jsons).toBe(0);
      expect(state.response?.headersSent).toBe(false);
      expect(state.response?.getHeader('Content-Disposition')).toBeUndefined();
      expect(state.response?.listeners('close').some((listener) => listener.name === 'onClose')).toBe(false);
      expect(state.response?.listeners('finish').some((listener) => listener.name === 'cleanup')).toBe(false);
    } finally {
      release.resolve();
      client.destroy();
      await bounded(fixture.handled.promise).catch(() => undefined);
      await fixture.stop();
    }
  });

  it('preserves normal XLSX response, ordered numeric rows, STORE and manifest checksum', async () => {
    jest.spyOn(tableBuilder, 'buildExportTables').mockResolvedValue(materializedAccounts(32));
    const fixture = await fixtureServer();
    const client = fixture.send();
    try {
      const result = new Promise<{ status?: number; headers: import('node:http').IncomingHttpHeaders; body: Buffer }>(
        (resolve, reject) => {
          client.once('error', reject);
          client.once('response', (res) => {
            const chunks: Buffer[] = [];
            res.on('data', (chunk: Buffer) => chunks.push(chunk));
            res.once('error', reject);
            res.once('end', () =>
              resolve({ status: res.statusCode, headers: res.headers, body: Buffer.concat(chunks) }),
            );
          });
        },
      );
      client.end(payload);
      const { status, headers, body } = await bounded(result);
      await bounded(fixture.handled.promise);
      expect(status).toBe(200);
      expect(headers['content-type']).toBe('application/zip');
      expect(headers['x-total-rows']).toBe('32');
      expect(headers['content-disposition']).toMatch(/^attachment; filename="kasana-export-.*\.zip"$/);
      const archive = new AdmZip(body);
      expect(
        archive
          .getEntries()
          .map((entry) => entry.entryName)
          .toSorted(),
      ).toEqual(['data-export.xlsx', 'manifest.json']);
      expect(archive.getEntries().every((entry) => entry.header.method === 0)).toBe(true);
      const bytes = archive.readFile('data-export.xlsx')!;
      const manifest = JSON.parse(archive.readAsText('manifest.json'));
      expect(manifest.files[0]).toMatchObject({
        filename: 'data-export.xlsx',
        rowCount: 32,
        sha256: createHash('sha256').update(bytes).digest('hex'),
      });
      const reader = new ExcelJS.Workbook();
      await reader.xlsx.load(bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer);
      const sheet = reader.getWorksheet('accounts')!;
      for (let i = 0; i < 32; i += 1) {
        expect(sheet.getCell(`A${i + 2}`).value).toBe(`fixture-${i}`);
        expect(sheet.getCell(`D${i + 2}`).value).toBe(i + 0.25);
        expect(sheet.getCell(`E${i + 2}`).value).toBe(i + 0.5);
      }
      expect(fixture.state()).toMatchObject({ ends: 1, jsons: 0, handlerError: undefined });
    } finally {
      client.destroy();
      await fixture.stop();
    }
  });
});
