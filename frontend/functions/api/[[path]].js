import { proxyToBackend } from '../../lib/cfProxy.js';

export async function onRequest(context) {
  return proxyToBackend(context);
}
