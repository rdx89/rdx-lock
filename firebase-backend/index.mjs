import {createHash, randomBytes, randomUUID} from 'node:crypto';
import {cert, initializeApp} from 'firebase-admin/app';
import {getAuth} from 'firebase-admin/auth';
import {getFirestore, FieldValue} from 'firebase-admin/firestore';
import {defineString} from 'firebase-functions/params';
import {onRequest} from 'firebase-functions/v2/https';
import {account, schedule} from './finance.mjs';

const serviceAccount = process.env.RDX_FIREBASE_SERVICE_ACCOUNT_JSON;
if (serviceAccount) {
  const configuration = JSON.parse(serviceAccount);
  initializeApp({projectId: configuration.project_id, credential: cert(configuration)});
} else initializeApp();
if (process.env.RENDER === 'true') {
  console.info('RDX Firebase credentials:', serviceAccount ? 'service account configured' :
    process.env.GOOGLE_APPLICATION_CREDENTIALS ? 'credential file configured' : 'missing on Render');
}
const db = getFirestore();
const download = defineString('CUSTOMER_APK_URL', {default: ''});
const checksum = defineString('CUSTOMER_APK_CHECKSUM', {default: ''});
const apkUrlPattern = /^https:\/\/github\.com\/[\w.-]+\/[\w.-]+\/releases\/download\/[\w.-]+\/RDX-Lock-Customer\.apk$/;
const initialRelease = 'https://github.com/rdx89/rdx-lock/releases/download/v0.1.4/RDX-Lock-Customer.apk';
const initialReleaseChecksum = 'iFERa3qXSsStUHl1dQrRKeoFOfG47dJ-VbomDtziXQ8';
let cachedAsset;

async function customerApk() {
  const url = required(download.value() || initialRelease, apkUrlPattern);
  const override = checksum.value();
  if (override) return {url, hash: required(override, /^[\w-]{43}$/)};
  if (url === initialRelease) return {url, hash: initialReleaseChecksum};
  if (cachedAsset?.url === url && cachedAsset.expires > Date.now()) return cachedAsset;
  const [, owner, repo,,, tag] = new URL(url).pathname.split('/');
  const response = await fetch(`https://api.github.com/repos/${owner}/${repo}/releases/tags/${tag}`, {
    headers: {'Accept': 'application/vnd.github+json', 'User-Agent': 'RDX-Lock'},
    signal: AbortSignal.timeout(8000)
  }).catch(() => null);
  if (!response?.ok) fail('Customer APK release is not available yet', 503);
  const release = await response.json();
  const asset = release.assets?.find(asset => asset.browser_download_url === url && asset.state === 'uploaded');
  if (!/^sha256:[a-f0-9]{64}$/i.test(asset?.digest ?? '')) fail('Customer APK checksum is unavailable', 503);
  const hash = Buffer.from(asset.digest.slice(7), 'hex').toString('base64url');
  cachedAsset = {url, hash, expires: Date.now() + 300000};
  return cachedAsset;
}
const ref = (collection, id) => db.collection(collection).doc(id);
const digest = text => createHash('sha256').update(text).digest('hex');
const secret = () => randomBytes(32).toString('base64url');
const today = () => new Date(Date.now() + 19800000).toISOString().slice(0, 10);
const read = async (tx, doc) => (await tx.get(doc)).data();
const fail = (message, status = 400) => { throw Object.assign(new Error(message), {status}); };
const required = (value, pattern) => {
  if (typeof value !== 'string' || !pattern.test(value)) fail('Invalid input');
  return value;
};
const id = value => required(value, /^[a-f0-9-]{36}$/);
const phone = value => required(value, /^[6-9][0-9]{9}$/);
const audit = (tx, dealer, action, customer = null) =>
  tx.create(db.collection('audit_logs').doc(), {dealer, action, customer, at: FieldValue.serverTimestamp()});
