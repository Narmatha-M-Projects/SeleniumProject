const $ = s => document.querySelector(s);
const app = $('#app');
let token = localStorage.getItem('token'), username = localStorage.getItem('username'), cartCount = 0, wishlistCount = 0, cartQtyById = {};
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const money = n => '$' + Number(n).toFixed(2);

async function api(p, o = {}) {
  const r = await fetch('/api' + p, { method: o.method || 'GET', headers: { 'Content-Type': 'application/json', Authorization: token || '' }, body: o.body ? JSON.stringify(o.body) : undefined });
  const data = await r.json().catch(() => ({}));
  if (r.status === 401 && token) { clearSession(); location.hash = '#/login'; }
  return { ok: r.ok, status: r.status, data };
}
function toast(msg, type = 'info') {
  const t = document.createElement('div');
  t.className = 'toast ' + type; t.setAttribute('data-testid', 'toast'); t.textContent = msg;
  $('#toasts').append(t); setTimeout(() => t.remove(), 3000);
}
function clearSession() { token = username = null; localStorage.removeItem('token'); localStorage.removeItem('username'); cartCount = 0; wishlistCount = 0; cartQtyById = {}; }
function confirmModal(text, onYes) {
  $('#modal-root').innerHTML = `<div class="overlay" data-testid="modal-overlay"><div class="modal" role="dialog" data-testid="confirm-modal">
    <p data-testid="modal-text">${esc(text)}</p><div class="row">
    <button class="secondary" data-testid="modal-cancel">Cancel</button><button class="danger" data-testid="modal-confirm">Remove</button></div></div></div>`;
  $('[data-testid=modal-cancel]').onclick = () => $('#modal-root').innerHTML = '';
  $('[data-testid=modal-confirm]').onclick = () => { $('#modal-root').innerHTML = ''; onYes(); };
}
function renderNav() {
  $('#nav').innerHTML = `<span class="brand" data-testid="brand">Mini Store</span>` + (token ? `
    <a href="#/products" data-testid="nav-products">Products</a>
    <a href="#/wishlist" data-testid="nav-wishlist">Wishlist <span class="badge" data-testid="wishlist-count">${wishlistCount}</span></a>
    <a href="#/cart" data-testid="nav-cart">Cart <span class="badge" data-testid="cart-count">${cartCount}</span></a>
    <a href="#/orders" data-testid="nav-orders">Orders</a>
    <a href="#/profile" data-testid="nav-profile">Profile</a>
    <span data-testid="nav-user">${esc(username)}</span>
    <button class="secondary" data-testid="logout-button" id="logout">Logout</button>` : '');
  const lo = $('#logout');
  if (lo) lo.onclick = async () => { await api('/logout', { method: 'POST' }); clearSession(); location.hash = '#/login'; route(); };
}
function setCount(n) { cartCount = n; const b = $('[data-testid=cart-count]'); if (b) b.textContent = n; }
function setCartData(cart) {
  cartQtyById = Object.fromEntries(cart.items.map(item => [item.id, item.qty]));
  setCount(cart.count);
}
function setWishlistCount(n) { wishlistCount = n; const b = $('[data-testid=wishlist-count]'); if (b) b.textContent = n; }

