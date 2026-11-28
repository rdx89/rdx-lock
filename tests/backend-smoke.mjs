// Execute only with the Firebase Auth, Functions and Firestore emulators running.
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';

const endpoint = process.env.RDX_TEST_ENDPOINT ?? 'http://127.0.0.1:5001/demo-rdx-lock/asia-south1/rdx';
assert.match(endpoint, /^http:\/\/127\.0\.0\.1:/, 'Use a local emulator endpoint');
const auth = 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo';
const unauthenticated = await fetch(endpoint, {
  method: 'POST', headers: {'Content-Type': 'application/json'}, body: '{"op":"list"}'
});
assert.equal(unauthenticated.status, 401);

async function session() {
  const result = await fetch(auth, {
    method: 'POST', headers: {'Content-Type': 'application/json'}, body: '{"returnSecureToken":true}'
  });
  assert.equal(result.status, 200);
  return (await result.json()).idToken;
}

async function call(token, op, input = {}, expected = 200) {
  const result = await fetch(endpoint, {
    method: 'POST', headers: {'Content-Type': 'application/json', Authorization: 'Bearer ' + token},
    body: JSON.stringify({...input, op})
  });
  const data = await result.json();
  assert.equal(result.status, expected, JSON.stringify({op, error: data.error}));
  return data;
}

const [dealer, other, device, replay, replacement] = await Promise.all(Array.from({length: 5}, session));
const profile = await call(dealer, 'register', {phone: '9876543210'});
const otherProfile = await call(other, 'register', {phone: '9876543210'});
assert.notEqual(profile.dealer, otherProfile.dealer);
const agreement = {
  request: randomUUID(), name: 'Example', phone: '9876543211', imei: '111111111111111',
  price: 2000000, down: 500000, rate: 1200, months: 12, first: '2028-01-31',
  type: 'flat', grace: 7
};
await call(dealer, 'create', agreement, 400);
const {customer} = await call(dealer, 'create', {...agreement, consent: true});
assert.equal((await call(other, 'list')).customers.length, 0);
await call(other, 'detail', {customer}, 404);
const replaced = await call(dealer, 'qr', {customer});
const qr = await call(dealer, 'qr', {customer});
const provision = qr.payload['android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE'];
assert.deepEqual(Object.keys(provision), ['token']);
assert.ok(!JSON.stringify(qr).includes(agreement.imei));
const hardware = {brand: 'Example', model: 'Model', android: '15', version: '0.1.0'};
await call(replay, 'enroll', {...hardware, token:
  replaced.payload['android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE'].token}, 403);
await call(device, 'enroll', {...hardware, token: provision.token});
await call(replay, 'enroll', {...hardware, token: provision.token}, 403);
await call(dealer, 'qr', {customer}, 409);
const payment = {customer, request: randomUUID(), method: 'Cash', amount: 50000, confirmed: true};
await call(device, 'pay', payment, 403);
await call(dealer, 'pay', payment);
await call(dealer, 'pay', payment);
const statement = await call(device, 'detail');
assert.equal(statement.balance, 1630000);
assert.equal(statement.payments.length, 1);
assert.equal(statement.imei, undefined);
await call(device, 'dispute', {note: 'Please confirm my receipt'});
assert.equal((await call(dealer, 'detail', {customer})).disputes.length, 1);
const restored = await call(replacement, 'restore', {key: profile.recovery});
assert.equal(restored.dealer, profile.dealer);
assert.notEqual(restored.recovery, profile.recovery);
await call(dealer, 'list', {}, 403);
await call(replay, 'restore', {key: profile.recovery}, 403);
assert.equal((await call(replacement, 'detail', {customer})).balance, 1630000);
const reversal = {customer, payment: payment.request, reason: 'Entry reversed'};
await call(other, 'reverse-payment', reversal, 404);
await call(replacement, 'reverse-payment', reversal);
await call(replacement, 'reverse-payment', reversal);
assert.equal((await call(device, 'detail')).balance, 1680000);
console.log('Firebase emulator smoke test passed');
