// Local-only web verification host. Same-origin API forwarding to disposable bootTestRun.
// No production routing, remote target, credential logging, or CORS override.
import { createServer, request as upstreamRequest } from 'node:http';
import { readFile } from 'node:fs/promises';
import { resolve, extname } from 'node:path';
const root = resolve(import.meta.dirname, '../dist');
const port = process.env.TEST_WEB_PORT === '8084' ? 8084 : 8082;
const origin = `http://127.0.0.1:${port}`;
// Opt-in local GET lookup fault replay; never changes the backend or mutation requests.
const faultFile = process.env.TEST_LOOKUP_FAULT === '1' && port === 8084 ? '/private/tmp/jinju-lookup-fault' : null;
const server = createServer(async (req, res) => {
  if (req.headers.host !== `127.0.0.1:${port}` || (req.headers.origin && req.headers.origin !== origin)) { res.writeHead(403); res.end(); return; }
  const path = new URL(req.url ?? '/', origin).pathname;
  if (path.startsWith('/api/v1/')) {
    const fault = faultFile ? (await readFile(faultFile,'utf8').catch(()=>'' )).trim() : '';
    const target = path.endsWith('/arrivals') ? 'arrivals' : /^\/api\/v1\/routes\//.test(path) ? 'routes' : path === '/api/v1/stops' ? 'stops' : '';
    if (req.method === 'GET' && target && fault === target) {
      res.writeHead(504,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end('{"code":"UPSTREAM_TIMEOUT"}');return;
    }
    const forwarded = upstreamRequest({ hostname:'127.0.0.1',port:8080,path:req.url,method:req.method,headers:{...req.headers,host:'127.0.0.1:8080'} }, response => {
      res.writeHead(response.statusCode ?? 502,response.headers); response.pipe(res);
    });
    forwarded.on('error', () => { if (!res.headersSent) res.writeHead(503,{'Content-Type':'application/json'}); res.end('{"code":"UPSTREAM_UNAVAILABLE"}'); });
    req.pipe(forwarded); return;
  }
  if (req.method !== 'GET') { res.writeHead(405); res.end(); return; }
  const file = resolve(root, '.' + (path === '/' ? '/index.html' : decodeURIComponent(path)));
  if (!file.startsWith(root + '/')) { res.writeHead(403); res.end(); return; }
  try {
    const bytes = await readFile(file);
    const types = {'.html':'text/html; charset=utf-8','.js':'application/javascript','.json':'application/json','.png':'image/png','.jpg':'image/jpeg'};
    res.writeHead(200,{'Content-Type':types[extname(file)] ?? 'application/octet-stream','Cache-Control':'no-store'}); res.end(bytes);
  } catch { res.writeHead(404); res.end(); }
});
server.listen(port,'127.0.0.1',() => console.log(`Local test web host: ${origin}; API target: disposable localhost:8080; lookup fault replay: ${!!faultFile}`));
