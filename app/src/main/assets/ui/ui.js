// Lurt for phones: the chrome. Talks to the app with LurtBridge.post(JSON) and is answered
// through Lurt.on(JSON). Nothing here decides anything about a page; it only draws.

const P = {
  back: '<path d="M15 5l-7 7 7 7"/>',
  fwd: '<path d="M9 5l7 7-7 7"/>',
  x: '<path d="M6.5 6.5l11 11M17.5 6.5l-11 11"/>',
  plus: '<path d="M12 5.5v13M5.5 12h13"/>',
  star: '<path d="M12 3.8l2.5 5.1 5.6.8-4 3.9.9 5.6-5-2.6-5 2.6.9-5.6-4-3.9 5.6-.8z"/>',
  shield: '<path d="M12 3.5l7 2.8v5.2c0 4.3-3 7.9-7 9-4-1.1-7-4.7-7-9V6.3z"/><path d="M9 12l2 2 4-4"/>',
  shieldOff: '<path d="M12 3.5l7 2.8v5.2c0 4.3-3 7.9-7 9-4-1.1-7-4.7-7-9V6.3z"/><path d="M4 4l16 16"/>',
  menu: '<path d="M5 9h14M5 15h9"/>',
  lock: '<rect x="5.5" y="10.5" width="13" height="9.5" rx="2.6"/><path d="M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5"/>',
  globe: '<circle cx="12" cy="12" r="8.5"/><path d="M3.5 12h17M12 3.5c2.4 2.4 3.4 5.4 3.4 8.5s-1 6.1-3.4 8.5c-2.4-2.4-3.4-5.4-3.4-8.5s1-6.1 3.4-8.5z"/>',
  clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/>',
  download: '<path d="M12 4v11M7.5 10.5 12 15l4.5-4.5M5 19.5h14"/>',
  code: '<path d="M9 7l-5 5 5 5M15 7l5 5-5 5"/>',
  gear: '<path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"/><circle cx="12" cy="12" r="3"/>',
  trash: '<path d="M5 7h14M10 7V5h4v2M7 7l1 12.5h8L17 7"/>',
  bookmark: '<path d="M7 4.5h10v15l-5-3.5-5 3.5z"/>',
  info: '<circle cx="12" cy="12" r="8.5"/><path d="M12 11v5.5M12 7.8v.2"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  refresh: '<path d="M19.5 12a7.5 7.5 0 1 1-2.2-5.3"/><path d="M19.5 4.5v4h-4"/>',
  arrow: '<path d="M5 12h14M13 6l6 6-6 6"/>',
};

const icon = (n) => `<svg class="i" viewBox="0 0 24 24" aria-hidden="true">${P[n] || ''}</svg>`;
const $ = (s) => document.querySelector(s);
const post = (m) => {
  try { window.LurtBridge.post(JSON.stringify(m)); } catch (_) {}
};

const S = { tabs: [], active: 0, back: false, fwd: false, star: false, start: true, blocked: 0, set: null, panel: null, items: [], title: '' };

const bar = $('#bar');
const addr = $('#addr');
const omni = $('#omni');
const strip = $('#strip');
const sheet = $('#sheet');

// ---- drawing -----------------------------------------------------------------

function iconFor(name) {
  if (!name || name === '新标签页') return 'L';
  const h = hostOf(name) || name;
  return (h.replace(/^www\./, '')[0] || 'L').toUpperCase();
}

function hostOf(s) {
  if (!s) return '';
  try {
    if (!/^https?:/.test(s)) return '';
    return new URL(s).hostname;
  } catch (_) {
    return '';
  }
}

function hue(s) {
  let h = 0;
  for (const c of String(s)) h = (h * 31 + c.charCodeAt(0)) % 360;
  return h;
}

function renderTabs() {
  strip.innerHTML = '';
  for (const t of S.tabs) {
    const el = document.createElement('button');
    el.className = 'tab' + (t.id === S.active ? ' on' : '');
    const h = hue(t.url || t.title || 'lurt');
    el.innerHTML = `<span class="dot" style="background:hsl(${h} 55% 46%)">${iconFor(t.url)}</span>` +
      `<b>${esc(t.title || t.url || '新标签页')}</b>` +
      `<span class="x" data-close="${t.id}">${icon('x')}</span>`;
    el.onclick = (e) => {
      if (e.target.closest('[data-close]')) {
        post({ t: 'tabClose', id: t.id });
        return;
      }
      post({ t: 'tab', id: t.id });
    };
    strip.appendChild(el);
  }
}