const summary = data => {
  const ledger = account(data.plan, data.paid, today());
  const {tokenHash, ...record} = data;
  return {...record, ...ledger, status: ledger.balance === 0 ? 'Completed' : ledger.overdue > 0 ? 'Overdue' : 'Active'};
};

export async function handleRdx(req, res) {
  res.set('Cache-Control', 'no-store');
  if (req.method !== 'POST') return res.status(405).end();
  const authorization = req.get('Authorization') ?? '';
  const bearer = /^Bearer (\S+)$/.exec(authorization);
  if (!bearer) return res.status(401).json({error: 'Session invalid'});
  let uid;
  let authStage = "id-token";
  try {
    const firebaseAuth = getAuth();
    const auth = await firebaseAuth.verifyIdToken(bearer[1]);
    if (auth.firebase.sign_in_provider !== 'anonymous') fail('Anonymous session required', 403);
    authStage = 'account-lookup';
    const user = await firebaseAuth.getUser(auth.uid);
    const validSince = Date.parse(user.tokensValidAfterTime ?? '');
    if (user.disabled || (Number.isFinite(validSince) && auth.auth_time * 1000 < validSince)) {
      fail('Session revoked', 401);
    }
    uid = auth.uid;
  } catch (error) {
    const code = [error.code, error.errorInfo?.code, error.cause?.code]
      .find(value => typeof value === 'string' && /^(?:[a-z]+\/[a-z-]+|[A-Z][A-Z0-9_]{2,35})$/.test(value));
    console.warn('RDX authentication rejected', authStage, code ?? 'unclassified');
    return res.status(401).json({error: 'Session invalid'});
  }
  const data = req.body;
  if (!data || typeof data !== 'object' || Array.isArray(data) || JSON.stringify(data).length > 8192) {
    return res.status(400).json({error: 'Invalid request'});
  }
  try {
    const minute = Math.floor(Date.now() / 60000);
    const limit = ref('request_limits', digest(uid));
    await db.runTransaction(async tx => {
      const previous = await read(tx, limit);
      const count = previous?.minute === minute ? previous.count + 1 : 1;
      if (count > 45) fail('Try again in a minute', 429);
      tx.set(limit, {minute, count});
    });
    const result = await db.runTransaction(async tx => {
      const sessionRef = ref('sessions', uid);
      const session = await read(tx, sessionRef);
      if (session?.role === 'revoked') fail('Session revoked', 403);
      if (data.op === 'register') {
        if (session) fail('Session already assigned', 409);
        const dealer = randomUUID();
        const recovery = secret();
        tx.create(ref('dealers', dealer), {phone: phone(data.phone), uid, shop: '', upi: ''});
        tx.create(ref('recovery_credentials', digest(recovery)), {dealer});
        tx.create(sessionRef, {role: 'dealer', dealer});
        audit(tx, dealer, 'register');
        return {dealer, recovery};
      }
      if (data.op === 'restore') {
        if (session) fail('Use a fresh session', 409);
        const oldKey = ref('recovery_credentials', digest(required(data.key, /^[\w-]{43}$/)));
        const credential = await read(tx, oldKey);
        if (!credential) fail('Invalid recovery key', 403);
        const {dealer} = credential;
        const profile = ref('dealers', dealer);
        const old = await read(tx, profile);
        const recovery = secret();
        tx.set(ref('sessions', old.uid), {role: 'revoked'});
        tx.create(sessionRef, {role: 'dealer', dealer});
        tx.update(profile, {uid});
        tx.delete(oldKey);
        tx.create(ref('recovery_credentials', digest(recovery)), {dealer});
        audit(tx, dealer, 'restore');
        return {dealer, recovery};
      }
      if (data.op === 'enroll') {
        if (session) fail('Session already assigned', 409);
        const tokenRef = ref('enrollment_tokens', digest(required(data.token, /^[\w-]{43}$/)));
        const token = await read(tx, tokenRef);
        if (!token || token.used || token.expires < Date.now()) fail('Enrollment expired or used', 403);
        const deviceRef = ref('devices', token.customer);
        if (await read(tx, deviceRef)) fail('Device already enrolled', 409);
        const device = {
          brand: required(data.brand, /^.{1,64}$/u), model: required(data.model, /^.{1,80}$/u),
          android: required(data.android, /^.{1,30}$/u), version: required(data.version, /^.{1,30}$/u),
          lastSync: Date.now()
        };
        tx.create(deviceRef, {...device, uid, dealer: token.dealer});
        tx.create(sessionRef, {role: 'customer', dealer: token.dealer, customer: token.customer});
        tx.update(tokenRef, {used: true});
        tx.update(ref('customers', token.customer), {device});
        audit(tx, token.dealer, 'enroll', token.customer);
        return {customer: token.customer};
      }
      if (!session) fail('Enroll or register first', 403);
      const {dealer, role} = session;
      const dealerRef = ref('dealers', dealer);
      const profile = await read(tx, dealerRef);
      const contact = {shop: profile.shop, phone: profile.phone, upi: profile.upi};
      if (role === 'dealer' && profile.uid !== uid) fail('Session revoked', 403);
      if (data.op === 'me') return {role, dealer, ...contact};
      if (role === 'dealer' && data.op === 'settings') {
        const shop = required(data.shop, /^.{0,70}$/u);
        const upi = required(data.upi, /^(?:[\w.-]{2,60}@[\w.-]{2,40})?$/);
        tx.update(dealerRef, {shop, upi});
        audit(tx, dealer, 'settings');
        return {shop, upi};
      }
      if (role === 'dealer' && data.op === 'list') {
        const customers = await tx.get(db.collection('customers').where('dealer', '==', dealer));
        const receipts = await tx.get(db.collection('payments').where('dealer', '==', dealer));
        const date = today();
        let todayCollection = 0;
        let monthlyCollection = 0;
        for (const receipt of receipts.docs) {
          const payment = receipt.data();
          if (payment.date === date) todayCollection += payment.amount;
          if (payment.date?.startsWith(date.slice(0, 7))) monthlyCollection += payment.amount;
        }
        return {customers: customers.docs.map(doc => summary(doc.data())), todayCollection, monthlyCollection};
      }
      if (role === 'dealer' && ['preview', 'create'].includes(data.op)) {
        let plan;
        try { plan = schedule(data); } catch (e) { fail(e.message); }
        if (data.op === 'preview') return {plan};
        if (data.consent !== true) fail('Customer consent required');
        const customer = id(data.request);
        const customerRef = ref('customers', customer);
        const existing = await read(tx, customerRef);
        if (existing) {
          if (existing.dealer !== dealer) fail('Customer unavailable', 404);
          return {customer};
        }
        const name = required(data.name?.trim(), /^.{1,80}$/u);
        const imei = required(data.imei, /^\d{15}$/);
        const terms = Object.fromEntries(['price', 'down', 'rate', 'months', 'first', 'type', 'grace'].map(key => [key, data[key]]));
        tx.create(customerRef, {customer, dealer, name, phone: phone(data.phone), imei, terms, plan, paid: 0});
        tx.create(ref('finance_agreements', customer), {dealer, terms, version: 1});
        tx.create(ref('emi_schedules', customer), {dealer, rows: plan.rows});
        tx.create(ref('customer_consents', customer), {dealer, version: 1, recordedBy: uid, at: FieldValue.serverTimestamp()});
        audit(tx, dealer, 'create', customer);
        return {customer};
      }
      const customer = role === 'customer' ? session.customer : id(data.customer);
      const customerRef = ref('customers', customer);
      const record = await read(tx, customerRef);
      if (!record || record.dealer !== dealer) fail('Customer unavailable', 404);
      if (data.op === 'detail') {
        const payments = await tx.get(db.collection('payments').where('customer', '==', customer));
        const disputes = await tx.get(db.collection('notifications').where('customer', '==', customer));
        let result = summary(record);
        if (role === 'customer') {
          const lastSync = Date.now();
          tx.update(ref('devices', customer), {lastSync});
          tx.update(customerRef, {'device.lastSync': lastSync});
          const {imei, phone: customerPhone, ...publicRecord} = result;
          result = {...publicRecord, device: {...publicRecord.device, lastSync}};
        }
        return {...result, contact, disputes: disputes.docs.map(doc => {
          const {note, at} = doc.data();
          return {note, at};
        }), payments: payments.docs.map(doc => doc.data()).sort((a, b) => b.time - a.time)};
      }
      if (data.op === 'dispute') {
        const note = required(data.note?.trim(), /^.{1,400}$/u);
        tx.create(db.collection('notifications').doc(), {dealer, customer, kind: 'dispute', note, at: Date.now()});
        audit(tx, dealer, 'dispute', customer);
        return {};
      }
      if (role !== 'dealer') fail('Dealer authorization required', 403);
      if (data.op === 'qr') {
        if (record.device) fail('Already enrolled', 409);
        const {url, hash} = await customerApk();
        const token = secret();
        const expires = Date.now() + 600000;
        if (record.tokenHash) tx.delete(ref('enrollment_tokens', record.tokenHash));
        tx.create(ref('enrollment_tokens', digest(token)), {customer, dealer, expires, used: false});
        tx.update(customerRef, {tokenHash: digest(token)});
        return {expires, payload: {
          'android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME': 'com.rdx.lock.customer/com.rdx.lock.customer.AdminReceiver',
          'android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION': url,
          'android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM': hash,
          'android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE': {token}
        }};
      }
      if (data.op === 'reverse-payment') {
        const originalId = id(data.payment);
        const receipt = await read(tx, ref('payments', originalId));
        if (!receipt || receipt.customer !== customer || receipt.dealer !== dealer || receipt.amount <= 0) {
          fail('Original receipt unavailable', 404);
        }
        const correctionRef = ref('payments', 'reversal-' + originalId);
        const existing = await read(tx, correctionRef);
        if (existing) return existing;
        const reason = required(data.reason?.trim(), /^.{4,200}$/u);
        if (record.paid < receipt.amount) fail('Correction requires manual review', 409);
        const adjustment = {request: correctionRef.id, original: originalId, dealer, customer,
          amount: -receipt.amount, method: receipt.method, reason, time: Date.now(), date: today()};
        tx.create(correctionRef, adjustment);
        tx.update(customerRef, {paid: record.paid - receipt.amount});
        audit(tx, dealer, 'reverse-payment', customer);
        return adjustment;
      }
      if (data.op === 'pay') {
        const request = id(data.request);
        const paymentRef = ref('payments', request);
        const previous = await read(tx, paymentRef);
        if (previous) {
          if (previous.customer !== customer || previous.amount !== data.amount || previous.method !== data.method) fail('Payment request already used', 409);
          return previous;
        }
        const {amount} = data;
        const method = required(data.method, /^(Cash|UPI|Bank Transfer)$/);
        if (!Number.isSafeInteger(amount) || amount < 1 || amount > record.plan.total - record.paid) fail('Amount exceeds balance or is invalid');
        if (data.confirmed !== true) fail('Confirm funds were received');
        const payment = {request, dealer, customer, amount, method, time: Date.now(), date: today()};
        tx.create(paymentRef, payment);
        tx.update(customerRef, {paid: record.paid + amount});
        audit(tx, dealer, 'pay', customer);
        return payment;
      }
      fail('Operation unavailable', 404);
    });
    res.json(result);
  } catch (e) {
    if (!e.status) console.error('RDX operation failed', e.code ?? e.name);
    res.status(e.status ?? 500).json({error: e.status ? e.message : 'Service unavailable'});
  }
}

export const rdx = onRequest({region: 'asia-south1', maxInstances: 5}, handleRdx);