const RULES = {
  email: v => !v ? 'Email is required' : !/^[a-z0-9._%+-]+@gmail\.com$/i.test(v) ? 'Enter a valid @gmail.com address' : '',
  phone: v => !v ? 'Phone number is required' : !/^\d{10}$/.test(v) ? 'Phone number must be exactly 10 digits' : '',
  password: v => !v ? 'Password is required' : v.length < 8 ? 'Password must be at least 8 characters' : (!/[A-Za-z]/.test(v) || !/\d/.test(v)) ? 'Password must contain a letter and a number' : ''
};
function field(id, label, { type = 'text', ph = '', toggle = false } = {}) {
  return `<div class="field"><label for="${id}">${label}</label><div class="pwrap">
    <input id="${id}" type="${type}" placeholder="${ph}" data-testid="${id}-input" autocomplete="off">
    ${toggle ? `<button type="button" class="secondary toggle" data-testid="${id}-toggle" data-target="${id}">Show</button>` : ''}</div>
    <div class="error" data-testid="error-${id}"></div></div>`;
}
function wireForm(rules, btn) {
  const touched = {};
  const check = (showAll) => {
    let ok = true;
    for (const id in rules) {
      const err = rules[id]($('#' + id).value), show = showAll || touched[id];
      if (err) ok = false;
      $(`[data-testid=error-${id}]`).textContent = show ? err : '';
      $('#' + id).classList.toggle('invalid', !!(show && err));
    }
    btn.disabled = !ok; return ok;
  };
  for (const id in rules) ['input', 'blur'].forEach(ev => $('#' + id).addEventListener(ev, () => { touched[id] = true; check(false); }));
  document.querySelectorAll('.toggle').forEach(b => b.onclick = () => {
    const i = $('#' + b.dataset.target), hide = i.type === 'text'; i.type = hide ? 'password' : 'text'; b.textContent = hide ? 'Show' : 'Hide';
  });
  check(false); return check;
}
function showServerErrors(errors = {}) {
  for (const [k, v] of Object.entries(errors)) { const e = $(`[data-testid=error-${k}]`); if (e) { e.textContent = v; $('#' + k).classList.add('invalid'); } }
}
function strength(v) {
  const n = (v.length >= 8) + /[A-Za-z]/.test(v) + /\d/.test(v) + /[^A-Za-z0-9]/.test(v) + (v.length >= 12);
  return !v ? '' : n <= 2 ? 'Weak' : n <= 4 ? 'Medium' : 'Strong';
}
const flash = () => { const m = sessionStorage.getItem('flash'); sessionStorage.removeItem('flash'); return m ? `<div class="alert success" data-testid="flash-message">${esc(m)}</div>` : ''; };
function busy(btn, on, label) { btn.dataset.busy = on ? 1 : ''; btn.textContent = on ? label + '...' : label; if (on) btn.disabled = true; }

function loginView() {
  app.innerHTML = `<form class="card login" id="login-form" data-testid="login-form" novalidate>
    <h2>Sign in</h2>${flash()}<div id="login-error"></div>
    ${field('username', 'Email or username', { ph: 'you@gmail.com' })}${field('password', 'Password', { type: 'password', toggle: true })}
    <button type="submit" data-testid="login-button" id="login-btn" style="width:100%">Login</button>
    <p class="links"><a href="#/forgot" data-testid="forgot-link">Forgot password?</a> <a href="#/register" data-testid="register-link">Create account</a></p>
    <p class="muted">Demo: standard_user / Secret@123</p></form>`;
  const btn = $('#login-btn');
  wireForm({ username: v => v.trim() ? '' : 'Email or username is required', password: v => v ? '' : 'Password is required' }, btn);
  $('#login-form').onsubmit = async e => {
    e.preventDefault(); $('#login-error').innerHTML = ''; busy(btn, true, 'Login');
    const r = await api('/login', { method: 'POST', body: { username: $('#username').value, password: $('#password').value } });
    busy(btn, false, 'Login'); btn.disabled = false;
    if (!r.ok) { $('#login-error').innerHTML = `<div class="alert" data-testid="login-error">${esc(r.data.error)}</div>`; return; }
    token = r.data.token; username = r.data.username; localStorage.setItem('token', token); localStorage.setItem('username', username);
    location.hash = '#/products'; route();
  };
}

