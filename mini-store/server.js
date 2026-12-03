const http = require('http'), fs = require('fs'), path = require('path');
const PORT = process.env.PORT || 3000;
const PUB = path.join(__dirname, 'public');

const PRODUCTS = [
  [1,'Wireless Mouse','electronics',19.99,25,4.5],[2,'Mechanical Keyboard','electronics',79.0,10,4.7],
  [3,'USB-C Hub','electronics',34.5,0,4.1],[4,'Noise Cancelling Headphones','electronics',129.99,6,4.8],
  [5,'Running Shoes','fashion',64.0,18,4.3],[6,'Denim Jacket','fashion',89.9,7,4.0],
  [7,'Cotton T-Shirt','fashion',12.5,50,3.9],[8,'Coffee Maker','home',49.99,12,4.4],
  [9,'Desk Lamp','home',22.0,30,4.2],[10,'Yoga Mat','sports',18.75,40,4.6],
  [11,'Water Bottle','sports',9.99,100,4.5],[12,'Paperback Novel','books',7.49,60,4.1]
].map(([id,name,category,price,stock,rating]) => ({ id, name, category, price, stock, rating }));

const crypto = require('crypto');
const { DatabaseSync } = require('node:sqlite');
const sql = new DatabaseSync(path.join(__dirname, 'store.db'));
sql.exec(`CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT UNIQUE NOT NULL, email TEXT UNIQUE NOT NULL, phone TEXT NOT NULL,
  password_hash TEXT NOT NULL, client_id TEXT UNIQUE, client_secret TEXT,
  locked INTEGER DEFAULT 0, slow INTEGER DEFAULT 0, seeded INTEGER DEFAULT 0,
  created_at TEXT DEFAULT CURRENT_TIMESTAMP)`);

const cols = sql.prepare('PRAGMA table_info(users)').all().map(c => c.name);
if (!cols.includes('client_id')) sql.exec('ALTER TABLE users ADD COLUMN client_id TEXT');
if (!cols.includes('client_secret')) sql.exec('ALTER TABLE users ADD COLUMN client_secret TEXT');
sql.exec('CREATE UNIQUE INDEX IF NOT EXISTS idx_users_client_id ON users(client_id)');

const hashPw = pw => { const salt = crypto.randomBytes(16).toString('hex'); return salt + ':' + crypto.scryptSync(pw, salt, 32).toString('hex'); };
const checkPw = (pw, stored) => { const [salt, h] = stored.split(':'); return crypto.timingSafeEqual(Buffer.from(h, 'hex'), crypto.scryptSync(pw, salt, 32)); };
const genClientId = () => 'cid_' + crypto.randomBytes(12).toString('hex');
const genClientSecret = () => 'csec_' + crypto.randomBytes(24).toString('hex');

function ensureCredentialsForAllUsers() {
  const rows = sql.prepare('SELECT id, client_id, client_secret FROM users').all();
  const upd = sql.prepare('UPDATE users SET client_id = ?, client_secret = ? WHERE id = ?');
  for (const r of rows) {
    if (!r.client_id || !r.client_secret) {
      upd.run(r.client_id || genClientId(), r.client_secret || genClientSecret(), r.id);
    }
  }
}

function seedUsers() {
  sql.exec('DELETE FROM users');
  const ins = sql.prepare('INSERT INTO users (username, email, phone, password_hash, client_id, client_secret, locked, slow, seeded) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)');
  ins.run('standard_user', 'standard_user@gmail.com', '9876543210', hashPw('Secret@123'), genClientId(), genClientSecret(), 0, 0);
  ins.run('locked_user', 'locked_user@gmail.com', '9876543211', hashPw('Secret@123'), genClientId(), genClientSecret(), 1, 0);
  ins.run('slow_user', 'slow_user@gmail.com', '9876543212', hashPw('Secret@123'), genClientId(), genClientSecret(), 0, 1);
}
if (!sql.prepare('SELECT 1 FROM users WHERE seeded = 1').get()) seedUsers();
ensureCredentialsForAllUsers();

let db, sessions = {}, resetTokens = {}, oauthTokens = {};
const reset = () => { db = { carts: {}, wishlists: {}, orders: {}, seq: 1000 }; sessions = {}; resetTokens = {}; oauthTokens = {}; seedUsers(); };
db = { carts: {}, wishlists: {}, orders: {}, seq: 1000 };

