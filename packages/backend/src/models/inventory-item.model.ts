import type { RecordId } from '@bt/shared/types';
import type { Money } from '@common/types/money';
import { MoneyField } from '@common/types/money-column';
import { Column, DataType, ForeignKey, Model, Table } from 'sequelize-typescript';

import Users from './users.model';

@Table({ tableName: 'InventoryItems', freezeTableName: true, timestamps: true })
export default class InventoryItems extends Model {
  @Column({ type: DataType.UUID, primaryKey: true })
  declare id: RecordId;

  @ForeignKey(() => Users)
  @Column({ type: DataType.INTEGER, allowNull: false })
  declare userId: number;

  @Column({ type: DataType.STRING(100), allowNull: false })
  declare name: string;

  @Column({ type: DataType.DATEONLY, allowNull: false })
  declare purchaseDate: string;

  @MoneyField({ storage: 'cents' })
  declare purchasePrice: Money;

  @MoneyField({ storage: 'cents' })
  declare value: Money;

  @Column({ type: DataType.UUID, allowNull: false })
  declare revision: RecordId;
}
