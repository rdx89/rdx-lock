import assert from 'node:assert/strict';
import {test} from 'node:test';
import {account, schedule} from '../firebase-backend/finance.mjs';

const base = {price: 2_000_000, down: 500_000, rate: 1200, months: 12, first: '2028-01-31', type: 'flat', grace: 7};

test('flat rate matches the stated ₹20,000 phone example', () => {
  const result = schedule(base);
  assert.equal(result.financed, 1_500_000);
  assert.equal(result.interest, 180_000);
  assert.equal(result.total, 1_680_000);
  assert.equal(result.emi, 140_000);
  assert.equal(result.rows.length, 12);
});

test('monthly due dates retain the original day when possible', () => {
  assert.deepEqual(schedule(base).rows.slice(0, 4).map(row => row.due),
    ['2028-01-31', '2028-02-29', '2028-03-31', '2028-04-30']);
});

test('reducing balance compounds monthly and reconciles principal to the paise', () => {
  const plan = schedule({...base, type: 'reducing'});
  assert.equal(plan.emi, 133273);
  assert.equal(plan.rows[0].interest, 15000);
  assert.equal(plan.rows.reduce((sum, row) => sum + row.amount - row.interest, 0), 1500000);
  assert.ok(plan.interest < schedule(base).interest);
});

test('both formulas support zero interest and reconcile rounded installments', () => {
  for (const type of ['flat', 'reducing']) {
    const plan = schedule({...base, price: 200001, down: 100000, rate: 0, type});
    assert.equal(plan.interest, 0);
    assert.equal(plan.total, 100001);
  }
});

test('partial payments carry forward and settlement clears next due date', () => {
  const plan = schedule(base);
  const partial = account(plan, 150000, '2028-03-01');
  assert.equal(partial.next, '2028-02-29');
  assert.equal(partial.overdue, 130000);
  assert.equal(partial.rows[0].remaining, 0);
  const settlement = account(plan, plan.total, '2028-03-01');
  assert.equal(settlement.next, null);
  assert.equal(settlement.balance, 0);
  assert.equal(settlement.overdue, 0);
});

test('invalid dates, rates and installments are rejected', () => {
  for (const patch of [{first: '2028-02-30'}, {months: 0}, {rate: -1}, {down: base.price}, {price: 1.5}]) {
    assert.throws(() => schedule({...base, ...patch}));
  }
});
