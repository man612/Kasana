import type { RecordId } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { calendarDay } from '@common/utils/indonesia-zone';
import { ConflictError, NotFoundError, ValidationError } from '@js/errors';
import InventoryItems from '@models/inventory-item.model';
import InventoryValuations from '@models/inventory-valuation.model';
import { getOrCreateUserSettings } from '@services/user-settings/get-or-create-user-settings';

import { withTransaction } from './common/with-transaction';

const pageSize = 20;
const inventoryChanged = () => new ConflictError({ message: 'Periksa kembali barang inventaris.' });

function itemResult(item: InventoryItems) {
  return {
    id: item.id,
    name: item.name,
    purchaseDate: item.purchaseDate,
    purchasePrice: item.purchasePrice.toNumber(),
    value: item.value.toNumber(),
    currencyCode: 'IDR',
    revision: item.revision,
  };
}

function valuationResult(valuation: InventoryValuations) {
  return {
    id: valuation.id,
    changedAt: valuation.changedAt,
    before: valuation.before.toNumber(),
    after: valuation.after.toNumber(),
  };
}

async function ownedItem(userId: number, id: RecordId, lock = false) {
  const item = await InventoryItems.findOne({ where: { id, userId }, lock });
  if (!item) throw new NotFoundError({ message: 'Barang inventaris tidak tersedia.' });
  return item;
}

export async function listInventory(userId: number, offset: number) {
  const items = await InventoryItems.findAll({
    where: { userId },
    order: [
      ['createdAt', 'DESC'],
      ['id', 'DESC'],
    ],
    offset,
    limit: pageSize + 1,
  });
  return { items: items.slice(0, pageSize).map(itemResult), next: items.length > pageSize ? offset + pageSize : null };
}

export const readInventoryItem = withTransaction(async (userId: number, id: RecordId, offset: number) => {
  const item = await ownedItem(userId, id, true);
  const history = await InventoryValuations.findAll({
    where: { itemId: id },
    order: [
      ['changedAt', 'DESC'],
      ['id', 'DESC'],
    ],
    offset,
    limit: pageSize + 1,
  });
  return {
    item: itemResult(item),
    history: history.slice(0, pageSize).map(valuationResult),
    next: history.length > pageSize ? offset + pageSize : null,
  };
});

export const createInventoryItem = withTransaction(
  async (userId: number, input: { id: RecordId; name: string; purchaseDate: string; purchasePrice: number }) => {
    const [settings] = await getOrCreateUserSettings({ userId });
    if (input.purchaseDate > calendarDay(settings.settings.timezone ?? 'WIB')) {
      throw new ValidationError({ message: 'Periksa tanggal beli.' });
    }
    const price = Money.fromDecimal(input.purchasePrice);
    const [item, created] = await InventoryItems.findOrCreate({
      where: { id: input.id },
      defaults: {
        userId,
        name: input.name,
        purchaseDate: input.purchaseDate,
        purchasePrice: price,
        value: price,
        revision: input.id,
      },
    });
    // PostgreSQL's insert response can surface DATEONLY as a zoned timestamp.
    if (created) await item.reload();
    if (
      item.userId !== userId ||
      item.name !== input.name ||
      item.purchaseDate !== input.purchaseDate ||
      !item.purchasePrice.equals(price)
    )
      throw inventoryChanged();
    return itemResult(item);
  },
);

export const setInventoryValue = withTransaction(
  async (
    userId: number,
    id: RecordId,
    input: { command: RecordId; revision: RecordId; before: number; value: number },
  ) => {
    const item = await ownedItem(userId, id, true);
    const prior = await InventoryValuations.findOne({ where: { itemId: id, id: input.command } });
    if (prior) {
      if (
        prior.fromRevision !== input.revision ||
        prior.before.toNumber() !== input.before ||
        prior.after.toNumber() !== input.value
      )
        throw inventoryChanged();
      return valuationResult(prior);
    }
    if (
      item.revision !== input.revision ||
      item.value.toNumber() !== input.before ||
      input.before === input.value ||
      input.command === id
    )
      throw inventoryChanged();
    const value = Money.fromDecimal(input.value);
    const saved = await InventoryValuations.create({
      itemId: id,
      id: input.command,
      fromRevision: item.revision,
      before: item.value,
      after: value,
      changedAt: new Date(),
    });
    await item.update({ value, revision: input.command });
    return valuationResult(saved);
  },
);