function renderBar() {
  $('#back').classList.toggle('off', !S.back);
  $('#fwd').classList.toggle('off', !S.fwd);
  $('#star').classList.toggle('on', !!S.star);
  $('#star').innerHTML = icon('star');
  const sh = $('#shield');
  sh.innerHTML = icon(S.set && S.set.adblock === false ? 'shieldOff' : 'shield') +
    (S.blocked ? `<span id="shield-n">${S.blocked}</span>` : '');
  sh.classList.toggle('off', !!(S.set && S.set.adblock === false));
  if (document.activeElement !== addr) {
    addr.value = S.start ? '' : (S.tabs.find((t) => t.id === S.active) || {}).url || '';
  }
  const url = addr.value;
  $('#lock').innerHTML = icon(/^https:/.test(url) ? 'lock' : /^http:/.test(url) ? 'globe' : /^$/.test(url) ? icon('globe') : '');
  omni.classList.toggle('on', document.activeElement === addr);
}

function esc(s) {
  return String(s == null ? '' : s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
}

let toastTimer = 0;
function toast(text) {
  const el = $('#toast');
  el.textContent = text;
  el.classList.add('on');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('on'), 2000);
}

function chromeHeight() {
  if (document.body.classList.contains('panel')) return;
  const r = $('#chrome').getBoundingClientRect();
  post({ t: 'chrome', h: r.height, d: window.devicePixelRatio || 1 });
}

// ---- sheets ------------------------------------------------------------------

function openPanel(p) {
  S.panel = p;
  post({ t: 'panel', p });
}

function closePanel() {
  S.panel = null;
  document.body.classList.remove('panel');
  sheet.innerHTML = '';
  post({ t: 'close' });
  setTimeout(chromeHeight, 30);
}

function head(title) {
  return `<div class="sheet-h"><b>${esc(title)}</b><button class="icon" data-x="1">${icon('x')}</button></div>`;
}

function row(o) {
  return `<div class="row tap" ${o.act ? `data-act="${o.act}" data-v="${esc(o.v || '')}"` : ''}>
    ${o.ico ? `<span class="i">${icon(o.ico)}</span>` : `<span class="i" style="color:hsl(${hue(o.v || o.title)} 60% 60%)">${icon('globe')}</span>`}
    <div class="txt"><b>${esc(o.title)}</b>${o.sub ? `<small>${esc(o.sub)}</small>` : ''}</div>
    ${o.tail || ''}
  </div>`;
}

function renderPanel(m) {
  const p = m.p || S.panel;
  S.panel = p;
  document.body.classList.add('panel');
  if (p === 'menu') return renderMenu();
  if (p === 'settings') return renderSettings();
  if (p === 'bookmarks') return renderList('书签', m.items, 'nav', 'bookmarks');
  if (p === 'history') return renderList('历史记录', m.items, 'nav', 'history');
  if (p === 'downloads') return renderList('下载', m.items, 'nav', 'downloads');
  if (p === 'scripts') return renderScripts(m);
  if (p === 'shield') return renderShield(m);
}

function renderMenu() {
  const items = [
    ['bookmarks', '书签', 'bookmark'],
    ['history', '历史记录', 'clock'],
    ['downloads', '下载', 'download'],
    ['scripts', '用户脚本', 'code'],
    ['settings', '设置', 'gear'],
  ];
  sheet.innerHTML = head('菜单') + items.map(([k, label, ico]) =>
    `<div class="row tap" data-open="${k}">${`<span class="i">${icon(ico)}</span>`}<div class="txt"><b>${label}</b></div><span class="go">${icon('arrow')}</span></div>`
  ).join('') +
    `<div class="row tap" data-act="reload"><span class="i">${icon('refresh')}</span><div class="txt"><b>重新加载</b></div></div>` +
    `<div class="row tap" data-act="newTab"><span class="i">${icon('plus')}</span><div class="txt"><b>新建标签页</b></div></div>`;
}