function registerView() {
  app.innerHTML = `<form class="card login" id="register-form" data-testid="register-form" novalidate>
    <h2>Create account</h2><div id="register-error"></div>
    ${field('email', 'Email (@gmail.com)', { ph: 'name@gmail.com' })}${field('phone', 'Phone number', { ph: '10 digits' })}
    ${field('password', 'Password', { type: 'password', toggle: true, ph: 'min 8 chars, letter + number' })}
    <div class="muted" style="margin:-6px 0 10px">Strength: <strong data-testid="password-strength">-</strong></div>
    ${field('confirmPassword', 'Confirm password', { type: 'password', toggle: true })}
    <button type="submit" data-testid="register-button" id="register-btn" style="width:100%">Register</button>
    <p class="links"><a href="#/login" data-testid="login-link">Already have an account? Sign in</a></p></form>`;
  const btn = $('#register-btn');
  wireForm({ email: RULES.email, phone: RULES.phone, password: RULES.password,
    confirmPassword: v => !v ? 'Please confirm your password' : v !== $('#password').value ? 'Passwords do not match' : '' }, btn);
  $('#password').addEventListener('input', () => { $('[data-testid=password-strength]').textContent = strength($('#password').value) || '-'; $('#confirmPassword').dispatchEvent(new Event('input')); });
  $('#register-form').onsubmit = async e => {
    e.preventDefault(); busy(btn, true, 'Register');
    const body = {}; ['email', 'phone', 'password', 'confirmPassword'].forEach(k => body[k] = $('#' + k).value);
    const r = await api('/register', { method: 'POST', body });
    busy(btn, false, 'Register'); btn.disabled = false;
    if (!r.ok) { showServerErrors(r.data.errors); return toast(r.data.error, 'error'); }
    sessionStorage.setItem('flash', 'Account created successfully. Please sign in.'); location.hash = '#/login';
  };
}

function forgotView() {
  app.innerHTML = `<form class="card login" id="forgot-form" data-testid="forgot-form" novalidate>
    <h2>Forgot password</h2><p class="muted">Enter the email and phone number you registered with.</p><div id="forgot-error"></div>
    ${field('email', 'Email (@gmail.com)', { ph: 'name@gmail.com' })}${field('phone', 'Phone number', { ph: '10 digits' })}
    <button type="submit" data-testid="verify-button" id="verify-btn" style="width:100%">Verify</button>
    <p class="links"><a href="#/login" data-testid="back-to-login">Back to sign in</a></p></form>`;
  const btn = $('#verify-btn'); wireForm({ email: RULES.email, phone: RULES.phone }, btn);
  $('#forgot-form').onsubmit = async e => {
    e.preventDefault(); $('#forgot-error').innerHTML = ''; busy(btn, true, 'Verify');
    const r = await api('/forgot-password', { method: 'POST', body: { email: $('#email').value, phone: $('#phone').value } });
    busy(btn, false, 'Verify'); btn.disabled = false;
    if (r.status === 422) return showServerErrors(r.data.errors);
    if (!r.ok) { $('#forgot-error').innerHTML = `<div class="alert" data-testid="forgot-error">${esc(r.data.error)}</div>`; return; }
    resetStep(r.data.resetToken);
  };
}

function resetStep(resetToken) {
  app.innerHTML = `<form class="card login" id="reset-form" data-testid="reset-form" novalidate>
    <h2>Set new password</h2><div class="alert success" data-testid="verified-message">Identity verified. Choose a new password.</div><div id="reset-error"></div>
    ${field('newPassword', 'New password', { type: 'password', toggle: true, ph: 'min 8 chars, letter + number' })}
    ${field('confirmNewPassword', 'Confirm new password', { type: 'password', toggle: true })}
    <button type="submit" data-testid="reset-button" id="reset-btn" style="width:100%">Reset password</button></form>`;
  const btn = $('#reset-btn');
  wireForm({ newPassword: RULES.password, confirmNewPassword: v => !v ? 'Please confirm your password' : v !== $('#newPassword').value ? 'Passwords do not match' : '' }, btn);
  $('#newPassword').addEventListener('input', () => $('#confirmNewPassword').dispatchEvent(new Event('input')));
  $('#reset-form').onsubmit = async e => {
    e.preventDefault(); busy(btn, true, 'Reset password');
    const r = await api('/password', { method: 'PUT', body: { resetToken, newPassword: $('#newPassword').value } });
    busy(btn, false, 'Reset password'); btn.disabled = false;
    if (!r.ok) { showServerErrors(r.data.errors); $('#reset-error').innerHTML = `<div class="alert" data-testid="reset-error">${esc(r.data.error)}</div>`; return; }
    sessionStorage.setItem('flash', 'Password updated. Please sign in with your new password.'); location.hash = '#/login';
  };
}

