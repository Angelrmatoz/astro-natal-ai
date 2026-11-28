import assert from 'node:assert/strict';
import test from 'node:test';
import { isAuthorized, parseTransitRequest } from '../src/server.mjs';

function chartWith(planets) {
  return { carta: { planets }, fecha: '2026-11-24' };
}

test('accepts a bounded transit chart', () => {
  assert.doesNotThrow(() =>
    parseTransitRequest(chartWith([{ name: 'Sol', longitude: 10 }])),
  );
});

test('rejects more than 20 planets', () => {
  const planets = Array.from({ length: 21 }, (_, index) => ({
    name: `Planeta ${index}`,
    longitude: index,
  }));
  assert.throws(() => parseTransitRequest(chartWith(planets)), /entre 1 y 20/);
});

test('rejects a planet without a numeric longitude', () => {
  assert.throws(
    () => parseTransitRequest(chartWith([{ name: 'Sol', longitude: '10' }])),
    /name.*longitude/,
  );
});

test('rejects an invalid chart timezone', () => {
  const body = chartWith([{ name: 'Sol', longitude: 10 }]);
  body.carta.meta = { timezone: 'Marte/Olympus' };
  assert.throws(() => parseTransitRequest(body), /zona IANA/);
});

test('requires the configured engine token', () => {
  assert.equal(isAuthorized({ headers: {} }, ''), true);
  assert.equal(isAuthorized({ headers: {} }, 'secret'), false);
  assert.equal(
    isAuthorized({ headers: { authorization: 'Bearer secret' } }, 'secret'),
    true,
  );
});