function renderList(title, items, act, kind) {
  const list = items || [];
  let body;
  if (!list.length) {
    body = `<div class="empty">${kind === 'bookmarks' ? '还没有书签。点地址栏右边的星标收藏这一页。' : kind === 'history' ? '还没有历史记录。' : '还没有下载。'}</div>`;
  } else {
    body = list.map((it) => row({
      title: it.t || it.n || it.u,
      sub: it.u || it.f || '',
      v: it.u || '',
      act: act,
      tail: `<button class="icon" data-del="${esc(it.u || String(it.ts || ''))}" style="width:32px;height:32px">${icon('trash')}</button>`,
    })).join('');
  }
  const tools = kind === 'history' ? `<div class="row tap" data-act="histClear"><span class="i">${icon('trash')}</span><div class="txt"><b>清空历史记录</b></div></div>` : '';
  sheet.innerHTML = head(title) + tools + body;
}

function renderScripts(m) {
  const items = m.items || [];
  const body = items.length
    ? items.map((s) => row({ title: s.n + (s.v ? '  v' + s.v : ''), sub: s.m || '没有 @match，不会在任何页面运行', ico: 'code' })).join('')
    : `<div class="empty">用户脚本目录是空的。把 .user.js 文件放进文件夹，再回来这里。</div>`;
  sheet.innerHTML = head('用户脚本') +
    `<div class="row"><div class="txt"><b>在页面上运行</b><small>${items.length} 个已安装</small></div>
      ${sw('scripts', !!(S.set && S.set.scripts !== false))}</div>` +
    `<div class="group">已安装</div>` + body +
    `<div class="group">文件夹</div><div class="row"><div class="txt"><small style="display:block;word-break:break-all;white-space:normal">${esc(m.dir || '')}</small></div></div>`;
}

function renderShield(m) {
  const on = !!(S.set && S.set.adblock !== false);
  const items = m.items || [];
  sheet.innerHTML = head('追踪器拦截') +
    `<div class="row"><div class="txt"><b>${esc(m.site || '这个网站')}</b><small>${on ? '广告与追踪器已被拦截' : '拦截已关闭'}</small></div></div>` +
    `<div class="row"><div class="txt"><b>在此网站拦截</b><small>网站出问题时关掉</small></div>${sw('adblock', on)}</div>` +
    `<div class="group">本页拦截了 ${m.blocked || 0} 个请求</div>` +
    (items.length
      ? items.map((h) => `<div class="row"><div class="txt"><b>${esc(h)}</b></div></div>`).join('')
      : `<div class="empty">这一页还没有被拦下的请求。</div>`);
}

function sw(key, on) {
  return `<button class="sw${on ? ' on' : ''}" data-set="${key}" data-on="${on ? 1 : 0}"><i></i></button>`;
}

function renderSettings() {
  const s = S.set || {};
  const seg = (key, vals) => `<div class="seg">${vals.map(([v, label]) =>
    `<button data-setv="${key}" data-val="${v}" class="${(s[key] || vals[0][0]) === v ? 'on' : ''}">${label}</button>`).join('')}</div>`;
  sheet.innerHTML = head('设置') +
    `<div class="group">外观</div>` +
    `<div class="row"><div class="txt"><b>主题</b></div>${seg('theme', [['dark', '深色'], ['light', '浅色']])}</div>` +
    `<div class="group">搜索</div>` +
    `<div class="row"><div class="txt"><b>搜索引擎</b></div>${seg('search', [['bing', 'Bing'], ['baidu', '百度'], ['google', 'Google'], ['ddg', 'DDG']])}</div>` +
    `<div class="group">功能</div>` +
    `<div class="row"><div class="txt"><b>拦截广告与追踪器</b><small>按主机名拦截，不联网更新</small></div>${sw('adblock', s.adblock !== false)}</div>` +
    `<div class="row"><div class="txt"><b>用户脚本</b><small>运行脚本文件夹里的 .user.js</small></div>${sw('scripts', s.scripts !== false)}</div>` +
    `<div class="group">数据</div>` +
    `<div class="row tap" data-act="histClear"><span class="i">${icon('trash')}</span><div class="txt"><b>清空历史记录</b></div></div>` +
    `<div class="row tap" data-act="dlClear"><span class="i">${icon('trash')}</span><div class="txt"><b>清空下载记录</b><small>已下载的文件不会删除</small></div></div>` +
    `<div class="group">关于</div>` +
    `<div class="row"><span class="i">${icon('info')}</span><div class="txt"><b>Lurt for Android 0.1.0</b><small>和桌面版同一套界面与拦截规则</small></div></div>`;
}