const EMAIL_RE = /^[a-z0-9._%+-]+@gmail\.com$/i;
const emailError = v => !v ? 'Email is required' : !EMAIL_RE.test(v) ? 'Enter a valid @gmail.com address' : '';
const phoneError = v => !v ? 'Phone number is required' : !/^\d{10}$/.test(v) ? 'Phone number must be exactly 10 digits' : '';
const passwordError = v => !v ? 'Password is required' : v.length < 8 ? 'Password must be at least 8 characters'
  : (!/[A-Za-z]/.test(v) || !/\d/.test(v)) ? 'Password must contain a letter and a number' : '';
const clean = o => Object.fromEntries(Object.entries(o).filter(([, v]) => v));

const sleep = ms => new Promise(r => setTimeout(r, ms));
const send = (res, code, obj) => { res.writeHead(code, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(obj)); };
const readBody = req => new Promise(r => { let b = ''; req.on('data', c => b += c); req.on('end', () => { try { r(JSON.parse(b || '{}')); } catch { r({}); } }); });
const money = n => Math.round(n * 100) / 100;

function cartView(u) {
  const items = (db.carts[u] || []).map(i => ({ ...PRODUCTS.find(p => p.id === i.id), qty: i.qty }));
  const subtotal = money(items.reduce((s, i) => s + i.price * i.qty, 0));
  return { items, count: items.reduce((s, i) => s + i.qty, 0), subtotal };
}

function wishlistView(u) {
  const ids = db.wishlists[u] || [];
  const items = ids.map(id => PRODUCTS.find(p => p.id === id)).filter(Boolean);
  return { items, count: items.length };
}

function validate(b) {
  const e = {};
  if (!b.fullName || b.fullName.trim().length < 3) e.fullName = 'Full name must be at least 3 characters';
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(b.email || '')) e.email = 'Enter a valid email address';
  if (!b.address || b.address.trim().length < 5) e.address = 'Address is required';
  if (!b.city || !b.city.trim()) e.city = 'City is required';
  if (!/^\d{5,6}$/.test(b.zip || '')) e.zip = 'ZIP must be 5 or 6 digits';
  if (!/^\d{16}$/.test((b.cardNumber || '').replace(/\s/g, ''))) e.cardNumber = 'Card number must be 16 digits';
  const m = /^(\d{2})\/(\d{2})$/.exec(b.expiry || '');
  if (!m || +m[1] < 1 || +m[1] > 12) e.expiry = 'Expiry must be MM/YY';
  if (!/^\d{3}$/.test(b.cvv || '')) e.cvv = 'CVV must be 3 digits';
  if (!b.terms) e.terms = 'You must accept the terms';
  return e;
}

function resolveAuthUser(req) {
  const rawAuth = String(req.headers.authorization || '').trim();
  if (!rawAuth) return null;
  const bearerMatch = /^Bearer\s+(.+)$/i.exec(rawAuth);
  const candidate = bearerMatch ? bearerMatch[1].trim() : rawAuth;

  if (sessions[rawAuth]) return sessions[rawAuth];
  if (sessions[candidate]) return sessions[candidate];

  const ot = oauthTokens[candidate];
  if (ot) {
    if (ot.exp && ot.exp < Date.now()) {
      delete oauthTokens[candidate];
      return null;
    }
    return ot.username;
  }
  return null;
}

function listProductsFiltered(url) {
  const q = (url.searchParams.get('q') || '').toLowerCase();
  const cat = (url.searchParams.get('category') || '').trim().toLowerCase();
  const sort = (url.searchParams.get('sort') || '').trim().toLowerCase();
  let list = PRODUCTS.filter(p =>
    p.name.toLowerCase().includes(q) &&
    (!cat || p.category.toLowerCase() === cat)
  );
  if (sort === 'price-asc') list.sort((a, b) => a.price - b.price);
  else if (sort === 'price-desc') list.sort((a, b) => b.price - a.price);
  else if (sort === 'rating') list.sort((a, b) => b.rating - a.rating);
  else if (sort === 'name-asc') list.sort((a, b) => a.name.localeCompare(b.name));
  else if (sort === 'name-desc') list.sort((a, b) => b.name.localeCompare(a.name));
  const categories = [...new Set(PRODUCTS.map(p => p.category))];
  const sortOptions = ['default', 'price-asc', 'price-desc', 'rating', 'name-asc', 'name-desc'];
  return { products: list, categories, sortOptions };
}

