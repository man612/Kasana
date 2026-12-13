import {
  AccountOptionValue,
  CategoryOptionValue,
  TagOptionValue,
  type AccountMappingValue,
  type CategoryMappingValue,
  type TagMappingValue,
} from '@bt/shared/types';

import type { ColumnMapping } from './build-initial-mapping';

/** Only source-column assignments add CSV Resolve work. */
export const requiresCsvAccountResolution = (account: ColumnMapping['account']): boolean =>
  account?.option === AccountOptionValue.dataSourceColumn;

export const requiresCsvCategoryResolution = (category: ColumnMapping['category']): boolean =>
  category?.option === CategoryOptionValue.mapDataSourceColumn ||
  category?.option === CategoryOptionValue.createNewCategories;

export const requiresCsvTagResolution = (tags: ColumnMapping['tags']): boolean =>
  tags?.option === TagOptionValue.mapDataSourceColumn;

/** Explicit skips finish account/tag decisions; an empty link placeholder does not finish any entity. */
export const isCsvAccountResolved = (mapping: AccountMappingValue | undefined): boolean =>
  mapping?.action === 'create-new' ||
  mapping?.action === 'skip' ||
  (mapping?.action === 'link-existing' && !!mapping.accountId);

export const isCsvCategoryResolved = (mapping: CategoryMappingValue | undefined): boolean =>
  mapping?.action === 'create-new' || (mapping?.action === 'link-existing' && !!mapping.categoryId);

export const isCsvTagResolved = (mapping: TagMappingValue | undefined): boolean =>
  mapping?.action === 'create-new' ||
  mapping?.action === 'skip' ||
  (mapping?.action === 'link-existing' && !!mapping.tagId);
