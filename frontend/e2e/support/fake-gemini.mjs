// Stands in for Gemini, so the suite needs no key, costs nothing and always gets the same answers.
import http from 'node:http';

const calls = { moderation: 0, wrapped: 0 };
let overloaded = false;

function moderation(text) {
  const suspicious = /bit\.ly|E2E-SPAM/.test(text);
  return {
    decision: suspicious ? 'SUSPICIOUS' : 'OK',
    reason: suspicious ? 'The event looks like spam.' : 'An ordinary event.',
  };
}

function wrapped(text) {
  const [, , json] = text.match(/<(data-[0-9a-f]+)>\s*(\{.*\})\s*<\/\1>/s);
  const event = JSON.parse(json).events[0];
  return {
    headline: 'Your <b>outdoor</b> year',
    personality: 'You never said no to fresh air.',
    pages: [
      { kind: 'MAIN_TYPE', title: 'The explorer', body: 'You love the outdoors.', eventIds: [] },
      { kind: 'NUMBERS', title: 'By the numbers', body: 'A busy year.', eventIds: [] },
      { kind: 'MEMORIES', title: 'Remember this', body: 'One to remember.', eventIds: [event.id] },
    ],
  };
}

function send(response, status, body) {
  response.writeHead(status, { 'content-type': 'application/json' });
  response.end(JSON.stringify(body));
}

http
  .createServer(async (request, response) => {
    const url = new URL(request.url, 'http://localhost');
    if (url.pathname === '/health') return send(response, 200, {});
    if (url.pathname === '/__calls') return send(response, 200, calls);
    if (url.pathname === '/__overloaded') {
      overloaded = url.searchParams.get('value') === 'true';
      return send(response, 200, {});
    }

    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    const body = JSON.parse(Buffer.concat(chunks).toString());
    const textOf = (content) => (content?.parts ?? []).map((part) => part.text ?? '').join('\n');
    const system = textOf(body.systemInstruction);
    const user = (body.contents ?? []).map(textOf).join('\n');
    const kind = system.includes('You check events') ? 'moderation' : 'wrapped';
    calls[kind]++;

    if (overloaded) {
      return send(response, 503, { error: { code: 503, status: 'UNAVAILABLE', message: 'Overloaded.' } });
    }
    const answer = kind === 'moderation' ? moderation(user) : wrapped(user);
    send(response, 200, {
      candidates: [{ content: { role: 'model', parts: [{ text: JSON.stringify(answer) }] }, finishReason: 'STOP' }],
      usageMetadata: { promptTokenCount: 1, candidatesTokenCount: 1, totalTokenCount: 2 },
      modelVersion: 'gemini-fake',
      responseId: 'fake-response',
    });
  })
  .listen(8199);
