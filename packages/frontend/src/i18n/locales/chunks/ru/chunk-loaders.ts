import type { LocaleChunkModule } from '../../../types';

export default import.meta.glob<LocaleChunkModule>('./**/*.json');
