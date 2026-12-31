// Builds the demo as one HTML file that needs no server and no network.
import { build } from 'esbuild';
import { mkdir, readFile, writeFile } from 'node:fs/promises';

const { outputFiles } = await build({
  entryPoints: ['demo/demo.ts', 'demo/demo.css'],
  outdir: 'dist',
  bundle: true,
  minify: true,
  write: false,
  format: 'iife',
  target: 'chrome120',
  loader: { '.woff2': 'dataurl' },
});
const file = (end) => outputFiles.find((f) => f.path.endsWith(end)).text;
const page = (await readFile('demo/index.html', 'utf8'))
  .replace('<!--STYLE-->', () => `<style>${file('.css')}</style>`)
  .replace('<!--SCRIPT-->', () => `<script>${file('.js').replaceAll('</script', '<\\/script')}</script>`);
await mkdir('dist', { recursive: true });
await writeFile('dist/demo.html', page);
console.log(`dist/demo.html ${(page.length / 1024).toFixed(0)} KB`);
