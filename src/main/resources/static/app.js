'use strict';

const $ = id => document.getElementById(id);
const state = {
  csrf: '', login: null, registering: false, archived: false, folder: '', tag: '',
  feed: null, editing: null, original: '', turn: 0, busy: false
};
const dateFormat = new Intl.DateTimeFormat('ru-RU', {day: 'numeric', month: 'short', year: 'numeric'});
let debounce, toastTimer;

function el(name, content, className) {
  const item = document.createElement(name);
  if (className) item.className = className;
  if (content !== undefined) item.textContent = content;
  return item;
}

function icon(name) {
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  const use = document.createElementNS(svg.namespaceURI, 'use');
  use.setAttribute('href', '#i-' + name);
  svg.setAttribute('aria-hidden', 'true');
  svg.append(use);
  return svg;
}

function displayMessage(id, message) {
  $(id).textContent = message;
  $(id).hidden = !message;
}

function toast(message) {
  clearTimeout(toastTimer);
  displayMessage('toast', message);
  toastTimer = setTimeout(() => displayMessage('toast', ''), 2400);
}

async function request(path, method = 'GET', body) {
  const headers = {Accept: 'application/json'};
  if (method !== 'GET') headers['X-CSRF-TOKEN'] = state.csrf;
  if (body && !(body instanceof URLSearchParams)) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(body);
  }
  let response;
  try {
    response = await fetch('/api/' + path, {method, body, headers, cache: 'no-store'});
  } catch {
    throw new Error('Нет связи с приложением. Повторите попытку.');
  }
  const data = response.headers.get('content-type')?.includes('application/json')
    ? await response.json() : null;
  if (response.ok) return data;
  if (response.status === 401 && path === 'login') throw new Error('Неверный логин или пароль.');
  if (response.status === 401 || response.status === 403) {
    await start('Сеанс изменился. Войдите ещё раз.');
    throw new Error('Сеанс изменился. Повторите действие.');
  }
  throw new Error(data?.message || 'Не удалось выполнить действие. Повторите попытку.');
}

function changeMode(registering) {
  state.registering = registering;
  $('account-form').reset();
  $('account-title').closest('section').classList.toggle('register', registering);
  $('account-title').textContent = registering ? 'Создать аккаунт' : 'Вход';
  $('account-copy').textContent = registering ? 'Придумайте логин и пароль для входа.' : 'Ваши заметки, папки и теги в одном месте.';
  $('account-action').textContent = registering ? 'Создать аккаунт' : 'Войти';
  $('switch-copy').textContent = registering ? 'Уже есть аккаунт?' : 'Нет аккаунта?';
  $('switch').textContent = registering ? 'Войти' : 'Зарегистрироваться';
  $('examples-row').hidden = $('login-help').hidden = !registering;
  $('password').placeholder = registering ? 'От 8 до 128 символов' : 'Введите пароль';
  $('password').autocomplete = registering ? 'new-password' : 'current-password';
  showPassword(false);
  displayMessage('account-error', '');
}

function showPassword(shown) {
  $('password').type = shown ? 'text' : 'password';
  $('reveal').setAttribute('aria-label', shown ? 'Скрыть пароль' : 'Показать пароль');
  $('reveal').setAttribute('aria-pressed', shown);
  $('reveal').replaceChildren(icon(shown ? 'hidden' : 'eye'));
}

$('reveal').onclick = () => showPassword($('password').type === 'password');
$('switch').onclick = () => { changeMode(!state.registering); $('login').focus(); };
$('account-form').onsubmit = async event => {
  event.preventDefault();
  const login = $('login').value.trim(), password = $('password').value;
  $('switch').disabled = $('account-submit').disabled = true;
  displayMessage('account-error', '');
  try {
    if (state.registering) {
      await request('register', 'POST', {login, password, examples: $('examples').checked});
    }
    await request('login', 'POST', new URLSearchParams({login, password}));
    await start();
  } catch (error) {
    displayMessage('account-error', error.message);
  } finally {
    $('switch').disabled = $('account-submit').disabled = false;
  }
};

function clearWorkspace() {
  clearTimeout(debounce);
  state.turn++;
  state.feed = state.editing = state.login = null;
  state.folder = state.tag = state.original = '';
  state.archived = false;
  $('editor').close();
  $('editor-form').reset();
  $('search').value = '';
  $('workspace').hidden = true;
  $('feedback').hidden = true;
  $('empty').hidden = true;
  $('notes').replaceChildren();
  $('folders').replaceChildren();
  $('tags').replaceChildren();
  $('suggestions').replaceChildren();
  $('current-user').textContent = $('avatar').textContent = '';
  menu(false);
}

