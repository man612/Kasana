import type { RecordId } from '@bt/shared/types';
import { Column, DataType, ForeignKey, Model, Table } from 'sequelize-typescript';

import Goals from './goals.model';

export type GoalShareSnapshot = { accountId: RecordId; accountName: string | null; sharePercent: number };

@Table({ tableName: 'GoalShareChanges', freezeTableName: true, timestamps: false })
export default class GoalShareChanges extends Model {
  @Column({ type: DataType.BIGINT, autoIncrement: true, primaryKey: true })
  declare id: string;

  @ForeignKey(() => Goals)
  @Column({ type: DataType.UUID, allowNull: false })
  declare goalId: RecordId;

  @Column({ type: DataType.DATE, allowNull: false, defaultValue: DataType.NOW })
  declare changedAt: Date;

  @Column({ type: DataType.JSONB, allowNull: false })
  declare before: GoalShareSnapshot[];

  @Column({ type: DataType.JSONB, allowNull: false })
  declare after: GoalShareSnapshot[];
}