async function profileView() {
  app.innerHTML = '<div class="spinner" data-testid="loading-spinner"></div>';
  const r = await api('/profile');
  if (!r.ok) return;
  const u = r.data.user || {};
  app.innerHTML = `<div class="panel" data-testid="profile-panel">
    <h2>User Profile</h2>
    <p><strong>Username:</strong> <span data-testid="profile-username">${esc(u.username || '')}</span></p>
    <p><strong>Email:</strong> <span data-testid="profile-email">${esc(u.email || '')}</span></p>
    <p><strong>Phone:</strong> <span data-testid="profile-phone">${esc(u.phone || '')}</span></p>
    <hr style="border:0;border-top:1px solid #eee;margin:18px 0">
    <section data-testid="api-token-section">
      <h3>API token</h3>
      <p class="muted">Generate a unique <code>client_id</code> and <code>client_secret</code> for <code>${esc(u.username || '')}</code>. Any API request authenticated with a token exchanged from these credentials at <code>http://localhost:3000/tokens</code> acts under this user account.</p>
      <button type="button" data-testid="create-token-button" id="create-token-btn">Create token</button>
      <div id="token-credentials" style="margin-top:14px">
        <p><strong>Client ID:</strong> <code data-testid="client-id-value">${esc(u.client_id || '-')}</code></p>
        <p><strong>Client Secret:</strong> <code data-testid="client-secret-value">${esc(u.client_secret || '-')}</code></p>
      </div>
    </section>
  </div>`;
  $('#create-token-btn').onclick = async () => {
    const btn = $('#create-token-btn');
    busy(btn, true, 'Create token');
    const res = await api('/profile/api-token', { method: 'POST' });
    busy(btn, false, 'Create token');
    btn.disabled = false;
    if (!res.ok) return toast(res.data.error || 'Failed to generate token credentials', 'error');
    $('[data-testid=client-id-value]').textContent = res.data.client_id;
    $('[data-testid=client-secret-value]').textContent = res.data.client_secret;
    toast('Generated new client ID and secret for ' + (res.data.username || username), 'success');
  };
}

function productsView() {
  app.innerHTML = `<h2>Products</h2><div class="filters">
    <input id="search" placeholder="Search products..." data-testid="search-input">
    <select id="category" data-testid="category-select"><option value="">All categories</option>
      ${['electronics', 'fashion', 'home', 'sports', 'books'].map(c => `<option value="${c}">${c[0].toUpperCase() + c.slice(1)}</option>`).join('')}</select>
    <select id="sort" data-testid="sort-select"><option value="">Sort: default</option><option value="price-asc">Price: low to high</option>
      <option value="price-desc">Price: high to low</option><option value="rating">Rating</option></select></div>
    <div id="results"></div>`;
  let timer, seq = 0;
  const cartRequest = api('/cart').then(c => {
    if (c.ok) setCartData(c.data);
    return c;
  });
  async function load() {
    const my = ++seq; $('#results').innerHTML = '<div class="spinner" data-testid="loading-spinner"></div>';
    const qs = new URLSearchParams({ q: $('#search').value, category: $('#category').value, sort: $('#sort').value });
    const [r] = await Promise.all([api('/products?' + qs), cartRequest]); if (my !== seq) return;
    const list = r.data.products || [];
    $('#results').innerHTML = list.length ? `<div class="grid" data-testid="product-grid">${list.map(p => {
      const inCart = cartQtyById[p.id] || 0;
      const available = Math.max(0, p.stock - inCart);
      return `
      <div class="card" data-testid="product-card" data-product-id="${p.id}">
        <h3 data-testid="product-name">${esc(p.name)}</h3><div class="muted" data-testid="product-category">${p.category}</div>
        <div class="muted">Rating: <span data-testid="product-rating">${p.rating}</span></div>
        <div class="price" data-testid="product-price">${money(p.price)}</div>
        <div class="muted" data-testid="product-stock">${available > 0 ? available + ' in stock' : 'Out of stock'}</div><br>
        <div style="display:flex;gap:8px;flex-wrap:wrap">
          <button data-testid="add-to-cart-${p.id}" data-id="${p.id}" data-stock="${p.stock}" ${available <= 0 ? 'disabled' : ''}>${available <= 0 ? 'Unavailable' : 'Add to cart'}</button>
          <button class="secondary" data-testid="add-to-wishlist-${p.id}" data-wish-id="${p.id}">Add to wishlist</button>
        </div>
      </div>`;
    }).join('')}</div>`
      : '<p data-testid="no-results">No products found.</p>';
    document.querySelectorAll('[data-id]').forEach(b => b.onclick = async () => {
      b.disabled = true;
      const a = await api('/cart', { method: 'POST', body: { id: +b.dataset.id } });
      if (a.ok) {
        setCartData(a.data);
        const inCart = cartQtyById[b.dataset.id] || 0;
        const available = Math.max(0, Number(b.dataset.stock) - inCart);
        b.closest('[data-product-id]').querySelector('[data-testid=product-stock]').textContent = available > 0 ? available + ' in stock' : 'Out of stock';
        b.disabled = available <= 0;
        b.textContent = available <= 0 ? 'Unavailable' : 'Add to cart';
        toast('Added to cart', 'success');
      } else {
        b.disabled = false;
        toast(a.data.error, 'error');
      }
    });
    document.querySelectorAll('[data-wish-id]').forEach(b => b.onclick = async () => {
      const w = await api('/wishlist', { method: 'POST', body: { id: +b.dataset.wishId } });
      if (w.ok) { setWishlistCount(w.data.count); toast('Added to wishlist', 'success'); } else toast(w.data.error, 'error');
    });
  }
  $('#search').oninput = () => { clearTimeout(timer); timer = setTimeout(load, 300); };
  $('#category').onchange = load; $('#sort').onchange = load; load();
}