// ---- addresses ---------------------------------------------------------------

function looksLikeAddress(q) {
  if (!q || /\s/.test(q)) return false;
  if (/^https?:\/\//.test(q)) return true;
  return /^[\w-]+(\.[\w-]+)*\.[a-z]{2,}(:\d+)?(\/.*)?$/i.test(q);
}

addr.addEventListener('focus', () => {
  omni.classList.add('on');
  addr.select();
});
addr.addEventListener('blur', () => omni.classList.remove('on'));
addr.addEventListener('keydown', (e) => {
  if (e.key !== 'Enter') return;
  const q = addr.value.trim();
  if (!q) return;
  addr.blur();
  // An address or a search: the app decides which.
  post({ t: 'nav', u: q });
});

// ---- wiring ------------------------------------------------------------------

$('#back').onclick = () => post({ t: 'back' });
$('#fwd').onclick = () => post({ t: 'fwd' });
$('#newtab').onclick = () => post({ t: 'newTab' });
$('#menu').onclick = () => openPanel('menu');
$('#shield').onclick = () => openPanel('shield');
$('#star').onclick = () => post({ t: 'star' });

sheet.addEventListener('click', (e) => {
  // Close, then the row's own action, then the switches: a row can hold a button.
  if (e.target.closest('[data-x]')) return closePanel();

  const del = e.target.closest('[data-del]');
  if (del) {
    if (S.panel === 'bookmarks') post({ t: 'bmDel', u: del.dataset.del });
    return;
  }

  const open = e.target.closest('[data-open]');
  if (open) return openPanel(open.dataset.open);

  const nav = e.target.closest('.row[data-act="nav"]');
  if (nav && nav.dataset.v) {
    closePanel();
    post({ t: 'nav', u: nav.dataset.v });
    return;
  }

  const act = e.target.closest('[data-act]');
  if (act) {
    const a = act.dataset.act;
    if (a === 'reload') { closePanel(); post({ t: 'reload' }); return; }
    if (a === 'newTab') { closePanel(); post({ t: 'newTab' }); return; }
    if (a === 'histClear') { post({ t: 'histClear' }); return; }
    if (a === 'dlClear') { post({ t: 'dlClear' }); return; }
    return;
  }

  const st = e.target.closest('[data-set]');
  if (st) {
    post({ t: 'set', k: st.dataset.set, v: st.dataset.on !== '1' });
    return;
  }

  const sv = e.target.closest('[data-setv]');
  if (sv) post({ t: 'set', k: sv.dataset.setv, v: sv.dataset.val });
});

// ---- messages from the app ----------------------------------------------------

window.Lurt = {
  on(m) {
    switch (m.t) {
      case 'state': {
        S.tabs = m.tabs || [];
        S.active = m.active || 0;
        S.back = !!m.back;
        S.fwd = !!m.fwd;
        S.star = !!m.star;
        S.start = !!m.start;
        S.blocked = m.blocked || 0;
        S.title = m.title || '';
        renderTabs();
        renderBar();
        if (!m.sheet && S.panel) {
          S.panel = null;
          document.body.classList.remove('panel');
          sheet.innerHTML = '';
        }
        chromeHeight();
        break;
      }
      case 'settings': {
        S.set = m.s || {};
        document.documentElement.dataset.mode = S.set.theme === 'light' ? 'light' : 'dark';
        if (document.body.classList.contains('panel') && (S.panel === 'settings' || S.panel === 'scripts')) {
          if (S.panel === 'settings') renderSettings();
        }
        renderBar();
        break;
      }
      case 'panel': {
        renderPanel(m);
        break;
      }
      case 'progress': {
        const p = $('#progress');
        if (m.n >= 100 || m.n <= 0) {
          p.classList.remove('on');
          p.style.width = '0';
        } else {
          p.classList.add('on');
          p.style.width = m.n + '%';
        }
        break;
      }
      case 'toast':
        toast(m.text || '');
        break;
      default:
        break;
    }
  },
};

addEventListener('resize', () => setTimeout(chromeHeight, 60));
addEventListener('orientationchange', () => setTimeout(chromeHeight, 260));
post({ t: 'ready' });
setTimeout(chromeHeight, 60);