function generateNewCredentialsForUser(userId) {
  const clientId = genClientId();
  const clientSecret = genClientSecret();
  sql.prepare('UPDATE users SET client_id = ?, client_secret = ? WHERE id = ?').run(clientId, clientSecret, userId);
  return { client_id: clientId, client_secret: clientSecret };
}

async function handleOAuthToken(req, res) {
  const b = await readBody(req);
  const clientId = String(b.client_id || b.clientId || '').trim();
  const clientSecret = String(b.client_secret || b.clientSecret || '').trim();
  if (!clientId || !clientSecret) {
    return send(res, 401, { error: 'Unauthorized: client_id and client_secret are required' });
  }
  const u = sql.prepare('SELECT * FROM users WHERE client_id = ? AND client_secret = ?').get(clientId, clientSecret);
  if (!u) {
    return send(res, 401, { error: 'Unauthorized: invalid client_id or client_secret' });
  }
  if (u.locked) {
    return send(res, 403, { error: 'This account has been locked out' });
  }
  if (u.slow) await sleep(3000);
  // Generate a fresh, unique token per request bound to this user account
  const accessToken = 'tok_' + crypto.randomBytes(24).toString('hex');
  const expiresIn = 3600;
  oauthTokens[accessToken] = { username: u.username, userId: u.id, clientId: u.client_id, exp: Date.now() + expiresIn * 1000 };
  return send(res, 200, {
    access_token: accessToken,
    token: accessToken,
    token_type: 'Bearer',
    expires_in: expiresIn,
    username: u.username,
    client_id: u.client_id
  });
}

