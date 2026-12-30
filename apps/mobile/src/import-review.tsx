import { useMutation } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { Wallet } from 'lucide-react-native';
import { useState } from 'react';

import { api, ApiError } from './api';
import { Pick } from './controls';
import { categoryName, localTime, money, parseStatement, type Account, type Category, type Zone } from './ledger';
import { Button, Card, Choices, Field, Notice, Sheet, T, colors, sizes } from './ui';

type Line = ReturnType<typeof parseStatement>[number] & { categoryId: string; include: boolean };
type Review = { source: Account; command: string; lines: Line[] };
export function ImportReview({
  accounts,
  categories,
  initial,
  zone,
  close,
  refresh,
  hidden,
  enabled,
}: {
  accounts: Account[];
  categories: Category[];
  initial: string;
  zone: Zone;
  close: () => void;
  refresh: () => Promise<void>;
  hidden: boolean;
  enabled: boolean;
}) {
  const [id, setId] = useState(initial || accounts[0]?.id);
  const [text, setText] = useState('');
  const [review, setReview] = useState<Review>();
  const [error, setError] = useState('');
  const [editing, edit] = useState('');
  const source = accounts.find((a) => a.id === id);
  const options = Object.fromEntries(categories.filter((c) => !c.parentId).map((c) => [c.id, categoryName(c)]));
  const show = (value: number) => (hidden ? '••••••' : money(value));
  const selected = review?.lines.filter((line) => line.include) ?? [];
  const after = selected.reduce((sum, row) => sum + row.delta, review?.source.currentBalance ?? 0);
  function preview() {
    if (!source) return;
    try {
      const lines = parseStatement(text, zone).map((line) => ({
        ...line,
        include: true,
        categoryId: categories.find((c) => c.key === (line.delta < 0 ? 'other' : 'income'))?.id ?? '',
      }));
      setReview({ source, command: randomUUID(), lines });
      setError('');
    } catch (e) {
      setError((e as Error).message);
    }
  }
  function update(reference: string, patch: Partial<Pick<Line, 'include' | 'categoryId'>>) {
    setReview((r) => r && { ...r, lines: r.lines.map((l) => (l.reference === reference ? { ...l, ...patch } : l)) });
    edit('');
  }
  const save = useMutation({
    retry: false,
    mutationFn: async () => {
      if (!review || !enabled) throw Error('Periksa saldo dan antrean.');
      const receipt = await api<{ command: string; operation: string; ids: string[] }>('/transactions/reviewed', {
        operation: 'import',
        command: review.command,
        accounts: [{ id: review.source.id, balance: review.source.currentBalance }],
        rows: [],
        payload: selected.map(({ reference, note, time, delta, categoryId }) => ({
          reference,
          note,
          time,
          delta,
          categoryId,
        })),
      });
      if (
        receipt.command !== review.command ||
        receipt.operation !== 'import' ||
        new Set(receipt.ids).size !== selected.length
      )
        throw Error('Bukti impor belum lengkap. Periksa jurnal.');
    },
    onSettled: async (_result, err) => {
      await refresh();
      if (!err) close();
    },
  });
  const conflict = save.error instanceof ApiError && save.error.status === 409;
  return (
    <Sheet
      title={review ? 'Tinjau mutasi' : 'Impor mutasi'}
      close={() => {
        if (!save.isPending) close();
      }}
    >
      {!review ? (
        <>
          <Pick
            inline
            icon={Wallet}
            title="Rekening tujuan"
            value={id}
            select={setId}
            items={Object.fromEntries(accounts.map((a) => [a.id, a.name]))}
          />
          <T tone={colors.muted}>
            Tempel hingga 20 baris tanpa judul. Gunakan titik koma atau tab. Kolom berurutan berupa referensi unik,
            waktu {zone}, rupiah dan catatan. Gunakan tanda minus untuk uang keluar.
          </T>
          <Field
            title="Mutasi rekening"
            multiline
            autoCapitalize="none"
            autoCorrect={false}
            style={{ minHeight: sizes.touch * 3, textAlignVertical: 'top' }}
            placeholder="TRX01;2025-04-21 08:15;-12500;Sarapan"
            value={text}
            onChangeText={setText}
          />
          <Notice message={error} />
          <Button title="Periksa mutasi" disabled={!source || !text.trim()} onPress={preview} />
        </>
      ) : (
        <>
          <T face="button">
            {review.source.name} · {zone}
          </T>
          {review.lines.map((line) => (
            <Card
              key={line.reference}
              style={{
                backgroundColor: line.include ? colors.panel : colors.bg,
                borderLeftWidth: 3,
                borderLeftColor: !line.include ? colors.border : line.delta < 0 ? colors.expense : colors.mint,
              }}
            >
              <T tone={colors.muted} face="caption">
                {line.reference} · {localTime(line.time, zone).slice(0, 16).replace('T', ' ')}
              </T>
              <T>{line.note}</T>
              <T face="section" tone={!line.include ? colors.muted : line.delta < 0 ? colors.expense : colors.mint}>
                {line.include ? show(line.delta) : 'Dilewati'}
              </T>
              {line.include &&
                !save.isPending &&
                !save.isError &&
                (editing === line.reference ? (
                  <Choices
                    title="Kategori"
                    items={options}
                    value={line.categoryId}
                    select={(categoryId) => update(line.reference, { categoryId })}
                  />
                ) : (
                  <Button
                    title={options[line.categoryId] ?? 'Pilih kategori'}
                    variant="soft"
                    onPress={() => edit(line.reference)}
                  />
                ))}
              <Button
                title={line.include ? 'Lewati' : 'Sertakan'}
                variant="link"
                disabled={save.isPending || save.isError}
                onPress={() => update(line.reference, { include: !line.include })}
              />
            </Card>
          ))}
          <T>Saldo awal {show(review.source.currentBalance)}</T>
          <T face="section">Setelah impor {show(after)}</T>
          <Notice
            message={
              conflict
                ? 'Saldo berubah atau referensi sudah dipakai. Periksa jurnal sebelum mencoba lagi.'
                : save.error?.message
            }
          />
          <Button
            title={save.isError ? 'Cek ulang impor' : 'Simpan ' + selected.length + ' mutasi'}
            disabled={
              !enabled ||
              !selected.length ||
              selected.some((l) => !l.categoryId) ||
              !Number.isSafeInteger(after) ||
              save.isPending ||
              conflict
            }
            onPress={() => save.mutate()}
          />
          {!save.isError && (
            <Button
              title="Ubah data"
              variant="link"
              disabled={save.isPending}
              onPress={() => {
                edit('');
                setReview(undefined);
              }}
            />
          )}
        </>
      )}
    </Sheet>
  );
}
