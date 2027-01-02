import type { RecordId } from '@bt/shared/types';
import type { Money } from '@common/types/money';
import { MoneyField } from '@common/types/money-column';
import { Column, DataType, ForeignKey, Model, Table } from 'sequelize-typescript';

import InventoryItems from './inventory-item.model';

@Table({ tableName: 'InventoryValuations', freezeTableName: true, timestamps: false })
export default class InventoryValuations extends Model {
  @ForeignKey(() => InventoryItems)
  @Column({ type: DataType.UUID, primaryKey: true })
  declare itemId: RecordId;

  @Column({ type: DataType.UUID, primaryKey: true })
  declare id: RecordId;

  @Column({ type: DataType.UUID, allowNull: false })
  declare fromRevision: RecordId;

  @MoneyField({ storage: 'cents' })
  declare before: Money;

  @MoneyField({ storage: 'cents' })
  declare after: Money;

  @Column({ type: DataType.DATE, allowNull: false })
  declare changedAt: Date;
}
