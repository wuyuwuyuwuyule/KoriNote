import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const rootDir = path.resolve(__dirname, '..')
const isPreview = process.argv.includes('--preview')

function prepareAndroidWorkDir() {
  const needsWorkaround =
    process.platform === 'android' &&
    (rootDir.startsWith('/storage/') || rootDir.startsWith('/sdcard/'))

  if (!needsWorkaround) {
    return rootDir
  }

  const tmpBase = process.env.TMPDIR || os.tmpdir()

  // 1. Ensure esbuild binary lives on an executable filesystem
  if (!process.env.ESBUILD_BINARY_PATH) {
    const candidates = [
      path.join(rootDir, 'node_modules/@esbuild/android-arm64/bin/esbuild'),
      path.join(rootDir, 'node_modules/@esbuild/android-arm/bin/esbuild'),
      path.join(rootDir, 'node_modules/@esbuild/android-x64/bin/esbuild'),
    ]
    const source = candidates.find((p) => fs.existsSync(p))
    if (source) {
      const target = path.join(tmpBase, 'korinote-esbuild')
      const srcStat = fs.statSync(source)
      const needsCopy =
        !fs.existsSync(target) || fs.statSync(target).size !== srcStat.size
      if (needsCopy) {
        fs.copyFileSync(source, target)
        fs.chmodSync(target, 0o755)
      }
      process.env.ESBUILD_BINARY_PATH = target
    }
  }

  // 2. Mirror src + node_modules to app-private TMPDIR so Go's readdir works cleanly
  const workDir = path.join(tmpBase, 'korinote-rich-editor-build')
  fs.mkdirSync(workDir, { recursive: true })

  // Always sync src/ and package.json
  const workSrc = path.join(workDir, 'src')
  fs.rmSync(workSrc, { recursive: true, force: true })
  fs.cpSync(path.join(rootDir, 'src'), workSrc, { recursive: true })
  fs.copyFileSync(path.join(rootDir, 'package.json'), path.join(workDir, 'package.json'))

  // Sync node_modules only when lockfile changes
  const lockSrc = path.join(rootDir, 'pnpm-lock.yaml')
  const lockStamp = path.join(workDir, '.lock-stamp')
  const lockSig = fs.existsSync(lockSrc) ? String(fs.statSync(lockSrc).mtimeMs) : 'none'
  const prevSig = fs.existsSync(lockStamp) ? fs.readFileSync(lockStamp, 'utf8') : ''
  const workNm = path.join(workDir, 'node_modules')
  if (!fs.existsSync(workNm) || prevSig !== lockSig) {
    fs.rmSync(workNm, { recursive: true, force: true })
    fs.cpSync(path.join(rootDir, 'node_modules'), workNm, { recursive: true })
    fs.writeFileSync(lockStamp, lockSig, 'utf8')
  }

  return workDir
}

const workDir = prepareAndroidWorkDir()
const esbuild = await import('esbuild')

const jsResult = await esbuild.build({
  absWorkingDir: workDir,
  entryPoints: [path.join(workDir, 'src/main.ts')],
  bundle: true,
  minify: true,
  format: 'iife',
  target: ['es2020', 'chrome90'],
  write: false,
  define: {
    __PREVIEW_MODE__: JSON.stringify(isPreview),
  },
})

const cssResult = await esbuild.build({
  absWorkingDir: workDir,
  entryPoints: [path.join(workDir, 'src/styles.css')],
  bundle: true,
  minify: true,
  write: false,
})

const jsCode = jsResult.outputFiles[0].text
const cssCode = cssResult.outputFiles[0].text
const safeJs = jsCode.replace(/<\/script>/gi, '<\\/script>')

const headBootstrapScript = `(function(){try{var b=window.AndroidBridge;if(!b)return;var r=document.documentElement;r.classList.add('android-host');if(typeof b.getInitialBootstrapJson==='function'){var raw=b.getInitialBootstrapJson();if(raw){var cfg=JSON.parse(raw);window.__KORI_BOOTSTRAP__=cfg;if(cfg.loading){r.setAttribute('data-loading','true');}else{r.removeAttribute('data-loading');}var t=cfg.theme;if(t){if(typeof t.darkMode==='boolean'){r.classList.toggle('dark',t.darkMode);}var s=r.style;if(t.backgroundColor)s.setProperty('--bg',t.backgroundColor);if(t.surfaceColor)s.setProperty('--surface',t.surfaceColor);if(t.surfaceElevatedColor)s.setProperty('--surface-elevated',t.surfaceElevatedColor);if(t.cardColor)s.setProperty('--surface-card',t.cardColor);if(t.textColor)s.setProperty('--text',t.textColor);if(t.secondaryTextColor)s.setProperty('--text-secondary',t.secondaryTextColor);if(t.primaryColor){s.setProperty('--primary',t.primaryColor);var c=t.primaryColor.replace('#','').trim();if(c.length===6){var R=parseInt(c.slice(0,2),16),G=parseInt(c.slice(2,4),16),B=parseInt(c.slice(4,6),16);if(!isNaN(R)&&!isNaN(G)&&!isNaN(B)){s.setProperty('--primary-soft','rgba('+R+','+G+','+B+',0.18)');s.setProperty('--quote-bg','rgba('+R+','+G+','+B+',0.09)');}}}if(t.primaryForegroundColor)s.setProperty('--primary-fg',t.primaryForegroundColor);if(typeof t.fontScale==='number'&&t.fontScale>0.5&&t.fontScale<2.5)s.setProperty('--font-scale',String(t.fontScale));r.setAttribute('data-theme-ready','true');}}}}catch(e){}})();`

const html = `<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover" />
  <title>澄记 · 富文本编辑器</title>
  <script>${headBootstrapScript}</script>
  <style>${cssCode}</style>
</head>
<body>
  <div id="app"></div>
  <script>${safeJs}</script>
</body>
</html>
`

const outDir = isPreview
  ? path.join(rootDir, 'dist-preview')
  : path.resolve(rootDir, '../composeApp/src/androidMain/assets/rich-editor')

fs.mkdirSync(outDir, { recursive: true })
const outFile = path.join(outDir, 'index.html')
fs.writeFileSync(outFile, html, 'utf8')

const kb = (Buffer.byteLength(html, 'utf8') / 1024).toFixed(1)
console.log(`[rich-editor] Built ${isPreview ? 'preview' : 'android asset'} -> ${outFile} (${kb} KB)`)