async function wishlistView() {
  app.innerHTML = '<div class="spinner" data-testid="loading-spinner"></div>';
  const r = await api('/wishlist'); if (!r.ok) return; const w = r.data; setWishlistCount(w.count);
  if (!w.items.length) {
    app.innerHTML = '<h2>Your wishlist</h2><p data-testid="wishlist-empty">Your wishlist is empty.</p><a href="#/products" data-testid="continue-shopping">Browse products</a>';
    return;
  }
  app.innerHTML = `<h2>Your wishlist</h2><table data-testid="wishlist-table"><thead><tr><th>Item</th><th>Category</th><th>Price</th><th>Stock</th><th></th></tr></thead><tbody>
    ${w.items.map(i => `<tr data-testid="wishlist-row" data-product-id="${i.id}">
      <td data-testid="wishlist-item-name">${esc(i.name)}</td>
      <td>${esc(i.category)}</td>
      <td>${money(i.price)}</td>
      <td>${i.stock ? i.stock + ' in stock' : 'Out of stock'}</td>
      <td style="display:flex;gap:8px">
        <button data-testid="wishlist-move-to-cart-${i.id}" data-move-id="${i.id}" ${i.stock ? '' : 'disabled'}>Add to cart</button>
        <button class="danger" data-testid="wishlist-remove-${i.id}" data-remove-wish-id="${i.id}">Remove</button>
      </td></tr>`).join('')}</tbody></table>`;
  document.querySelectorAll('[data-move-id]').forEach(b => b.onclick = async () => {
    const id = +b.dataset.moveId;
    const a = await api('/cart', { method: 'POST', body: { id } });
    if (a.ok) { setCartData(a.data); toast('Added to cart', 'success'); } else toast(a.data.error, 'error');
  });
  document.querySelectorAll('[data-remove-wish-id]').forEach(b => b.onclick = async () => {
    const id = +b.dataset.removeWishId;
    const d = await api('/wishlist/' + id, { method: 'DELETE' });
    if (d.ok) { setWishlistCount(d.data.count); toast('Removed from wishlist', 'success'); wishlistView(); }
  });
}

