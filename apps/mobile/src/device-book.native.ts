import { openDatabaseSync } from 'expo-sqlite';

import { LocalBook } from './local-book';
export const deviceBook =
  process.env.EXPO_PUBLIC_LOCAL_BOOK === '1' ? new LocalBook(openDatabaseSync('lajur-synthetic-v1.db')) : null;
