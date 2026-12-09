import { config } from './config.mjs';

export async function request(method, path, { token, body, headers: extraHeaders } = {}) {
  const headers = { ...(extraHeaders ?? {}) };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  const response = await fetch(`${config.baseUrl}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status: response.status, json, headers: response.headers };
}

export function assert(condition, message) {
  if (!condition) {
    throw new Error(message);
  }
}

export function expectCode(response, code, label) {
  const actual = response.json?.code;
  assert(
    actual === code,
    `${label}: expected business code ${code}, got HTTP ${response.status} / code ${actual} / ${JSON.stringify(response.json).slice(0, 200)}`,
  );
  return response.json?.data;
}

export function expectHttp(response, status, label) {
  assert(
    response.status === status,
    `${label}: expected HTTP ${status}, got ${response.status} / ${JSON.stringify(response.json).slice(0, 200)}`,
  );
}

export function uuid() {
  return crypto.randomUUID();
}

export async function login(kind) {
  const account = config.accounts[kind];
  const response = await request('POST', '/api/platform/auth/login', {
    body: { username: account.username, password: account.password },
  });
  expectCode(response, 200, `${kind} platform login`);
  return response.json.data;
}

export async function loginMerchant(kind) {
  const account = config.accounts[kind];
  const response = await request('POST', '/api/merchant/auth/login', {
    body: { username: account.username, password: account.password },
  });
  expectCode(response, 200, `${kind} merchant login`);
  return response.json.data;
}

export async function loginBuyer(kind) {
  const account = config.accounts[kind];
  const response = await request('POST', '/api/member/auth/login', {
    body: { username: account.username, password: account.password },
  });
  expectCode(response, 200, `${kind} buyer login`);
  return response.json.data;
}
