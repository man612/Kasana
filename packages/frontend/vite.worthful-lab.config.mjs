import baseConfig from './vite.config.js';
import { fixturePlugin } from '../../scripts/lab/worthful/native-fixtures.mjs';
import { fileURLToPath } from 'node:url';
const outDir = fileURLToPath(new URL('../../scripts/lab/worthful/.dist/', import.meta.url));
export default async (env) => {
  if (!['native-lab','native-lab-production'].includes(env.mode)) throw Error('Synthetic lab mode required');
  const base = await baseConfig(env);
  const production = env.mode === 'native-lab-production';
  if (!production && env.command !== 'serve') throw Error('Use native-lab-production to build');
  const plugin = fixturePlugin();
  return {
    ...base,
    server: {...base.server,host:'localhost',port:18766,strictPort:true,https:undefined,hmr:true},
    preview: {host:'localhost',port:18771,strictPort:true},
    build: {...base.build,outDir,emptyOutDir:false,sourcemap:false,reportCompressedSize:false,rollupOptions:{...base.build.rollupOptions,maxParallelFileOps:16}},
    plugins: [...base.plugins, plugin, {
      name:'worthful-lab-isolation',
      enforce:'pre',
      transform(code,id){if(id.replaceAll('\\','/').endsWith('/src/registerServiceWorker.ts'))return 'export {};';},
      configurePreviewServer(server){server.middlewares.use((req,res,next)=>{if(req.url.split('?')[0]==='/service-worker.js'){res.statusCode=404;return res.end('Disabled in synthetic lab')}next()});plugin.configureServer(server);}
    }],
  };
};