async function api(req, res, url) {
  const route = req.method + ' ' + url.pathname;
  if (route === 'POST /api/reset') { reset(); return send(res, 200, { ok: true }); }
  if (route === 'POST /api/tokens') { return handleOAuthToken(req, res); }
  if (route === 'POST /api/register') {
    const b = await readBody(req), email = String(b.email || '').trim().toLowerCase(), phone = String(b.phone || '').trim(), password = String(b.password || '');
    const errors = clean({ email: emailError(email), phone: phoneError(phone), password: passwordError(password),
      confirmPassword: password !== String(b.confirmPassword || '') ? 'Passwords do not match' : '' });
    if (Object.keys(errors).length) return send(res, 422, { error: 'Please fix the highlighted fields', errors });
    if (sql.prepare('SELECT 1 FROM users WHERE email = ?').get(email)) return send(res, 409, { error: 'Account already exists', errors: { email: 'This email is already registered' } });
    await sleep(500);
    const clientId = genClientId();
    const clientSecret = genClientSecret();
    const info = sql.prepare('INSERT INTO users (username, email, phone, password_hash, client_id, client_secret) VALUES (?, ?, ?, ?, ?, ?)').run(email, email, phone, hashPw(password), clientId, clientSecret);
    return send(res, 201, {
      ok: true,
      id: info.lastInsertRowid,
      username: email,
      email,
      phone,
      client_id: clientId,
      client_secret: clientSecret,
      token_endpoint: 'http://localhost:' + PORT + '/tokens',
      api_token_feature: { profile_route: '#/profile', generate_endpoint: '/api/profile/api-token' }
    });
  }
  if (route === 'POST /api/login') {
    const { username, password } = await readBody(req), id = String(username || '').trim().toLowerCase();
    if (!id || !password) return send(res, 400, { error: 'Username/email and password are required' });
    const u = sql.prepare('SELECT * FROM users WHERE username = ? OR email = ?').get(id, id);
    if (!u || !checkPw(String(password), u.password_hash)) return send(res, 401, { error: 'Invalid username or password' });
    if (u.locked) return send(res, 403, { error: 'This account has been locked out' });
    if (u.slow) await sleep(3000);
    const token = Math.random().toString(36).slice(2);
    sessions[token] = u.username;
    return send(res, 200, { token, username: u.username, client_id: u.client_id, client_secret: u.client_secret });
  }
  if (route === 'POST /api/forgot-password') {
    const b = await readBody(req), email = String(b.email || '').trim().toLowerCase(), phone = String(b.phone || '').trim();
    const errors = clean({ email: emailError(email), phone: phoneError(phone) });
    if (Object.keys(errors).length) return send(res, 422, { error: 'Please fix the highlighted fields', errors });
    await sleep(500);
    const u = sql.prepare('SELECT id FROM users WHERE email = ? AND phone = ?').get(email, phone);
    if (!u) return send(res, 404, { error: 'Email and phone number do not match our records' });
    const resetToken = crypto.randomBytes(16).toString('hex');
    resetTokens[resetToken] = { id: u.id, exp: Date.now() + 10 * 60 * 1000 };
    return send(res, 200, { resetToken });
  }
  if (route === 'PUT /api/password') {
    const b = await readBody(req), t = resetTokens[b.resetToken];
    if (!t || t.exp < Date.now()) return send(res, 400, { error: 'Reset session expired. Please start again.' });
    const pwErr = passwordError(String(b.newPassword || ''));
    if (pwErr) return send(res, 422, { error: pwErr, errors: { newPassword: pwErr } });
    sql.prepare('UPDATE users SET password_hash = ? WHERE id = ?').run(hashPw(b.newPassword), t.id);
    delete resetTokens[b.resetToken];
    return send(res, 200, { ok: true });
  }

  // API-only DELETE endpoint for registered user by email and phone number (no UI trigger)
  if (route === 'DELETE /api/users' || route === 'DELETE /api/users/delete') {
    const b = await readBody(req);
    const email = String(b.email || url.searchParams.get('email') || '').trim().toLowerCase();
    const phone = String(b.phone || url.searchParams.get('phone') || '').trim();
    if (!email || !phone) {
      return send(res, 400, { error: 'Both email and phone number are required to delete a user' });
    }
    const u = sql.prepare('SELECT * FROM users WHERE email = ? AND phone = ?').get(email, phone);
    if (!u) {
      return send(res, 404, { error: 'Registered user with matching email and phone number not found' });
    }
    sql.prepare('DELETE FROM users WHERE id = ?').run(u.id);
    delete db.carts[u.username];
    delete db.wishlists[u.username];
    delete db.orders[u.username];
    for (const [tok, uname] of Object.entries(sessions)) {
      if (uname === u.username) delete sessions[tok];
    }
    for (const [tok, info] of Object.entries(oauthTokens)) {
      if (info.username === u.username) delete oauthTokens[tok];
    }
    return send(res, 200, { ok: true, deleted: { email: u.email, phone: u.phone, username: u.username } });
  }

  const user = resolveAuthUser(req);
  if (!user) return send(res, 401, { error: 'Unauthorized: valid authentication token required' });
  const cart = db.carts[user] = db.carts[user] || [];
  const wishlist = db.wishlists[user] = db.wishlists[user] || [];

  if (route === 'GET /api/profile') {
    const u = sql.prepare('SELECT id, username, email, phone, client_id, client_secret, created_at FROM users WHERE username = ?').get(user);
    if (!u) return send(res, 404, { error: 'User not found' });
    return send(res, 200, {
      user: u,
      cartCount: cartView(user).count,
      wishlistCount: wishlistView(user).count,
      ordersCount: (db.orders[user] || []).length
    });
  }

  if (route === 'POST /api/profile/api-token' || route === 'POST /api/profile/token') {
    const u = sql.prepare('SELECT id, username, email, phone FROM users WHERE username = ?').get(user);
    if (!u) return send(res, 404, { error: 'User not found' });
    const creds = generateNewCredentialsForUser(u.id);
    return send(res, 200, {
      ok: true,
      username: u.username,
      client_id: creds.client_id,
      client_secret: creds.client_secret,
      token_endpoint: 'http://localhost:' + PORT + '/tokens'
    });
  }

  if (route === 'POST /api/logout') {
    const rawAuth = String(req.headers.authorization || '').trim();
    const bearerMatch = /^Bearer\s+(.+)$/i.exec(rawAuth);
    const candidate = bearerMatch ? bearerMatch[1].trim() : rawAuth;
    delete sessions[rawAuth];
    delete sessions[candidate];
    delete oauthTokens[candidate];
    return send(res, 200, { ok: true });
  }
  if (route === 'GET /api/products') {
    await sleep(600 + Math.random() * 600);
    return send(res, 200, listProductsFiltered(url));
  }
  if (route === 'GET /api/wishlist') {
    return send(res, 200, wishlistView(user));
  }
  if (route === 'POST /api/wishlist') {
    const b = await readBody(req);
    const id = Number(b.id ?? b.productId ?? b.product_id);
    if (!id) return send(res, 400, { error: 'Product id is required' });
    const p = PRODUCTS.find(item => item.id === id);
    if (!p) return send(res, 404, { error: 'Product not found' });
    if (!wishlist.includes(id)) wishlist.push(id);
    return send(res, 200, wishlistView(user));
  }
  const wm = /^\/api\/wishlist\/(\d+)$/.exec(url.pathname);
  if (wm && req.method === 'PUT') {
    const id = Number(wm[1]);
    const p = PRODUCTS.find(item => item.id === id);
    if (!p) return send(res, 404, { error: 'Product not found' });
    if (!wishlist.includes(id)) wishlist.push(id);
    return send(res, 200, wishlistView(user));
  }
  if (wm && req.method === 'DELETE') {
    const id = Number(wm[1]);
    db.wishlists[user] = wishlist.filter(itemId => itemId !== id);
    return send(res, 200, wishlistView(user));
  }
  if (route === 'GET /api/cart') return send(res, 200, cartView(user));
  if (route === 'POST /api/cart') {
    const { id } = await readBody(req), p = PRODUCTS.find(p => p.id === id);
    if (!p) return send(res, 404, { error: 'Product not found' });
    const line = cart.find(i => i.id === id);
    if ((line ? line.qty : 0) + 1 > p.stock) return send(res, 409, { error: `Only ${p.stock} left in stock` });
    line ? line.qty++ : cart.push({ id, qty: 1 });
    return send(res, 200, cartView(user));
  }
  const m = /^\/api\/cart\/(\d+)$/.exec(url.pathname);
  if (m && req.method === 'PATCH') {
    const id = +m[1], { qty } = await readBody(req), p = PRODUCTS.find(p => p.id === id), line = cart.find(i => i.id === id);
    if (!line) return send(res, 404, { error: 'Item not in cart' });
    if (qty < 1) return send(res, 400, { error: 'Quantity must be at least 1' });
    if (qty > p.stock) return send(res, 409, { error: `Only ${p.stock} left in stock` });
    line.qty = qty; return send(res, 200, cartView(user));
  }
  if (m && req.method === 'DELETE') { db.carts[user] = cart.filter(i => i.id !== +m[1]); return send(res, 200, cartView(user)); }
  if (route === 'POST /api/checkout') {
    const b = await readBody(req), view = cartView(user);
    if (!view.items.length) return send(res, 400, { error: 'Your cart is empty' });
    const errors = validate(b);
    if (Object.keys(errors).length) return send(res, 422, { error: 'Please fix the highlighted fields', errors });
    await sleep(1200);
    let discount = 0;
    if ((b.coupon || '').toUpperCase() === 'SAVE10') discount = money(view.subtotal * 0.1);
    else if (b.coupon) return send(res, 422, { error: 'Invalid coupon', errors: { coupon: 'Coupon is not valid (try SAVE10)' } });
    const shipping = view.subtotal >= 100 ? 0 : 5.99;
    const order = { id: 'ORD-' + (++db.seq), date: new Date().toISOString(), items: view.items, subtotal: view.subtotal, discount, shipping,
      total: money(view.subtotal - discount + shipping), status: 'Confirmed', customer: b.fullName, email: b.email };
    (db.orders[user] = db.orders[user] || []).unshift(order);
    db.carts[user] = [];
    return send(res, 201, order);
  }
  if (route === 'GET /api/orders') { await sleep(400); return send(res, 200, { orders: db.orders[user] || [] }); }
  send(res, 404, { error: 'Not found' });
}

