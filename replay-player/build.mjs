// Bundles PostHog's MIT-licensed phone replay player into one HTML file for the app's assets.
import { build } from 'esbuild'
import { mkdirSync, readFileSync, writeFileSync } from 'fs'
import { dirname, resolve } from 'path'
import { fileURLToPath } from 'url'

const here = dirname(fileURLToPath(import.meta.url))
const out = resolve(here, '../app/src/main/assets/replay/player.html')

const result = await build({
    entryPoints: [resolve(here, 'vendor/replay-headless/phone-player.ts')],
    bundle: true,
    write: false,
    format: 'iife',
    platform: 'browser',
    target: 'es2020',
    minify: true,
    alias: { '@posthog/replay-shared': resolve(here, 'vendor/replay-shared/src/index.ts') },
    nodePaths: [resolve(here, 'node_modules')],
    external: ['hls.js'],
    define: { 'process.env.NODE_ENV': '"production"', 'process.env.LANG': '""', 'process.env': '{}' },
})

const js = result.outputFiles[0].text.replaceAll('</script', '<\\/script')
const html = readFileSync(resolve(here, 'player.template.html'), 'utf8').replace('/*__PLAYER__*/', () => js)
mkdirSync(dirname(out), { recursive: true })
writeFileSync(out, html)
console.log(`${out} ${(html.length / 1024).toFixed(0)} KB`)
