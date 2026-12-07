import { setupServer } from 'msw/node';

import { anthropicHandlers } from './anthropic/mock-api';
import { exchangeRatesHandlers } from './exchange-rates/use-mock-api';
import { geminiHandlers } from './gemini/mock-api';
import { logoDevHandlers } from './logo-dev/mock-api';
import { modelsDevHandlers } from './models-dev/mock-api';
import { openAiCompatibleHandlers } from './openai-compatible/mock-api';
import { openAiHandlers } from './openai/mock-api';

export const setupMswServer = () =>
  setupServer(
    ...exchangeRatesHandlers,
    ...anthropicHandlers,
    ...openAiHandlers,
    ...geminiHandlers,
    ...logoDevHandlers,
    ...openAiCompatibleHandlers,
    ...modelsDevHandlers,
  );
