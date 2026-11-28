export function schedule({price, down, rate, months, first, type, grace}) {
  const integer = (x, min, max) => Number.isSafeInteger(x) && x >= min && x <= max;
  if (!integer(price, 1, 100_000_000) || !integer(down, 0, price - 1) ||
      !integer(rate, 0, 10000) || !integer(months, 1, 60) ||
      !integer(grace, 0, 90) || !['flat', 'reducing'].includes(type) ||
      typeof first !== 'string' || !/^20\d\d-\d\d-\d\d$/.test(first)) throw Error('Invalid finance terms');
  const initial = new Date(first + 'T00:00:00Z');
  if (Number.isNaN(+initial) || initial.toISOString().slice(0, 10) !== first) throw Error('Invalid date');
  const financed = price - down;
  const monthlyRate = rate / 120000;
  const flatInterest = Math.round(financed * rate * months / 120000);
  const nominal = type === 'flat' ? (financed + flatInterest) / months :
    monthlyRate === 0 ? financed / months :
      financed * monthlyRate / -Math.expm1(-months * Math.log1p(monthlyRate));
  let principal = financed;
  const rows = Array.from({length: months}, (_, i) => {
    const month = new Date(Date.UTC(initial.getUTCFullYear(), initial.getUTCMonth() + i, 1));
    const last = new Date(Date.UTC(month.getUTCFullYear(), month.getUTCMonth() + 1, 0)).getUTCDate();
    month.setUTCDate(Math.min(initial.getUTCDate(), last));
    const interest = type === 'flat'
      ? Math.round(flatInterest * (i + 1) / months) - Math.round(flatInterest * i / months)
      : Math.round(principal * monthlyRate);
    const capital = type === 'flat' || monthlyRate === 0
      ? Math.round(financed * (i + 1) / months) - Math.round(financed * i / months)
      : i + 1 === months ? principal : Math.max(0, Math.min(principal, Math.round(nominal) - interest));
    principal -= capital;
    return {due: month.toISOString().slice(0, 10), amount: capital + interest, interest};
  });
  const total = rows.reduce((sum, row) => sum + row.amount, 0);
  return {financed, total, interest: total - financed, emi: rows[0].amount, rows};
}

export function account(plan, paid, today) {
  let available = paid;
  const rows = plan.rows.map(row => {
    const applied = Math.min(available, row.amount);
    available -= applied;
    return {...row, remaining: row.amount - applied};
  });
  const pending = rows.filter(row => row.remaining > 0);
  const overdue = pending.filter(row => row.due < today).reduce((sum, row) => sum + row.remaining, 0);
  return {rows, overdue, paid, next: pending[0]?.due ?? null, balance: plan.total - paid};
}