async function start(message = '') {
  clearWorkspace();
  $('account').hidden = true;
  $('boot').hidden = false;
  $('retry').hidden = true;
  $('boot-message').textContent = 'Загрузка…';
  changeMode(false);
  try {
    const session = await request('session');
    state.csrf = session.csrf;
    state.login = session.login;
    $('boot').hidden = true;
    if (state.login) {
      $('workspace').hidden = false;
      $('current-user').textContent = state.login;
      $('avatar').textContent = state.login.charAt(0).toUpperCase();
      await refresh();
    } else {
      $('account').hidden = false;
      displayMessage('account-error', message);
    }
  } catch (error) {
    $('boot-message').textContent = error.message;
    $('retry').hidden = false;
  }
}
$('retry').onclick = () => start();
$('logout').onclick = async () => {
  try {
    await request('logout', 'POST');
    await start();
  } catch (error) {
    toast(error.message);
  }
};
window.addEventListener('pageshow', event => { if (event.persisted) start(); });

function menu(open) {
  $('sidebar').classList.toggle('expanded', open);
  $('scrim').hidden = !open;
  $('desk').inert = open;
  $('open-menu').setAttribute('aria-expanded', open);
  if (open) $('close-menu').focus();
}
$('open-menu').onclick = () => menu(true);
$('close-menu').onclick = $('scrim').onclick = () => menu(false);
matchMedia('(max-width: 800px)').addEventListener('change', () => menu(false));
document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && !$('scrim').hidden) menu(false);
});

function resetFilters() {
  state.folder = state.tag = $('search').value = '';
}

function changeSection(archived) {
  state.archived = archived;
  resetFilters();
  menu(false);
  refresh();
}
$('active').onclick = () => changeSection(false);
$('archive').onclick = () => changeSection(true);
$('reset-filter').onclick = () => changeSection(state.archived);
$('refresh').onclick = () => refresh();
$('search').oninput = () => {
  clearTimeout(debounce);
  state.turn++;
  debounce = setTimeout(refresh, 180);
};

function filterButton(name, field) {
  const isFolder = field === 'folder';
  const button = el('button', (isFolder ? '' : '#') + name, isFolder ? 'nav-item' : 'tag-filter');
  button.type = 'button';
  if (isFolder) button.prepend(icon('folder'));
  button.setAttribute('aria-pressed', name === state[field]);
  button.onclick = () => {
    state[field] = state[field] === name ? '' : name;
    menu(false);
    refresh();
  };
  return button;
}

function noteCard(note) {
  const card = el('button', undefined, 'note');
  card.type = 'button';
  const meta = el('span', undefined, 'meta');
  const folder = el('span');
  if (note.folder) folder.append(icon('folder'), el('b', note.folder));
  const date = el('time', dateFormat.format(new Date(note.updatedAt)));
  date.dateTime = note.updatedAt;
  meta.append(folder, date);
  card.append(meta, el('strong', note.title), el('span', note.body, 'snippet'));
  const labels = el('span', undefined, 'labels');
  for (const tag of note.tags.slice(0, 3)) labels.append(el('span', '#' + tag));
  if (note.tags.length > 3) labels.append(el('span', '+' + (note.tags.length - 3)));
  card.append(labels);
  card.onclick = async () => {
    try {
      const current = await request('notes/' + note.id);
      if (state.login) edit(current);
    } catch (error) {
      toast(error.message);
      await refresh();
    }
  };
  return card;
}

function drawFeed(feed) {
  state.feed = feed;
  const filtered = Boolean(state.folder || state.tag || $('search').value.trim());
  const section = state.archived ? 'Архив' : 'Все заметки';
  const choices = [state.folder, state.tag && '#' + state.tag].filter(Boolean).join(' · ');
  $('section-title').textContent = choices ? (state.archived ? 'Архив · ' : '') + choices : section;
  $('reset-filter').hidden = !filtered;
  $('active-count').textContent = feed.activeCount;
  $('archive-count').textContent = feed.archiveCount;
  $('active').setAttribute('aria-pressed', !state.archived && !choices);
  $('archive').setAttribute('aria-pressed', state.archived);
  $('folder-section').hidden = !feed.folders.length;
  $('tag-section').hidden = !feed.tags.length;
  $('folders').replaceChildren(...feed.folders.map(f => filterButton(f, 'folder')));
  $('tags').replaceChildren(...feed.tags.map(t => filterButton(t, 'tag')));
  $('notes').replaceChildren(...feed.notes.map(noteCard));
  $('empty').hidden = feed.notes.length > 0;
  if (!feed.notes.length) {
    $('empty-title').textContent = filtered ? 'Ничего не найдено' : state.archived ? 'Архив пуст' : 'Здесь будут ваши заметки';
    $('empty-copy').textContent = filtered ? 'Измените запрос или уберите фильтры.' : state.archived
      ? 'Перенесите сюда записи, к которым хотите вернуться позже.' : 'Запишите первую мысль. Папку и теги можно добавить сразу или позже.';
    $('empty-action').textContent = filtered ? 'Сбросить фильтры' : state.archived ? 'К заметкам' : 'Создать заметку';
    $('empty-action').onclick = () => filtered ? changeSection(state.archived) : state.archived ? changeSection(false) : edit();
  }
}