async function cartView() {
  app.innerHTML = '<div class="spinner" data-testid="loading-spinner"></div>';
  const r = await api('/cart'); if (!r.ok) return; const c = r.data; setCartData(c);
  if (!c.items.length) { app.innerHTML = '<h2>Your cart</h2><p data-testid="cart-empty">Your cart is empty.</p><a href="#/products" data-testid="continue-shopping">Continue shopping</a>'; return; }
  app.innerHTML = `<h2>Your cart</h2><table data-testid="cart-table"><thead><tr><th>Item</th><th>Price</th><th>Qty</th><th>Total</th><th></th></tr></thead><tbody>
    ${c.items.map(i => `<tr data-testid="cart-row" data-product-id="${i.id}"><td data-testid="cart-item-name">${esc(i.name)}</td><td>${money(i.price)}</td>
      <td><div class="qty"><button class="secondary" data-testid="qty-minus-${i.id}" data-act="minus" data-id="${i.id}" data-qty="${i.qty}">-</button>
      <span data-testid="qty-value-${i.id}">${i.qty}</span><button class="secondary" data-testid="qty-plus-${i.id}" data-act="plus" data-id="${i.id}" data-qty="${i.qty}">+</button></div></td>
      <td data-testid="line-total-${i.id}">${money(i.price * i.qty)}</td>
      <td><button class="danger" data-testid="remove-${i.id}" data-act="remove" data-id="${i.id}" data-name="${esc(i.name)}">Remove</button></td></tr>`).join('')}</tbody></table>
    <div class="totals">Subtotal: <strong data-testid="cart-subtotal">${money(c.subtotal)}</strong><br>
    <button data-testid="checkout-button" id="go-checkout">Proceed to checkout</button></div>`;
  $('#go-checkout').onclick = () => location.hash = '#/checkout';
  document.querySelectorAll('[data-act]').forEach(b => b.onclick = async () => {
    const id = +b.dataset.id, q = +b.dataset.qty;
    if (b.dataset.act === 'remove') return confirmModal(`Remove ${b.dataset.name} from your cart?`, async () => { await api('/cart/' + id, { method: 'DELETE' }); toast('Item removed', 'success'); cartView(); });
    if (b.dataset.act === 'minus' && q === 1) return toast('Quantity must be at least 1', 'error');
    const u = await api('/cart/' + id, { method: 'PATCH', body: { qty: b.dataset.act === 'plus' ? q + 1 : q - 1 } });
    u.ok ? cartView() : toast(u.data.error, 'error');
  });
}

async function checkoutView() {
  const r = await api('/cart'); if (!r.ok) return;
  if (!r.data.items.length) { location.hash = '#/cart'; return; }
  const f = (id, label, ph = '', full = false, type = 'text') => `<div class="${full ? 'full' : ''}"><label for="${id}">${label}</label>
    <input id="${id}" type="${type}" placeholder="${ph}" data-testid="${id}-input"><div class="error" data-testid="error-${id}"></div></div>`;
  app.innerHTML = `<h2>Checkout</h2><p>Items: ${r.data.count} &middot; Subtotal: <strong>${money(r.data.subtotal)}</strong> <span class="muted">(free shipping over $100, otherwise $5.99)</span></p>
    <form class="form" id="checkout-form" data-testid="checkout-form" novalidate>
    ${f('fullName', 'Full name', 'Jane Doe', true)}${f('email', 'Email', 'jane@example.com', true)}${f('address', 'Address', '', true)}${f('city', 'City')}${f('zip', 'ZIP code', '5-6 digits')}
    <div class="full"><label for="country">Country</label><select id="country" data-testid="country-select"><option>India</option><option>United States</option><option>United Kingdom</option></select></div>
    ${f('cardNumber', 'Card number', '16 digits', true)}${f('expiry', 'Expiry', 'MM/YY')}${f('cvv', 'CVV', '3 digits')}${f('coupon', 'Coupon (optional)', 'SAVE10', true)}
    <div class="full"><label><input type="checkbox" id="terms" data-testid="terms-checkbox" style="width:auto"> I accept the terms and conditions</label><div class="error" data-testid="error-terms"></div></div>
    <div class="full"><button type="submit" id="place-order" data-testid="place-order-button">Place order</button></div></form>`;
  const names = ['fullName', 'email', 'address', 'city', 'zip', 'cardNumber', 'expiry', 'cvv', 'coupon'];
  $('#checkout-form').onsubmit = async e => {
    e.preventDefault();
    const body = { country: $('#country').value, terms: $('#terms').checked }; names.forEach(n => body[n] = $('#' + n).value);
    const btn = $('#place-order'); btn.disabled = true; btn.textContent = 'Processing...';
    const res = await api('/checkout', { method: 'POST', body });
    btn.disabled = false; btn.textContent = 'Place order';
    names.concat('terms').forEach(n => { $(`[data-testid=error-${n}]`).textContent = ''; const el = $('#' + n); if (el) el.classList.remove('invalid'); });
    if (res.status === 422) { Object.entries(res.data.errors).forEach(([k, v]) => { $(`[data-testid=error-${k}]`).textContent = v; const el = $('#' + k); if (el) el.classList.add('invalid'); }); return toast(res.data.error, 'error'); }
    if (!res.ok) return toast(res.data.error, 'error');
    setCount(0); location.hash = '#/confirmation/' + res.data.id; sessionStorage.setItem('lastOrder', JSON.stringify(res.data));
  };
}