const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css' };
http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost');
  if (url.pathname === '/tokens' || url.pathname === '/api/tokens') {
    if (req.method === 'POST') {
      return handleOAuthToken(req, res).catch(e => send(res, 500, { error: e.message }));
    }
    if (req.method === 'GET') {
      return send(res, 200, {
        endpoint: '/tokens',
        method: 'POST',
        description: 'Exchanges per-user client_id and client_secret generated from Profile -> API Token for a unique user-bound access token.',
        required_fields: ['client_id', 'client_secret']
      });
    }
  }
  if (req.method === 'GET' && url.pathname === '/products') {
    const user = resolveAuthUser(req);
    if (!user) return send(res, 401, { error: 'Unauthorized: valid authentication token required' });
    return send(res, 200, listProductsFiltered(url));
  }
  if (url.pathname === '/wishlist' || /^\/wishlist\/\d+$/.test(url.pathname)) {
    const user = resolveAuthUser(req);
    if (!user) return send(res, 401, { error: 'Unauthorized: valid authentication token required' });
    const wishlist = db.wishlists[user] = db.wishlists[user] || [];
    if (req.method === 'GET' && url.pathname === '/wishlist') {
      return send(res, 200, wishlistView(user));
    }
    if (req.method === 'POST' && url.pathname === '/wishlist') {
      return readBody(req).then(b => {
        const id = Number(b.id ?? b.productId ?? b.product_id);
        if (!id) return send(res, 400, { error: 'Product id is required' });
        const p = PRODUCTS.find(item => item.id === id);
        if (!p) return send(res, 404, { error: 'Product not found' });
        if (!wishlist.includes(id)) wishlist.push(id);
        return send(res, 200, wishlistView(user));
      });
    }
    const wmTop = /^\/wishlist\/(\d+)$/.exec(url.pathname);
    if (wmTop && req.method === 'PUT') {
      const id = Number(wmTop[1]);
      const p = PRODUCTS.find(item => item.id === id);
      if (!p) return send(res, 404, { error: 'Product not found' });
      if (!wishlist.includes(id)) wishlist.push(id);
      return send(res, 200, wishlistView(user));
    }
    if (wmTop && req.method === 'DELETE') {
      const id = Number(wmTop[1]);
      db.wishlists[user] = wishlist.filter(itemId => itemId !== id);
      return send(res, 200, wishlistView(user));
    }
  }
  if (req.method === 'DELETE' && (url.pathname === '/users' || url.pathname === '/users/delete')) {
    return readBody(req).then(b => {
      const email = String(b.email || url.searchParams.get('email') || '').trim().toLowerCase();
      const phone = String(b.phone || url.searchParams.get('phone') || '').trim();
      if (!email || !phone) {
        return send(res, 400, { error: 'Both email and phone number are required to delete a user' });
      }
      const u = sql.prepare('SELECT * FROM users WHERE email = ? AND phone = ?').get(email, phone);
      if (!u) {
        return send(res, 404, { error: 'Registered user with matching email and phone number not found' });
      }
      sql.prepare('DELETE FROM users WHERE id = ?').run(u.id);
      delete db.carts[u.username];
      delete db.wishlists[u.username];
      delete db.orders[u.username];
      for (const [tok, uname] of Object.entries(sessions)) {
        if (uname === u.username) delete sessions[tok];
      }
      for (const [tok, info] of Object.entries(oauthTokens)) {
        if (info.username === u.username) delete oauthTokens[tok];
      }
      return send(res, 200, { ok: true, deleted: { email: u.email, phone: u.phone, username: u.username } });
    });
  }
  if (url.pathname.startsWith('/api/')) return api(req, res, url).catch(e => send(res, 500, { error: e.message }));
  const file = path.join(PUB, url.pathname === '/' ? 'index.html' : path.normalize(url.pathname));
  if (!file.startsWith(PUB)) { res.writeHead(403); return res.end(); }
  fs.readFile(file, (err, data) => {
    if (err) { res.writeHead(404); return res.end('Not found'); }
    res.writeHead(200, { 'Content-Type': TYPES[path.extname(file)] || 'text/plain' }); res.end(data);
  });
}).listen(PORT, () => console.log(`Mini Store running at http://localhost:${PORT}`));
