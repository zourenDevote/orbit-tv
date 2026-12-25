/* 暖阳 TV phone remote page */
(function () {
  'use strict';
  const $ = function (s, el) { return (el || document).querySelector(s); };
  const $$ = function (s, el) { return Array.prototype.slice.call((el || document).querySelectorAll(s)); };

  let S = null;
  let editing = false;

  function api(path, opts) {
    const o = Object.assign({ cache: 'no-store' }, opts || {});
    return fetch('api/' + path, o).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.json();
    });
  }
  function postJson(path, obj) {
    return api(path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(obj)
    });
  }
  function postRaw(path, body, type) {
    return api(path, {
      method: 'POST',
      headers: { 'Content-Type': type },
      body: body
    });
  }

  /* ---------- toast ---------- */
  let toastTimer = null;
  function toast(msg) {
    const t = $('#toast');
    t.textContent = msg;
    t.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { t.classList.remove('show'); }, 1800);
  }

  /* ---------- tabs ---------- */
  function setTab(name) {
    $$('.tabbtn').forEach(function (b) { b.classList.toggle('active', b.dataset.tab === name); });
    $$('.pane').forEach(function (p) { p.hidden = p.id !== 'pane-' + name; });
    $('#main').scrollTop = 0;
    try { history.replaceState(null, '', '#' + name); } catch (e) {}
  }
  $$('.tabbtn').forEach(function (b) {
    b.addEventListener('click', function () { setTab(b.dataset.tab); });
  });
  $$('[data-tabgo]').forEach(function (el) {
    el.addEventListener('click', function () { setTab(el.dataset.tabgo); });
  });

  /* ---------- state ---------- */
  function refresh() {
    return api('state').then(function (s) {
      S = s;
      render();
    }).catch(function () {
      $('#connDot').classList.add('off');
      $('#connText').textContent = '连接断开';
    });
  }

  function setToggle(sel, on) {
    const el = $(sel);
    if (el) el.classList.toggle('on', !!on);
  }

  function glyphFor(a) {
    const map = {
      'org.xbmc.kodi': 'K',
      'com.ktcp.svideo': '▶',
      'com.ktcp.tvvideo': '▶',
      'com.newtv.cboxtv': '◎',
      'com.dangbeimarket': '◈',
      'com.alphainventor.filemanager': '▤',
      'com.cpuid.cpu_z': 'C',
      'com.finalwire.aida64': '64',
      'com.droidlogic.tv.settings': '⚙'
    };
    if (map[a.pkg]) return map[a.pkg];
    const l = String(a.label || '?').trim();
    return l ? l.charAt(0).toUpperCase() : '?';
  }

  function render() {
    if (!S) return;
    $('#connDot').classList.remove('off');
    $('#connText').textContent = '已连接 · ' + (S.name || '电视');
    $('#tvName').textContent = (S.name || '电视') + ' · 暖阳 TV';
    $('#tvAddr').textContent = (S.model || '') + ' · ' + (S.ip || '') + ':' + (S.port || '');
    $('#tvState').textContent = S.state || '在线';
    $('#statTemp').textContent = S.temp || '—';
    $('#statMem').textContent = S.mem || '—';
    $('#statSto').textContent = S.storage || '—';
    $('#netSub').textContent = '已连接 · ' + (S.ip || '—');
    $('#verText').textContent = 'v' + (S.version || '0.2');
    $('#aboutVer').textContent = '暖阳 TV · v' + (S.version || '0.2') + ' · BUILD-' + (S.build || '02');
    const p = S.prefs || {};
    setToggle('#tgSounds', p.sounds);
    setToggle('#tgEffects', p.effects);
    setToggle('#tgGlow', p.glow);
    setToggle('#tgIsland', p.island);
    setToggle('#tgSaver', p.saver);
    const wxSub = $('#wxCitySub');
    if (wxSub) wxSub.textContent = (p.weatherAuto ? '自动 · ' : '当前 · ') + (p.weatherCity || '—');
    const wall = $('#wallPreview');
    const label = $('#wallLabel');
    if (S.wallpaper) {
      wall.classList.add('has-wall');
      if (wall.dataset.wall !== '1') {
        wall.dataset.wall = '1';
        wall.style.backgroundImage = 'url("api/wallpaper?t=' + Date.now() + '")';
      }
      label.textContent = '当前 · 来自手机上传';
    } else {
      wall.classList.remove('has-wall');
      if (wall.dataset.wall === '1') {
        wall.dataset.wall = '';
        wall.style.backgroundImage = '';
      }
      label.textContent = '当前 · 默认背景';
    }
    renderApps();
  }

  /* ---------- remote ---------- */
  function cmdLabel(cmd) {
    return {
      up: '上', down: '下', left: '左', right: '右', ok: '确定',
      back: '返回', home: '主页', volup: '音量+', voldown: '音量−'
    }[cmd] || cmd;
  }
  function sendCmd(cmd, btn) {
    if (btn) {
      btn.classList.add('hit');
      setTimeout(function () { btn.classList.remove('hit'); }, 180);
    }
    $('#lastCmd').innerHTML = '刚刚发送：<b>' + cmdLabel(cmd) + '</b>';
    if (navigator.vibrate) { try { navigator.vibrate(8); } catch (e) {} }
    postJson('remote', { cmd: cmd }).then(function () {
      toast('已发送：' + cmdLabel(cmd));
    }).catch(function () { toast('发送失败'); });
  }
  $$('[data-cmd]').forEach(function (el) {
    el.addEventListener('click', function () { sendCmd(el.dataset.cmd, el); });
  });

  function launchPkg(pkg, label) {
    postJson('apps/launch', { pkg: pkg }).then(function () {
      toast('在电视上启动「' + label + '」');
    }).catch(function () { toast('启动失败'); });
  }
  $$('[data-launch]').forEach(function (el) {
    el.addEventListener('click', function () {
      const pkg = el.dataset.launch;
      let label = pkg;
      if (S && S.apps) {
        for (let i = 0; i < S.apps.length; i++) {
          if (S.apps[i].pkg === pkg) { label = S.apps[i].label; break; }
        }
      }
      launchPkg(pkg, label);
    });
  });

  /* ---------- apps ---------- */
  const editBtn = $('#editBtn');
  editBtn.addEventListener('click', function () {
    editing = !editing;
    editBtn.classList.toggle('on', editing);
    editBtn.textContent = editing ? '完成' : '编辑';
    $('#appList').classList.toggle('editing', editing);
    toast(editing ? '可以调整顺序或隐藏应用' : '已保存');
  });

  function renderApps() {
    const list = $('#appList');
    list.classList.toggle('editing', editing);
    list.textContent = '';
    const apps = (S && S.apps) || [];
    if (!apps.length) {
      const d = document.createElement('div');
      d.className = 'hint';
      d.textContent = '未获取到应用列表';
      list.appendChild(d);
      return;
    }
    apps.forEach(function (a) {
      const row = document.createElement('div');
      row.className = 'appRow' + (a.hidden ? ' off' : '');

      const icon = document.createElement('div');
      icon.className = 'appIcon';
      icon.textContent = glyphFor(a);

      const info = document.createElement('div');
      info.className = 'appInfo';
      const n = document.createElement('div');
      n.className = 'n';
      n.textContent = a.label;
      if (a.hidden) {
        const tag = document.createElement('span');
        tag.className = 'hiddenTag';
        tag.textContent = '已隐藏';
        n.appendChild(tag);
      }
      const t = document.createElement('div');
      t.className = 't';
      t.textContent = (a.type || '应用');
      info.appendChild(n);
      info.appendChild(t);

      const go = document.createElement('button');
      go.type = 'button';
      go.className = 'goBtn';
      go.textContent = '启动';
      go.addEventListener('click', function () { launchPkg(a.pkg, a.label); });

      const ctrls = document.createElement('div');
      ctrls.className = 'editCtrls';
      if (a.wheel) {
        const up = document.createElement('button');
        up.type = 'button'; up.textContent = '↑';
        up.addEventListener('click', function () { moveApp(a.pkg, -1); });
        const down = document.createElement('button');
        down.type = 'button'; down.textContent = '↓';
        down.addEventListener('click', function () { moveApp(a.pkg, 1); });
        ctrls.appendChild(up);
        ctrls.appendChild(down);
      }
      if (a.wheel || a.hidden) {
        const eye = document.createElement('button');
        eye.type = 'button';
        eye.textContent = a.hidden ? '●' : '◌';
        eye.addEventListener('click', function () { toggleHidden(a.pkg); });
        ctrls.appendChild(eye);
      }

      row.appendChild(icon);
      row.appendChild(info);
      row.appendChild(go);
      row.appendChild(ctrls);
      list.appendChild(row);
    });
  }

  function saveConfig(order, hidden) {
    return postJson('apps/config', { order: order, hidden: hidden }).then(function (r) {
      if (r.state) { S = r.state; render(); }
    });
  }

  function moveApp(pkg, dir) {
    if (!S) return;
    let order = (S.order || []).slice();
    if (!order.length) {
      order = S.apps.filter(function (a) { return a.wheel; }).map(function (a) { return a.pkg; });
    }
    const wheelSet = {};
    S.apps.forEach(function (a) { if (a.wheel) wheelSet[a.pkg] = true; });
    const idxs = [];
    order.forEach(function (p, i) { if (wheelSet[p]) idxs.push(i); });
    const pos = idxs.findIndex(function (i) { return order[i] === pkg; });
    if (pos < 0) return;
    const targetPos = pos + dir;
    if (targetPos < 0 || targetPos >= idxs.length) return;
    const a = idxs[pos], b = idxs[targetPos];
    const tmp = order[a]; order[a] = order[b]; order[b] = tmp;
    const hidden = S.apps.filter(function (x) { return x.hidden; }).map(function (x) { return x.pkg; });
    saveConfig(order, hidden).then(function () { toast('轮盘顺序已保存'); })
      .catch(function () { toast('保存失败'); });
  }

  function toggleHidden(pkg) {
    if (!S) return;
    const hidden = S.apps.filter(function (a) { return a.hidden; }).map(function (a) { return a.pkg; });
    const idx = hidden.indexOf(pkg);
    if (idx >= 0) hidden.splice(idx, 1); else hidden.push(pkg);
    const order = (S.order || []).slice();
    saveConfig(order, hidden).then(function () {
      toast(idx >= 0 ? '已恢复到轮盘' : '已从轮盘隐藏');
    }).catch(function () { toast('保存失败'); });
  }

  /* ---------- media ---------- */
  function bindUploadZone(zone, input) {
    zone.addEventListener('click', function () { input.click(); });
    zone.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); input.click(); }
    });
  }
  bindUploadZone($('#wallUpload'), $('#wallFile'));
  bindUploadZone($('#m3uUpload'), $('#m3uFile'));

  function resizeImage(file) {
    return new Promise(function (resolve, reject) {
      const img = new Image();
      const url = URL.createObjectURL(file);
      img.onload = function () {
        URL.revokeObjectURL(url);
        const maxW = 1920, maxH = 1080;
        let w = img.naturalWidth, h = img.naturalHeight;
        const scale = Math.min(1, maxW / w, maxH / h);
        w = Math.max(1, Math.round(w * scale));
        h = Math.max(1, Math.round(h * scale));
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        canvas.getContext('2d').drawImage(img, 0, 0, w, h);
        canvas.toBlob(function (blob) {
          if (blob) resolve(blob); else reject(new Error('图片转换失败'));
        }, 'image/jpeg', 0.85);
      };
      img.onerror = function () { URL.revokeObjectURL(url); reject(new Error('无法读取图片')); };
      img.src = url;
    });
  }

  $('#wallFile').addEventListener('change', function (e) {
    const file = e.target.files && e.target.files[0];
    if (!file) return;
    const prog = $('#wallProg'), bar = prog.querySelector('i'), wall = $('#wallPreview');
    prog.classList.add('show');
    bar.style.transition = 'none';
    bar.style.width = '0%';
    void bar.offsetWidth;
    bar.style.transition = 'width .8s ease';
    bar.style.width = '55%';
    wall.classList.add('busy');
    resizeImage(file).then(function (blob) {
      bar.style.width = '85%';
      return postRaw('wallpaper', blob, 'image/jpeg');
    }).then(function (r) {
      if (!r.ok) throw new Error(r.error || '上传失败');
      bar.style.width = '100%';
      toast('壁纸已应用到电视');
      return refresh();
    }).catch(function (err) {
      bar.style.width = '0%';
      toast('上传失败：' + (err.message || '错误'));
    }).then(function () {
      setTimeout(function () {
        prog.classList.remove('show');
        wall.classList.remove('busy');
        e.target.value = '';
      }, 600);
    });
  });

  $('#wallReset').addEventListener('click', function () {
    postJson('wallpaper/reset', {}).then(function () {
      toast('已恢复默认背景');
      return refresh();
    }).catch(function () { toast('重置失败'); });
  });

  $('#m3uFile').addEventListener('change', function (e) {
    const file = e.target.files && e.target.files[0];
    if (!file) return;
    const prog = $('#m3uProg'), bar = prog.querySelector('i');
    prog.classList.add('show');
    bar.style.transition = 'none';
    bar.style.width = '0%';
    void bar.offsetWidth;
    bar.style.transition = 'width .8s ease';
    bar.style.width = '40%';
    file.text().then(function (text) {
      if (text.indexOf('#EXTINF') < 0 && text.trim().indexOf('#EXTM3U') !== 0) {
        throw new Error('不是有效的 M3U 文件');
      }
      bar.style.width = '80%';
      return postRaw('kodi/playlist', text, 'text/plain; charset=utf-8');
    }).then(function (r) {
      if (!r.ok) {
        if (r.needPermission) throw new Error('请在电视上允许「存储」权限后重试');
        throw new Error(r.error || '写入失败');
      }
      bar.style.width = '100%';
      toast('已上传 · ' + (r.channels || 0) + ' 个频道 · 重启 Kodi 生效');
    }).catch(function (err) {
      bar.style.width = '0%';
      toast('上传失败：' + (err.message || '错误'));
    }).then(function () {
      setTimeout(function () {
        prog.classList.remove('show');
        e.target.value = '';
      }, 900);
    });
  });

  /* ---------- settings ---------- */
  const toggleNames = { sounds: '按键音效', effects: '柔和动效', glow: '背景光晕', island: '正在播放状态条', saver: '翻页时钟屏保' };
  $$('[data-toggle]').forEach(function (row) {
    row.addEventListener('click', function () {
      if (!S) return;
      const key = row.dataset.toggle;
      const cur = !!(S.prefs && S.prefs[key]);
      const payload = {};
      payload[key] = !cur;
      postJson('settings', payload).then(function (r) {
        if (r.prefs) { S.prefs = r.prefs; render(); }
        toast(toggleNames[key] + (cur ? ' 已关闭' : ' 已开启'));
      }).catch(function () { toast('设置失败'); });
    });
  });

  const sysNames = { network: '打开网络设置', cast: '打开投屏', settings: '打开系统设置' };
  $$('[data-sys]').forEach(function (row) {
    row.addEventListener('click', function () {
      const action = row.dataset.sys;
      postJson('system', { action: action }).then(function () {
        toast(sysNames[action] || '已发送');
      }).catch(function () { toast('操作失败'); });
    });
  });

  /* ---------- power sheet ---------- */
  function openSheet(id) { const s = $('#' + id); if (s) s.classList.add('show'); }
  function closeSheets() { $$('.sheet').forEach(function (s) { s.classList.remove('show'); }); }
  $$('.sheet [data-close]').forEach(function (el) { el.addEventListener('click', closeSheets); });
  const cityRow = $('#wxCityRow');
  const cityInput = $('#wxCityInput');
  if (cityRow && cityInput) {
    cityRow.addEventListener('click', function () {
      cityInput.value = (S && S.prefs && S.prefs.weatherCity) || '';
      openSheet('sheet-city');
    });
    const saveCity = function (name) {
      const city = String(name || '').trim();
      if (!city) { toast('请输入城市名'); return; }
      postJson('settings', { weatherCity: city }).then(function (r) {
        if (r.prefs) { S.prefs = r.prefs; render(); }
        closeSheets();
        toast('天气地区已设为 ' + city);
      }).catch(function () { toast('设置失败'); });
    };
    $('#wxCitySave').addEventListener('click', function () { saveCity(cityInput.value); });
    $('#wxCityAuto').addEventListener('click', function () {
      postJson('settings', { weatherCityAuto: true }).then(function (r) {
        if (r.prefs) { S.prefs = r.prefs; render(); }
        closeSheets();
        toast('已设为自动定位（按网络）');
      }).catch(function () { toast('设置失败'); });
    });
    cityInput.addEventListener('keydown', function (e) {
      if (e.key === 'Enter') { e.preventDefault(); saveCity(cityInput.value); }
    });
    $$('#wxCityQuick .pillBtn').forEach(function (b) {
      b.addEventListener('click', function () { saveCity(b.textContent); });
    });
  }
  $('#qPower').addEventListener('click', function () { openSheet('sheet-power'); });
  $('#powerRow').addEventListener('click', function () { openSheet('sheet-power'); });
  $('#rebootBtn').addEventListener('click', function () {
    closeSheets();
    postJson('system', { action: 'reboot' }).then(function () { toast('已发送：重启'); })
      .catch(function () { toast('操作失败'); });
  });
  $('#powerBtn').addEventListener('click', function () {
    closeSheets();
    postJson('system', { action: 'power_off' }).then(function () { toast('已发送：关机'); })
      .catch(function () { toast('操作失败'); });
  });

  /* ---------- boot ---------- */
  const initialTab = (location.hash || '').replace('#', '');
  if (['remote', 'apps', 'media', 'settings'].indexOf(initialTab) >= 0) setTab(initialTab);
  refresh();
  setInterval(function () { if (!document.hidden) refresh(); }, 5000);
  document.addEventListener('visibilitychange', function () {
    if (!document.hidden) refresh();
  });
})();