function confirmationView() {
  const o = JSON.parse(sessionStorage.getItem('lastOrder') || 'null'); if (!o) { location.hash = '#/orders'; return; }
  app.innerHTML = `<div class="panel" data-testid="order-confirmation"><h2>Thank you, ${esc(o.customer)}!</h2>
    <p>Order <strong data-testid="order-id">${o.id}</strong> is <span data-testid="order-status">${o.status}</span>.</p>
    <p>Discount: ${money(o.discount)} &middot; Shipping: ${money(o.shipping)} &middot; Total: <strong data-testid="order-total">${money(o.total)}</strong></p>
    <a href="#/orders" data-testid="view-orders">View order history</a></div>`;
}

async function ordersView() {
  app.innerHTML = '<div class="spinner" data-testid="loading-spinner"></div>';
  const r = await api('/orders'); if (!r.ok) return; const list = r.data.orders;
  app.innerHTML = '<h2>Order history</h2>' + (list.length ? `<table data-testid="orders-table"><thead><tr><th>Order</th><th>Date</th><th>Items</th><th>Total</th><th>Status</th></tr></thead><tbody>
    ${list.map(o => `<tr data-testid="order-row"><td data-testid="order-row-id">${o.id}</td><td>${new Date(o.date).toLocaleString()}</td>
    <td>${o.items.map(i => `${esc(i.name)} x${i.qty}`).join(', ')}</td><td data-testid="order-row-total">${money(o.total)}</td><td>${o.status}</td></tr>`).join('')}</tbody></table>`
    : '<p data-testid="orders-empty">You have no orders yet.</p>');
}

async function route() {
  const h = location.hash || '#/products';
  const isPublic = ['#/login', '#/register', '#/forgot'].includes(h);
  if (!token && !isPublic) { location.hash = '#/login'; return; }
  if (token && isPublic) { location.hash = '#/products'; return; }
  if (token && !$('#nav').dataset.loaded) {
    const [c, w] = await Promise.all([api('/cart'), api('/wishlist')]);
    if (c.ok) setCartData(c.data);
    if (w.ok) wishlistCount = w.data.count;
    $('#nav').dataset.loaded = 1;
  }
  renderNav();
  if (h === '#/login') loginView(); else if (h === '#/register') registerView(); else if (h === '#/forgot') forgotView(); else if (h === '#/profile') profileView(); else if (h === '#/products') productsView(); else if (h === '#/wishlist') wishlistView(); else if (h === '#/cart') cartView();
  else if (h === '#/checkout') checkoutView(); else if (h.startsWith('#/confirmation')) confirmationView(); else if (h === '#/orders') ordersView();
  else app.innerHTML = '<h2 data-testid="not-found">Page not found</h2>';
}
window.addEventListener('hashchange', route); route();
