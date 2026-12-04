import type { KnipConfig } from 'knip';

import base from './knip';

// Diagnostic only: expose the primitives intentionally retained by the normal
// check. Keep normal CI configuration and its existing severity unchanged.
const config: KnipConfig = {
  ...base,
  ignore: base.ignore?.filter(
    (pattern) => pattern !== 'src/components/lib/**/**' && pattern !== 'src/composable/use-action-state.ts',
  ),
};

export default config;
