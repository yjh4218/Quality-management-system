import fs from 'fs';
import path from 'path';
import { createRequire } from 'module';

const require = createRequire(import.meta.url);
const parser = require('@babel/parser');
const traverse = require('@babel/traverse').default;

const BROWSER_GLOBALS = new Set([
  'window', 'document', 'navigator', 'location', 'history', 'localStorage', 'sessionStorage',
  'console', 'fetch', 'Headers', 'Request', 'Response', 'URL', 'URLSearchParams', 'FormData',
  'Blob', 'File', 'FileReader', 'Image', 'Audio', 'Video', 'CanvasRenderingContext2D',
  'WebGLRenderingContext', 'ResizeObserver', 'IntersectionObserver', 'MutationObserver',
  'CustomEvent', 'Event', 'KeyboardEvent', 'MouseEvent', 'AbortController', 'AbortSignal',
  'setTimeout', 'clearTimeout', 'setInterval', 'clearInterval', 'requestAnimationFrame',
  'cancelAnimationFrame', 'queueMicrotask', 'atob', 'btoa', 'crypto', 'performance',
  'alert', 'confirm', 'prompt', 'getComputedStyle', 'matchMedia', 'scrollTo',
  'Object', 'Array', 'String', 'Number', 'Boolean', 'Symbol', 'BigInt', 'Math', 'Date',
  'RegExp', 'Error', 'TypeError', 'ReferenceError', 'SyntaxError', 'RangeError',
  'JSON', 'Promise', 'Map', 'Set', 'WeakMap', 'WeakSet', 'Intl', 'Reflect', 'Proxy',
  'parseInt', 'parseFloat', 'isNaN', 'isFinite', 'encodeURI', 'decodeURI',
  'encodeURIComponent', 'decodeURIComponent', 'undefined', 'NaN', 'Infinity', 'globalThis',
  'EventSource', 'DOMParser', 'XMLSerializer', 'TextDecoder', 'TextEncoder', 'structuredClone', 'Notification',
  'React', 'JSX', 'arguments', 'process', 'module', 'exports', 'require'
]);

function walk(dir) {
  const results = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...walk(full));
    } else if (/\.(jsx?|mjs|tsx?)$/.test(entry.name)) {
      results.push(full);
    }
  }
  return results;
}

const srcDir = path.resolve(process.cwd(), 'src');
const files = walk(srcDir);
const violations = [];

for (const file of files) {
  const code = fs.readFileSync(file, 'utf8');
  const ast = parser.parse(code, {
    sourceType: 'module',
    // .ts 는 jsx 문법을 끄고 읽는다 (<T>값 꼴과 겹친다)
    plugins: /\.tsx?$/.test(file) ? (file.endsWith('x') ? ['typescript', 'jsx'] : ['typescript']) : ['jsx']
  });

  traverse(ast, {
    Identifier(p) {
      if (!p.isReferencedIdentifier()) return;
      const name = p.node.name;
      if (BROWSER_GLOBALS.has(name)) return;
      // 타입 자리의 이름은 값이 아니다 (typecheck 가 확인한다)
      if (p.parent.type.startsWith('TS') && !/Expression$|TSTypeAssertion|TSExportAssignment/.test(p.parent.type)) return;
      // Ignore JSX intrinsic lowercase tags (e.g., <div>)
      if (p.parentPath?.isJSXOpeningElement() && p.parent.name === p.node && /^[a-z]/.test(name)) return;
      if (p.parentPath?.isJSXClosingElement() && p.parent.name === p.node && /^[a-z]/.test(name)) return;
      if (!p.scope.hasBinding(name)) {
        const loc = p.node.loc?.start;
        violations.push(`${path.relative(process.cwd(), file)}:${loc?.line}:${loc?.column} - '${name}' is not defined`);
      }
    }
  });
}

if (violations.length > 0) {
  console.error(`❌ Found ${violations.length} undeclared variable(s) (no-undef):`);
  for (const v of violations) console.error('  ', v);
  process.exit(1);
} else {
  console.log(`✅ no-undef check passed (${files.length} files scanned, 0 violations).`);
}
