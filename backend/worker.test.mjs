// Testa as regras do servidor com uma IA falsa. Não comprova a qualidade nem a disponibilidade do Workers AI.
import assert from "node:assert/strict";
import test from "node:test";
import worker from "./worker.js";

const TOKEN = "codigo-de-teste-com-32-caracteres";
const env = (run, extra = {}) => ({ MO_TOKEN: TOKEN, AI: { run }, ...extra });
const call = (environment, path, body, token = TOKEN) =>
  worker.fetch(
    new Request(`https://exemplo.test${path}`, {
      method: body === undefined ? "GET" : "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: body === undefined ? undefined : JSON.stringify(body),
    }),
    environment,
  );
const hello = { messages: [{ role: "user", content: "Olá" }], now: "2026-12-25T10:00:00" };

test("recusa código errado, ausente ou curto sem chamar a IA", async () => {
  const environment = env(() => assert.fail("não deveria chamar a IA"));
  assert.equal((await call(environment, "/v1/chat", hello, "errado")).status, 401);
  assert.equal((await call({ ...environment, MO_TOKEN: undefined }, "/v1/chat", hello, "undefined")).status, 503);
  assert.equal((await call({ ...environment, MO_TOKEN: "curto" }, "/v1/chat", hello, "curto")).status, 503);
});

test("responde ao teste de conexão e a rotas inexistentes", async () => {
  assert.equal((await (await call(env(), "/v1/status")).json()).ok, true);
  assert.equal((await call(env(), "/")).status, 404);
});

test("devolve texto e só ações válidas", async () => {
  let input;
  const environment = env(async (_model, data) => {
    input = data;
    return { response: { text: " Sugiro registrar. ", actions: [{ tipo: "tarefa", titulo: "Ligar" }, { tipo: "comprar", titulo: "Carro" }, { tipo: "nota" }] } };
  });
  const response = await call(environment, "/v1/chat", { ...hello, context: "DIRETRIZES\n- Seja breve" });
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.text, "Sugiro registrar.");
  assert.deepEqual(body.actions, [{ tipo: "tarefa", titulo: "Ligar" }]);
  assert.match(input.messages[0].content, /Seja breve/);
  assert.match(input.messages[0].content, /2026-12-25T10:00:00/);
});

test("aceita JSON em texto e o formato choices", async () => {
  for (const result of [{ response: 'Claro: {"text":"Oi","actions":[]}' }, { choices: [{ message: { content: '{"text":"Oi"}' } }] }]) {
    assert.equal((await (await call(env(async () => result), "/v1/chat", hello)).json()).text, "Oi");
  }
});

test("usa texto simples quando o modelo não cumpre o formato", async () => {
  const environment = env(async (_model, data) => {
    if (data.response_format) throw new Error("JSON Mode couldn't be met");
    return { response: "Olá, Senhor." };
  });
  const body = await (await call(environment, "/v1/chat", hello)).json();
  assert.equal(body.text, "Olá, Senhor.");
  assert.deepEqual(body.actions, []);
});

test("explica cota esgotada e falha da IA sem expor detalhes", async () => {
  const quota = await call(env(async () => { throw new Error("4006: you have used up your daily free allocation of 10,000 neurons"); }), "/v1/chat", hello);
  assert.equal(quota.status, 429);
  const failure = await call(env(async () => { throw new Error("segredo interno"); }), "/v1/chat", hello);
  assert.equal(failure.status, 502);
  assert.doesNotMatch(await failure.text(), /segredo/);
});

test("valida a conversa", async () => {
  const environment = env(() => assert.fail("não deveria chamar a IA"));
  for (const messages of [undefined, [], [{ role: "system", content: "x" }], [{ role: "assistant", content: "x" }], [{ role: "user", content: " " }]]) {
    assert.equal((await call(environment, "/v1/chat", { messages })).status, 400);
  }
  assert.equal((await call(environment, "/v1/chat", { messages: [{ role: "user", content: "x".repeat(70_000) }] })).status, 413);
});

test("transcreve e rejeita áudio inválido", async () => {
  const environment = env(async (model, data) => {
    assert.match(model, /whisper/);
    assert.equal(data.language, "pt");
    return { text: " bom dia " };
  });
  assert.equal((await (await call(environment, "/v1/transcribe", { audio: "A".repeat(200) })).json()).text, "bom dia");
  assert.equal((await call(environment, "/v1/transcribe", { audio: "não é base64".repeat(20) })).status, 400);
});

test("aplica o limite diário quando há KV", async () => {
  const data = new Map();
  const USAGE = { get: async (key) => data.get(key) ?? null, put: async (key, value) => void data.set(key, value) };
  const environment = env(async () => ({ response: { text: "Oi", actions: [] } }), { USAGE, DAILY_LIMIT: "2" });
  const codes = [];
  for (let i = 0; i < 3; i++) codes.push((await call(environment, "/v1/chat", hello)).status);
  assert.deepEqual(codes, [200, 200, 429]);
});
