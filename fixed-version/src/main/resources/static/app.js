(() => {
  const $ = selector => document.querySelector(selector);
  const icon = name => `<svg class="icon" aria-hidden="true"><use href="#i-${name}"/></svg>`;
  const state = { session: null, authMode: 'login', editId: null, routeVersion: 0, toastTimer: null };

  try { state.session = JSON.parse(sessionStorage.getItem('folio-session') || 'null'); }
  catch (_) { sessionStorage.removeItem('folio-session'); }

  function initials(name) { return (name || 'U').slice(0, 1).toUpperCase(); }
  function reference(id) { return `FL-${String(id).padStart(4, '0')}`; }
  function byId(id) { return document.getElementById(id); }

  function notify(message) {
    const toast = byId('toast');
    toast.textContent = message;
    toast.hidden = false;
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => { toast.hidden = true; }, 3500);
  }

  function setAuthMode(mode) {
    state.authMode = mode;
    const register = mode === 'register';
    byId('auth-title').textContent = register ? 'Create your workspace account' : 'Sign in to your workspace';
    byId('auth-subtitle').textContent = register ? 'Keep your documents together from day one.' : 'Your documents are right where you left them.';
    byId('auth-submit').firstChild.textContent = register ? 'Create account ' : 'Sign in ';
    byId('auth-switch-copy').textContent = register ? 'Already have an account?' : 'New to Folio?';
    byId('auth-toggle').textContent = register ? 'Sign in' : 'Create an account';
    byId('auth-password').autocomplete = register ? 'new-password' : 'current-password';
    byId('auth-error').hidden = true;
  }

  function showAuth() {
    byId('app-view').hidden = true;
    byId('auth-view').hidden = false;
    byId('auth-password').value = '';
    byId('auth-error').hidden = true;
    document.title = 'Sign in — Folio';
  }

  function showApp() {
    const { username, role } = state.session;
    byId('auth-view').hidden = true;
    byId('app-view').hidden = false;
    byId('sidebar-name').textContent = username;
    byId('sidebar-role').textContent = role === 'ADMIN' ? 'Administrator' : 'Member';
    byId('sidebar-avatar').textContent = initials(username);
    byId('top-avatar').textContent = initials(username);
    byId('admin-nav').hidden = role !== 'ADMIN';
  }

  function clearSession() {
    state.session = null;
    sessionStorage.removeItem('folio-session');
    showAuth();
  }

  async function api(path, options = {}) {
    const headers = { ...(options.headers || {}) };
    if (state.session?.token) headers.Authorization = `Bearer ${state.session.token}`;
    const response = await fetch(path, { ...options, headers });
    if (response.status === 401 && !path.startsWith('/api/auth/')) {
      clearSession();
      throw new Error('Your session has ended. Please sign in again.');
    }
    if (response.status === 403) throw new Error('You do not have access to this page.');
    if (!response.ok) throw new Error(`Request failed (${response.status}). Please try again.`);
    return response;
  }

  async function apiJson(path, options) { return (await api(path, options)).json(); }

  function setBreadcrumb(parts) {
    const target = byId('breadcrumb');
    target.replaceChildren();
    parts.forEach((part, index) => {
      if (index) { const slash = document.createElement('span'); slash.className = 'slash'; slash.textContent = '/'; target.append(slash); }
      const element = document.createElement(index === parts.length - 1 ? 'strong' : 'span');
      element.textContent = part;
      target.append(element);
    });
  }

  function setActiveNav(key) {
    document.querySelectorAll('[data-nav]').forEach(link => link.classList.toggle('active', link.dataset.nav === key));
  }

  function navigate(path) {
    history.pushState({}, '', path);
    closeMobileNav();
    renderRoute();
  }

  function renderError(message) {
    const main = byId('main-content');
    main.innerHTML = `<div class="table-card error-state"><div class="empty-icon">${icon('file')}</div><h3>We couldn't load this page</h3><p id="error-copy"></p><button class="button button-secondary" id="error-back" type="button">Back to documents</button></div>`;
    byId('error-copy').textContent = message;
    byId('error-back').addEventListener('click', () => navigate('/documents'));
  }

  function renderLoading() { byId('main-content').innerHTML = '<div class="table-card loading-state">Loading your workspace…</div>'; }

  async function renderRoute() {
    const version = ++state.routeVersion;
    if (!state.session) { showAuth(); return; }
    showApp();
    renderLoading();
    const path = location.pathname;
    try {
      if (/^\/documents\/\d+$/.test(path)) {
        await renderDetail(Number(path.split('/').pop()), version);
      } else if (path === '/admin/users') {
        await renderPeople(version);
      } else if (path === '/admin/documents') {
        await renderDocuments(true, version);
      } else {
        await renderDocuments(false, version);
      }
    } catch (error) {
      if (version === state.routeVersion && state.session) renderError(error.message);
    }
  }

  function documentRow(doc) {
    const row = document.createElement('tr');
    const name = document.createElement('td');
    const wrap = document.createElement('div'); wrap.className = 'name-cell';
    const docIcon = document.createElement('span'); docIcon.className = 'doc-icon'; docIcon.innerHTML = icon('file');
    const text = document.createElement('span'); text.className = 'name-text';
    const title = document.createElement('strong'); title.textContent = doc.title;
    const excerpt = document.createElement('small'); excerpt.textContent = doc.content.replace(/<[^>]*>/g, '').trim().slice(0, 70) || 'Document';
    text.append(title, excerpt); wrap.append(docIcon, text); name.append(wrap);
    const owner = document.createElement('td'); owner.className = 'col-owner';
    const ownerWrap = document.createElement('span'); ownerWrap.className = 'owner-cell';
    const avatar = document.createElement('span'); avatar.className = 'mini-avatar'; avatar.textContent = initials(doc.ownerName);
    const ownerName = document.createElement('span'); ownerName.textContent = doc.ownerName;
    ownerWrap.append(avatar, ownerName); owner.append(ownerWrap);
    const ref = document.createElement('td'); ref.className = 'col-reference';
    const code = document.createElement('span'); code.className = 'reference'; code.textContent = reference(doc.id); ref.append(code);
    const action = document.createElement('td');
    const link = document.createElement('a'); link.href = `/documents/${doc.id}`; link.className = 'doc-link'; link.dataset.route = link.href; link.innerHTML = `Open ${icon('external')}`; action.append(link);
    row.append(name, owner, ref, action);
    row.addEventListener('click', event => { if (!event.target.closest('a,button')) navigate(`/documents/${doc.id}`); });
    return row;
  }

  async function renderDocuments(all, version) {
    const query = all ? '' : new URLSearchParams(location.search).get('q') || '';
    byId('search-input').value = query;
    const searching = query.trim().length > 0;
    setActiveNav(all ? 'admin-documents' : 'documents');
    setBreadcrumb(all ? ['Management', 'All documents'] : searching ? ['Documents', 'Search'] : ['Workspace', 'My documents']);
    document.title = `${all ? 'All documents' : searching ? 'Search' : 'My documents'} — Folio`;
    const endpoint = all ? '/api/admin/resources' : searching ? `/api/resources/search?q=${encodeURIComponent(query)}` : '/api/resources';
    const docs = await apiJson(endpoint);
    if (version !== state.routeVersion) return;
    const main = byId('main-content');
    main.innerHTML = `<div class="page-intro"><div><p class="eyebrow">${all ? 'MANAGEMENT' : 'YOUR WORKSPACE'}</p><h1>${all ? 'All documents' : searching ? 'Search results' : 'My documents'}</h1><p class="lead" id="list-lead"></p></div><button class="button button-primary" id="new-document" type="button">${icon('plus')}<span class="button-label">New document</span></button></div><div class="toolbar"><h2>${all ? 'Workspace library' : searching ? 'Matching documents' : 'Your library'}</h2><span id="list-count"></span></div><div class="table-card" id="list-card"></div>`;
    byId('list-lead').textContent = all ? 'Browse documents across the workspace.' : searching ? `Results for “${query}”` : 'Everything you are working on, in one place.';
    byId('list-count').textContent = `${docs.length} ${docs.length === 1 ? 'document' : 'documents'}`;
    byId('new-document').addEventListener('click', () => openEditor());
    const card = byId('list-card');
    if (!docs.length) {
      card.innerHTML = `<div class="empty-state"><div class="empty-icon">${icon(searching ? 'search' : 'file')}</div><h3>${searching ? 'No matching documents' : 'No documents yet'}</h3><p id="empty-copy"></p><button class="button button-secondary" id="empty-action" type="button">${searching ? 'Clear search' : 'Create a document'}</button></div>`;
      byId('empty-copy').textContent = searching ? 'Try another keyword to find what you need.' : 'Create your first document to start building your library.';
      byId('empty-action').addEventListener('click', () => searching ? navigate('/documents') : openEditor());
      return;
    }
    card.innerHTML = '<table class="data-table"><thead><tr><th>Document</th><th class="col-owner">Owner</th><th class="col-reference">Reference</th><th aria-label="Action"></th></tr></thead><tbody id="document-rows"></tbody></table>';
    const tbody = byId('document-rows');
    docs.forEach(doc => tbody.append(documentRow(doc)));
  }

  async function renderDetail(id, version) {
    byId('search-input').value = '';
    setActiveNav('documents');
    setBreadcrumb(['Documents', reference(id)]);
    const doc = await apiJson(`/api/resources/${id}`);
    if (version !== state.routeVersion) return;
    document.title = `${doc.title} — Folio`;
    const main = byId('main-content');
    main.innerHTML = `<a class="back-link" href="/documents" data-route="/documents">${icon('arrow')} Back to documents</a><div class="detail-head"><div><h1 id="detail-title"></h1><p id="detail-subtitle"></p></div><div class="detail-actions"><button class="button button-secondary" id="copy-link" type="button">${icon('copy')} Copy link</button><button class="button button-secondary" id="edit-document" type="button">Edit</button><button class="button button-danger" id="delete-document" type="button">${icon('trash')} Delete</button></div></div><div class="detail-layout"><section class="paper"><p class="paper-label">DOCUMENT PREVIEW</p><div id="document-preview" class="document-preview"></div></section><aside class="meta-card"><h2>Details</h2><div class="meta-item"><span>Owner</span><strong><i id="detail-avatar" class="mini-avatar"></i><b id="detail-owner"></b></strong></div><div class="meta-item"><span>Reference</span><strong id="detail-reference"></strong></div><div class="meta-item"><span>Workspace</span><strong>Personal space</strong></div></aside></div>`;
    byId('detail-title').textContent = doc.title;
    byId('detail-subtitle').textContent = `Document ${reference(id)} · Created by ${doc.ownerName}`;
    byId('detail-owner').textContent = doc.ownerName;
    byId('detail-avatar').textContent = initials(doc.ownerName);
    byId('detail-reference').textContent = reference(id);
    setBreadcrumb(['Documents', doc.title]);
    const canManage = doc.ownerName === state.session.username || state.session.role === 'ADMIN';
    byId('edit-document').hidden = !canManage;
    byId('delete-document').hidden = !canManage;
    byId('copy-link').addEventListener('click', async () => {
      const url = `${location.origin}/documents/${id}`;
      try { await navigator.clipboard.writeText(url); notify('Document link copied'); }
      catch (_) { window.prompt('Copy this document link', url); }
    });
    byId('edit-document').addEventListener('click', () => openEditor(doc));
    byId('delete-document').addEventListener('click', async () => {
      if (!window.confirm(`Delete “${doc.title}”? This cannot be undone.`)) return;
      try { await api(`/api/resources/${id}`, { method: 'DELETE' }); notify('Document deleted'); navigate('/documents'); }
      catch (error) { notify(error.message); }
    });
    const article = document.createElement('article');
    const heading = document.createElement('h2'); heading.textContent = doc.title;
    const body = document.createElement('p'); body.textContent = doc.content;
    article.append(heading, body);
    if (version === state.routeVersion) byId('document-preview').replaceChildren(article);
  }

  async function renderPeople(version) {
    byId('search-input').value = '';
    setActiveNav('admin-users');
    setBreadcrumb(['Management', 'People']);
    document.title = 'People — Folio';
    const users = await apiJson('/api/admin/users');
    if (version !== state.routeVersion) return;
    const main = byId('main-content');
    main.innerHTML = '<div class="page-intro"><div><p class="eyebrow">MANAGEMENT</p><h1>People</h1><p class="lead">Members with access to this workspace.</p></div></div><div class="toolbar"><h2>Workspace members</h2><span id="people-count"></span></div><div class="table-card"><table class="data-table"><thead><tr><th>Member</th><th>Role</th><th class="col-reference">Reference</th></tr></thead><tbody id="people-rows"></tbody></table></div>';
    byId('people-count').textContent = `${users.length} ${users.length === 1 ? 'member' : 'members'}`;
    const tbody = byId('people-rows');
    users.forEach(user => {
      const row = document.createElement('tr');
      const name = document.createElement('td'); const wrap = document.createElement('span'); wrap.className = 'people-name';
      const avatar = document.createElement('span'); avatar.className = 'mini-avatar'; avatar.textContent = initials(user.username);
      const label = document.createElement('span'); label.textContent = user.username; wrap.append(avatar, label); name.append(wrap);
      const role = document.createElement('td'); const pill = document.createElement('span'); pill.className = `role-pill ${user.role === 'ADMIN' ? 'admin' : ''}`; pill.textContent = user.role === 'ADMIN' ? 'Administrator' : 'Member'; role.append(pill);
      const ref = document.createElement('td'); ref.className = 'col-reference'; ref.textContent = `USER-${String(user.id).padStart(4, '0')}`;
      row.append(name, role, ref); tbody.append(row);
    });
  }

  function openEditor(doc = null) {
    state.editId = doc?.id || null;
    byId('editor-title').textContent = doc ? 'Edit document' : 'New document';
    byId('editor-name').value = doc?.title || '';
    byId('editor-body').value = doc?.content || '';
    byId('editor-error').hidden = true;
    byId('editor-dialog').showModal();
    byId('editor-name').focus();
  }

  function closeMobileNav() { byId('sidebar').classList.remove('open'); byId('sidebar-scrim').hidden = true; }

  byId('auth-toggle').addEventListener('click', () => setAuthMode(state.authMode === 'login' ? 'register' : 'login'));
  byId('auth-form').addEventListener('submit', async event => {
    event.preventDefault();
    const button = byId('auth-submit');
    button.disabled = true;
    byId('auth-error').hidden = true;
    const username = byId('auth-username').value.trim();
    const password = byId('auth-password').value;
    try {
      const response = await fetch(`/api/auth/${state.authMode}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username, password }) });
      if (!response.ok) throw new Error(response.status === 429 ? 'Too many attempts. Try again in one minute.' : state.authMode === 'login' ? 'Invalid username or password.' : response.status === 409 ? 'That username is already taken.' : 'Please check your details and try again.');
      const account = await response.json();
      state.session = { username, role: account.role, token: account.token };
      sessionStorage.setItem('folio-session', JSON.stringify(state.session));
      byId('auth-password').value = '';
      if (location.pathname === '/' || location.pathname === '/index.html') history.replaceState({}, '', '/documents');
      renderRoute();
    } catch (error) { byId('auth-error').textContent = error.message; byId('auth-error').hidden = false; }
    finally { button.disabled = false; }
  });

  byId('logout-button').addEventListener('click', () => { clearSession(); closeMobileNav(); });
  byId('search-form').addEventListener('submit', event => {
    event.preventDefault();
    if (!state.session) return;
    const query = byId('search-input').value.trim();
    navigate(query ? `/documents?q=${encodeURIComponent(query)}` : '/documents');
  });
  byId('search-input').addEventListener('search', () => { if (!byId('search-input').value && location.search) navigate('/documents'); });
  byId('editor-close').addEventListener('click', () => byId('editor-dialog').close());
  byId('editor-cancel').addEventListener('click', () => byId('editor-dialog').close());
  byId('editor-form').addEventListener('submit', async event => {
    event.preventDefault();
    const save = byId('editor-save'); save.disabled = true;
    byId('editor-error').hidden = true;
    const input = { title: byId('editor-name').value, content: byId('editor-body').value };
    try {
      const doc = await apiJson(state.editId ? `/api/resources/${state.editId}` : '/api/resources', {
        method: state.editId ? 'PUT' : 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(input)
      });
      byId('editor-dialog').close();
      notify(state.editId ? 'Document updated' : 'Document created');
      navigate(`/documents/${doc.id}`);
    } catch (error) { byId('editor-error').textContent = error.message; byId('editor-error').hidden = false; }
    finally { save.disabled = false; }
  });

  document.addEventListener('click', event => {
    const link = event.target.closest('a[data-route]');
    if (!link || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    navigate(new URL(link.href).pathname);
  });
  window.addEventListener('popstate', renderRoute);
  byId('mobile-menu').addEventListener('click', () => { byId('sidebar').classList.toggle('open'); byId('sidebar-scrim').hidden = !byId('sidebar').classList.contains('open'); });
  byId('sidebar-scrim').addEventListener('click', closeMobileNav);
  document.addEventListener('keydown', event => {
    if (event.key === '/' && !['INPUT', 'TEXTAREA'].includes(document.activeElement?.tagName) && state.session) {
      event.preventDefault(); byId('search-input').focus();
    }
    if (event.key === 'Escape') closeMobileNav();
  });

  setAuthMode('login');
  renderRoute();
})();
