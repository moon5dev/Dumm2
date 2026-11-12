import { createServer } from 'node:http';

const orderPath = '/api/erp/production-orders';
const mesOrderUrl = new URL(orderPath, process.env.MES_BASE_URL ?? 'http://app:8080');

createServer(async (request, response) => {
  if (request.method === 'GET' && request.url === '/healthz') {
    response.writeHead(204).end();
    return;
  }
  if (request.method !== 'POST' || request.url !== orderPath) {
    response.writeHead(404).end();
    return;
  }

  // The lab uses the existing demo session and lets MES validate the CSRF token.
  const headers = new Headers();
  for (const name of ['content-type', 'cookie', 'x-csrf-token']) {
    const value = request.headers[name];
    if (typeof value === 'string') headers.set(name, value);
  }

  try {
    const receipt = await fetch(mesOrderUrl, {
      method: 'POST',
      headers,
      body: request,
      duplex: 'half',
      redirect: 'manual',
      signal: AbortSignal.timeout(5000),
    });
    const body = Buffer.from(await receipt.arrayBuffer());
    for (const name of ['content-type', 'location']) {
      const value = receipt.headers.get(name);
      if (value) response.setHeader(name, value);
    }
    response.writeHead(receipt.status).end(body);
  } catch {
    response.writeHead(502, { 'Content-Type': 'application/problem+json' }).end(
      JSON.stringify({
        detail: 'MES 접수 응답을 받지 못했습니다. 같은 주문번호로 다시 전송해 주세요.',
      }),
    );
  }
}).listen(8080, '0.0.0.0');