async function refresh() {
  if (!state.login) return;
  const turn = ++state.turn;
  const params = new URLSearchParams({
    archived: state.archived, q: $('search').value, folder: state.folder, tag: state.tag
  });
  $('feedback').hidden = true;
  try {
    const feed = await request('notes?' + params);
    if (turn === state.turn) drawFeed(feed);
  } catch (error) {
    if (turn !== state.turn) return;
    $('feedback').querySelector('span').textContent = error.message;
    $('feedback').hidden = false;
  }
}

function edit(note = null) {
  state.editing = note;
  const archived = Boolean(note?.archived);
  $('editor-heading').textContent = archived ? 'Архив' : note ? 'Редактирование' : 'Новая заметка';
  $('note-title').value = note?.title || '';
  $('body').value = note?.body || '';
  $('folder').value = note?.folder ?? (state.archived ? '' : state.folder);
  $('note-tags').value = note ? note.tags.join(', ') : state.archived ? '' : state.tag;
  for (const field of $('editor-form').querySelectorAll('input,textarea')) field.readOnly = archived;
  $('suggestions').replaceChildren(...(state.feed?.folders || []).map(f => new Option(f, f)));
  $('archive-action').hidden = !note || archived;
  $('save').hidden = archived;
  $('delete').hidden = $('restore').hidden = !archived;
  displayMessage('editor-error', '');
  state.original = snapshot();
  $('editor').showModal();
  $('editor').scrollTop = 0;
  if (!archived) $('note-title').focus();
}

function snapshot() {
  return JSON.stringify(Object.fromEntries(new FormData($('editor-form'))));
}

function discard() {
  return snapshot() === state.original || confirm('Закрыть без сохранения изменений?');
}

function closeEditor() {
  if (!state.busy && discard()) $('editor').close();
}

$('new-note').onclick = () => edit();
$('close-editor').onclick = closeEditor;
$('editor').oncancel = event => { event.preventDefault(); closeEditor(); };
$('editor-form').onkeydown = event => {
  if ((event.ctrlKey || event.metaKey) && event.key === 'Enter' && !state.editing?.archived) {
    event.preventDefault();
    $('editor-form').requestSubmit();
  }
};

async function saveAction(operation, text, showAll = false) {
  if (state.busy) return;
  state.busy = true;
  const controls = $('editor-form').querySelectorAll('button, input, textarea');
  controls.forEach(item => item.disabled = true);
  displayMessage('editor-error', '');
  try {
    await operation();
    $('editor').close();
    if (showAll) {
      state.archived = false;
      resetFilters();
    }
    await refresh();
    toast(text);
  } catch (error) {
    displayMessage('editor-error', error.message);
  } finally {
    controls.forEach(item => item.disabled = false);
    state.busy = false;
  }
}

$('editor-form').onsubmit = event => {
  event.preventDefault();
  if (state.editing?.archived) return;
  const data = {
    title: $('note-title').value.trim(), body: $('body').value,
    folder: $('folder').value.trim(), tags: $('note-tags').value.split(',').map(t => t.trim()).filter(Boolean)
  };
  if (!data.title) {
    displayMessage('editor-error', 'Добавьте заголовок.');
    $('note-title').focus();
    return;
  }
  const selected = state.editing;
  saveAction(() => request(selected ? 'notes/' + selected.id : 'notes', selected ? 'PUT' : 'POST', data),
    'Заметка сохранена', !selected);
};

$('archive-action').onclick = () => {
  if (discard()) saveAction(() => request('notes/' + state.editing.id + '/archive', 'PATCH', {archived: true}),
    'Заметка в архиве');
};
$('restore').onclick = () => saveAction(() => request('notes/' + state.editing.id + '/archive', 'PATCH', {archived: false}),
  'Заметка возвращена', true);
$('delete').onclick = () => {
  if (confirm('Удалить заметку навсегда? Вернуть её будет нельзя.')) {
    saveAction(() => request('notes/' + state.editing.id, 'DELETE'), 'Заметка удалена');
  }
};
start();
