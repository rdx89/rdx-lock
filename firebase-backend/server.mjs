import {createServer} from 'node:http';
import {handleRdx} from './index.mjs';

const maxBodyBytes = 8192;
const port = Number(process.env.PORT || '8081');
if (!Number.isInteger(port) || port < 1 || port > 65535) throw Error('Invalid PORT');

function send(response, status, body) {
  response.writeHead(status, {'Content-Type': 'application/json', 'Cache-Control': 'no-store'});
  response.end(JSON.stringify(body));
}

createServer({requestTimeout: 15_000, headersTimeout: 10_000}, (request, response) => {
  if (request.method === 'GET' && request.url === '/healthz') return send(response, 200, {status: 'ok'});
  if (request.url !== '/rdx') return send(response, 404, {error: 'Route unavailable'});
  if (request.method !== 'POST') return send(response, 405, {error: 'POST required'});
  if (!/^application\/json(?:\s*;|$)/i.test(request.headers['content-type'] ?? '')) {
    return send(response, 415, {error: 'JSON required'});
  }
  if (Number(request.headers['content-length']) > maxBodyBytes) {
    return send(response, 413, {error: 'Request too large'});
  }
  const chunks = [];
  let size = 0;
  request.on('data', chunk => {
    size += chunk.length;
    if (size <= maxBodyBytes) chunks.push(chunk);
    else if (!response.writableEnded) {
      response.setHeader('Connection', 'close');
      send(response, 413, {error: 'Request too large'});
    }
  });
  request.on('error', () => {
    if (!response.headersSent) send(response, 400, {error: 'Invalid request'});
  });
  request.on('end', () => {
    if (response.writableEnded) return;
    let body;
    try {
      body = JSON.parse(Buffer.concat(chunks).toString('utf8'));
    } catch {
      return send(response, 400, {error: 'Invalid JSON'});
    }
    const req = {method: request.method, get: name => request.headers[name.toLowerCase()], body};
    const res = {
      set: (name, value) => response.setHeader(name, value),
      status: status => {
        response.statusCode = status;
        return res;
      },
      end: () => response.end(),
      json: value => send(response, response.statusCode, value)
    };
    handleRdx(req, res).catch(() => {
      if (!response.headersSent) send(response, 500, {error: 'Service unavailable'});
      else response.end();
    });
  });
}).listen(port, process.env.RDX_BIND_ADDRESS || '127.0.0.1', () => {
  console.log('RDX Lock API is listening on port', port);
});
