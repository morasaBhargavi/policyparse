// ============= state =============
const $ = (id) => document.getElementById(id);
let TOKEN = localStorage.getItem('pp_token') || null;
let EMAIL = localStorage.getItem('pp_email') || null;
let SELECTED_ID = null;
let POLICIES_CACHE = [];
let CMP_SELECTION = new Set();
let chartGrades = null;
let chartScatter = null;

// ============= boot =============
document.addEventListener('DOMContentLoaded', () => {
  // Stale token without email = not really signed in
  if (TOKEN && !EMAIL) { TOKEN = null; localStorage.removeItem('pp_token'); }
  if (location.hash === '#app') enterApp();
  else showAuthState();
  setupDropzone();
});

// ============= toast =============
function toast(msg, kind='') {
  const t = $('toast'); t.textContent = msg; t.className = 'toast ' + kind; t.hidden = false;
  clearTimeout(window._tt); window._tt = setTimeout(() => t.hidden = true, 3000);
}

// ============= auth =============
function authHeaders(extra = {}) {
  return { ...extra, ...(TOKEN ? { Authorization: 'Bearer ' + TOKEN } : {}) };
}
async function api(path, opts = {}) {
  const r = await fetch(path, { ...opts, headers: { ...(opts.headers||{}), ...authHeaders() } });
  const ct = r.headers.get('content-type') || '';
  if (!r.ok) {
    const txt = ct.includes('json') ? JSON.stringify(await r.json()) : await r.text();
    throw new Error('HTTP '+r.status+' · '+txt);
  }
  if (ct.includes('json')) return r.json();
  if (ct.includes('text')) return r.text();
  return r.blob();
}
async function authBody(path) {
  const body = JSON.stringify({ email: $('email').value, password: $('password').value });
  const r = await fetch(path, { method:'POST', headers:{'Content-Type':'application/json'}, body });
  const j = await r.json();
  if (!r.ok) throw new Error(j.error || 'auth failed');
  TOKEN = j.token; EMAIL = $('email').value;
  localStorage.setItem('pp_token', TOKEN); localStorage.setItem('pp_email', EMAIL);
  showAuthState();
  await refreshAll();
  toast('Signed in as ' + EMAIL, 'ok');
}
async function register() { try { await authBody('/api/auth/register'); } catch(e) { toast(e.message, 'err'); } }
async function login()    { try { await authBody('/api/auth/login');    } catch(e) { toast(e.message, 'err'); } }
function logout() {
  TOKEN = null; EMAIL = null;
  localStorage.removeItem('pp_token'); localStorage.removeItem('pp_email');
  POLICIES_CACHE = []; SELECTED_ID = null;
  showAuthState(); refreshAll();
  toast('Signed out', 'ok');
}
function showAuthState() {
  $('userBadge').textContent = EMAIL || 'not signed in';
  $('authBox').hidden = !!TOKEN;
  $('logoutBtn').hidden = !TOKEN;
}

// ============= navigation =============
function enterApp() {
  document.body.classList.add('app-mode');
  $('landing').hidden = true;
  if (!TOKEN) {
    $('authgate').hidden = false;
    $('app').hidden = true;
  } else {
    $('authgate').hidden = true;
    $('app').hidden = false;
    refreshAll();
  }
  history.replaceState(null,'','#app');
}
function exitApp() {
  document.body.classList.remove('app-mode');
  $('landing').hidden = false; $('app').hidden = true; $('authgate').hidden = true;
  history.replaceState(null,'','#');
  window.scrollTo(0,0);
}
async function gateRegister() {
  $('gate-msg').textContent = 'Creating account…';
  try {
    const body = JSON.stringify({ email: $('gate-email').value, password: $('gate-password').value });
    const r = await fetch('/api/auth/register', {method:'POST',headers:{'Content-Type':'application/json'},body});
    const j = await r.json();
    if (!r.ok) {
      if (String(j.error||'').toLowerCase().includes('already')) {
        $('gate-msg').textContent = 'Account exists — signing in instead…';
        return gateLogin();
      }
      throw new Error(j.error || 'register failed');
    }
    TOKEN = j.token; EMAIL = $('gate-email').value;
    localStorage.setItem('pp_token', TOKEN); localStorage.setItem('pp_email', EMAIL);
    $('authgate').hidden = true; $('app').hidden = false;
    showAuthState();
    showTab('overview');
    toast('Welcome, ' + EMAIL, 'ok');
    refreshAll().catch(e => toast(e.message, 'err'));
  } catch(e) { $('gate-msg').textContent = e.message; }
}
async function gateLogin() {
  $('gate-msg').textContent = 'Signing in…';
  try {
    const body = JSON.stringify({ email: $('gate-email').value, password: $('gate-password').value });
    const r = await fetch('/api/auth/login', {method:'POST',headers:{'Content-Type':'application/json'},body});
    const j = await r.json(); if (!r.ok) throw new Error(j.error || 'login failed');
    TOKEN = j.token; EMAIL = $('gate-email').value;
    localStorage.setItem('pp_token', TOKEN); localStorage.setItem('pp_email', EMAIL);
    // Reveal the dashboard FIRST so even if refreshAll throws, the UI has switched
    $('authgate').hidden = true; $('app').hidden = false;
    showAuthState();
    showTab('overview');
    toast('Signed in as ' + EMAIL, 'ok');
    refreshAll().catch(e => toast(e.message, 'err'));
  } catch(e) { $('gate-msg').textContent = e.message; }
}
function showTab(name) {
  document.querySelectorAll('.nav').forEach(b => b.classList.toggle('active', b.dataset.tab === name));
  ['overview','policies','upload','compare','ask','search','leaderboard','api'].forEach(t =>
    $('pane-'+t).hidden = (t !== name));
  if (name === 'overview') refreshOverview();
  if (name === 'policies') renderPoliciesList();
  if (name === 'compare')  renderCompareSelect();
  if (name === 'ask')      renderAskPolicySelect();
  if (name === 'leaderboard') lbRun();
}

// ============= refresh =============
async function refreshAll() {
  if (!TOKEN) {
    POLICIES_CACHE = [];
    renderOverviewEmpty();
    return;
  }
  try {
    POLICIES_CACHE = await api('/api/policies');
    refreshOverview();
    renderPoliciesList();
    renderCompareSelect();
    renderAskPolicySelect();
  } catch(e) { toast(e.message, 'err'); }
}

function renderOverviewEmpty() {
  $('kpiCount').textContent = '0';
  $('kpiCoverage').textContent = '—';
  $('kpiRisk').textContent = '—';
  $('kpiAnoms').textContent = '—';
  $('recentList').innerHTML = '<div class="muted" style="padding:24px">Sign in and upload a policy to see your dashboard.</div>';
  $('recCount').textContent = '';
  drawCharts([]);
}

async function refreshOverview() {
  if (!TOKEN) { renderOverviewEmpty(); return; }
  const list = POLICIES_CACHE;
  $('kpiCount').textContent = list.length;
  const totalCov = list.reduce((s,p)=> s + Number(p.coverageAmount||0), 0);
  $('kpiCoverage').textContent = totalCov ? '₹ ' + fmtIN(totalCov) : '—';

  // need detail for risk + anomalies — fetch in parallel for completed only
  const completed = list.filter(p => p.extractionStatus === 'COMPLETED');
  let risks = []; let anoms = 0;
  for (const p of completed) {
    try {
      const d = await api('/api/policies/'+p.id);
      risks.push({grade: d.risk?.grade || '—', score: d.risk?.score || 0, p});
      anoms += (d.anomalies?.length || 0);
    } catch(e) {}
  }
  if (risks.length) {
    const avg = Math.round(risks.reduce((s,r)=>s+r.score,0)/risks.length);
    $('kpiRisk').textContent = avg + '/100';
  } else $('kpiRisk').textContent = '—';
  $('kpiAnoms').textContent = anoms;

  // recent
  const recent = list.slice(0, 6);
  $('recCount').textContent = list.length + ' total';
  $('recentList').innerHTML = recent.length === 0
    ? '<div class="muted" style="padding:18px">No policies yet — upload one to get started.</div>'
    : recent.map(p => policyCardHtml(p)).join('');

  drawCharts(risks, list);
}

function drawCharts(risks, all=[]) {
  const grades = {A:0,B:0,C:0,D:0,E:0};
  risks.forEach(r => { if (grades[r.grade] !== undefined) grades[r.grade]++; });
  const ctxG = $('chartGrades');
  if (chartGrades) chartGrades.destroy();
  chartGrades = new Chart(ctxG, {
    type: 'bar',
    data: {
      labels: ['A','B','C','D','E'],
      datasets: [{
        label: 'policies',
        data: [grades.A,grades.B,grades.C,grades.D,grades.E],
        backgroundColor: ['#22c55e','#5b8def','#f59e0b','#fb7185','#ef4444'],
        borderRadius: 6
      }]
    },
    options: chartOpts({ legend: false, yTicks: true })
  });

  const points = all.filter(p=> p.coverageAmount && p.annualPremium)
    .map(p=> ({ x: Number(p.coverageAmount), y: Number(p.annualPremium), label: p.productName || ('#'+p.id) }));
  const ctxS = $('chartScatter');
  if (chartScatter) chartScatter.destroy();
  chartScatter = new Chart(ctxS, {
    type: 'scatter',
    data: {
      datasets: [{
        label: 'policies',
        data: points,
        backgroundColor: 'rgba(91,141,239,.7)',
        borderColor: '#7aa6ff',
        pointRadius: 7, pointHoverRadius: 9
      }]
    },
    options: chartOpts({
      legend: false,
      tooltip: ctx => `${ctx.raw.label}: ₹${fmtIN(ctx.raw.x)} cov / ₹${fmtIN(ctx.raw.y)} prem`,
      xLabel: 'Coverage (₹)', yLabel: 'Premium (₹/yr)'
    })
  });
}
function chartOpts({ legend=true, yTicks=false, tooltip, xLabel, yLabel }={}) {
  return {
    responsive: true, maintainAspectRatio: true,
    plugins: {
      legend: { display: legend, labels: { color: '#8a93a6' } },
      tooltip: { callbacks: tooltip ? { label: tooltip } : {} }
    },
    scales: {
      x: { ticks: { color: '#5d6678', callback: v => fmtCompact(v) },
           grid: { color: '#1f2632' }, title: { display: !!xLabel, text: xLabel||'', color: '#8a93a6' } },
      y: { ticks: { color: '#5d6678', display: yTicks || !!yLabel, callback: v => fmtCompact(v) },
           grid: { color: '#1f2632' }, title: { display: !!yLabel, text: yLabel||'', color: '#8a93a6' } }
    }
  };
}

function policyCardHtml(p, opts={}) {
  const sel = opts.selectable && CMP_SELECTION.has(p.id) ? ' selected' : '';
  const onclick = opts.selectable ? `onclick="cmpToggle(${p.id})"` : `onclick="openDetail(${p.id})"`;
  const status = p.extractionStatus || 'PENDING';
  const pillCls = status === 'COMPLETED' ? 'ok' : status === 'FAILED' ? 'err' : status === 'EXTRACTING' ? 'info' : 'warn';
  return `<div class="policy-card${sel}" ${onclick}>
    <div class="pc-top">
      <div>
        <div class="pc-id">#${p.id} · ${escapeHtml(p.originalFilename||'')}</div>
        <div class="pc-name">${escapeHtml(p.productName || p.insurer || '— pending extraction —')}</div>
      </div>
      <span class="pill ${pillCls}">${status}</span>
    </div>
    <div class="pc-meta">
      <span>🏢 ${escapeHtml(p.insurer || '—')}</span>
      <span>🛡 ${escapeHtml(p.policyType || '—')}</span>
    </div>
    <div class="pc-row"><span>Coverage</span><b>${money(p.coverageAmount, p.currency)}</b></div>
    <div class="pc-row"><span>Premium</span><b>${money(p.annualPremium, p.currency)}</b></div>
    ${p.claimRatio ? `<div class="pc-row"><span>Claim ratio</span><b>${(p.claimRatio*100).toFixed(1)}%</b></div>` : ''}
  </div>`;
}

function renderPoliciesList() {
  if (!TOKEN) { $('policiesList').innerHTML = '<div class="muted">Sign in to view your policies.</div>'; return; }
  if (POLICIES_CACHE.length === 0) {
    $('policiesList').innerHTML = '<div class="muted" style="padding:18px">No policies — try the Upload tab.</div>';
    return;
  }
  $('policiesList').innerHTML = POLICIES_CACHE.map(p => policyCardHtml(p)).join('');
}

async function openDetail(id) {
  SELECTED_ID = id;
  showTab('policies');
  $('detailPane').hidden = false;
  $('detailBody').innerHTML = '<div class="muted">Loading…</div>';
  try {
    const d = await api('/api/policies/'+id);
    $('detailTitle').textContent = `Policy #${id} · ${d.summary.productName || d.summary.originalFilename}`;
    $('detailBody').innerHTML = renderDetail(d);
  } catch(e) { $('detailBody').textContent = e.message; }
}
function closeDetail() { $('detailPane').hidden = true; SELECTED_ID = null; }
async function reextract() {
  if (!SELECTED_ID) return;
  try { await api('/api/policies/'+SELECTED_ID+'/reextract', {method:'POST'}); toast('Re-extraction queued', 'ok'); pollDetail(SELECTED_ID); } catch(e) { toast(e.message,'err'); }
}
async function pollDetail(id) {
  for (let i=0;i<15;i++) {
    await new Promise(r => setTimeout(r, 1500));
    try {
      const d = await api('/api/policies/'+id);
      if (['COMPLETED','FAILED'].includes(d.summary.extractionStatus)) {
        if (id === SELECTED_ID) $('detailBody').innerHTML = renderDetail(d);
        await refreshAll();
        return;
      }
    } catch(e) { return; }
  }
}

function renderDetail(d) {
  const s = d.summary;
  const r = d.risk || {};
  const gradeCls = 'g'+(r.grade || 'A');
  const status = s.extractionStatus;
  const statusCls = status === 'COMPLETED' ? 'ok' : status === 'FAILED' ? 'err' : 'warn';
  return `
    <div class="detail-grid">
      <div class="dfield"><div class="lbl">Insurer</div><div class="val">${escapeHtml(s.insurer || '—')}</div></div>
      <div class="dfield"><div class="lbl">Product</div><div class="val">${escapeHtml(s.productName || '—')}</div></div>
      <div class="dfield"><div class="lbl">Type</div><div class="val">${escapeHtml(s.policyType || '—')}</div></div>
      <div class="dfield"><div class="lbl">Status</div><div class="val"><span class="pill ${statusCls}">${status}</span></div></div>
      <div class="dfield"><div class="lbl">Coverage</div><div class="val">${money(s.coverageAmount, s.currency)}</div></div>
      <div class="dfield"><div class="lbl">Annual premium</div><div class="val">${money(s.annualPremium, s.currency)}</div></div>
      <div class="dfield"><div class="lbl">Claim ratio</div><div class="val">${s.claimRatio ? (s.claimRatio*100).toFixed(1)+'%' : '—'}</div></div>
      <div class="dfield"><div class="lbl">Waiting period</div><div class="val">${s.waitingPeriodDays != null ? s.waitingPeriodDays+' days' : '—'}</div></div>
      <div class="dfield"><div class="lbl">Risk score</div><div class="val">${r.score != null ? r.score+'/100' : '—'}</div></div>
      <div class="dfield"><div class="lbl">Risk grade</div><div class="val"><span class="grade ${gradeCls}">${r.grade || '—'}</span></div></div>
      <div class="dfield"><div class="lbl">Anomalies</div><div class="val">${(d.anomalies||[]).length}</div></div>
      <div class="dfield"><div class="lbl">Sub-limits</div><div class="val">${(d.subLimits||[]).length}</div></div>
    </div>

    ${(d.anomalies||[]).length ? `
      <h3 style="margin-top:22px">Flagged anomalies</h3>
      <div class="chip-list" style="margin-top:8px">
        ${d.anomalies.map(a => `<span class="chip warn">⚠ ${escapeHtml(a)}</span>`).join('')}
      </div>` : ''}

    ${(d.exclusions||[]).length ? `
      <h3 style="margin-top:22px">Exclusions (${d.exclusions.length})</h3>
      <div class="chip-list" style="margin-top:8px">
        ${d.exclusions.map(e => `<span class="chip">${escapeHtml(e)}</span>`).join('')}
      </div>` : ''}

    ${(d.subLimits||[]).length ? `
      <h3 style="margin-top:22px">Sub-limits</h3>
      <table class="cmp-table"><thead><tr><th>Category</th><th>Amount</th><th>Note</th></tr></thead>
      <tbody>${d.subLimits.map(sl => `<tr><td>${escapeHtml(sl.category||'')}</td><td>${money(sl.amount,'INR')}</td><td>${escapeHtml(sl.note||'')}</td></tr>`).join('')}</tbody>
      </table>` : ''}

    <h3 style="margin-top:22px">Plain-language summary</h3>
    <div class="row" style="margin-top:8px">
      <select id="detailLang"><option>English</option><option>Hindi</option></select>
      <button class="btn btn-primary btn-sm" onclick="loadSummary()">Generate</button>
    </div>
    <div class="answer-box" id="detailSummary" style="margin-top:10px">${
      Object.keys(d.plainSummaries||{}).length === 0 ? '<span class="muted">No summary yet — pick a language and generate.</span>'
        : Object.entries(d.plainSummaries).map(([k,v])=>`<div><b>${k}:</b> ${escapeHtml(v)}</div>`).join('<br>')
    }</div>
  `;
}

async function loadSummary() {
  if (!SELECTED_ID) return;
  const lang = $('detailLang').value;
  $('detailSummary').innerHTML = '<span class="muted">Generating…</span>';
  try {
    const j = await api('/api/policies/'+SELECTED_ID+'/summary?language='+encodeURIComponent(lang));
    $('detailSummary').innerHTML = `<b>${escapeHtml(j.language)}:</b> ${escapeHtml(j.summary)}`;
  } catch(e) { $('detailSummary').innerHTML = '<span class="muted">'+escapeHtml(e.message)+'</span>'; }
}

// ============= Upload =============
let pendingFiles = [];
function setupDropzone() {
  const dz = $('dropzone'); const fi = $('fileInput');
  dz.addEventListener('click', () => fi.click());
  fi.addEventListener('change', () => { pendingFiles = Array.from(fi.files); paintUploadStatus(); });
  ['dragover','dragenter'].forEach(ev => dz.addEventListener(ev, e => { e.preventDefault(); dz.classList.add('drag'); }));
  ['dragleave','drop'].forEach(ev => dz.addEventListener(ev, e => { e.preventDefault(); dz.classList.remove('drag'); }));
  dz.addEventListener('drop', e => { pendingFiles = Array.from(e.dataTransfer.files).filter(f=>f.type==='application/pdf' || /\.pdf$/i.test(f.name)); paintUploadStatus(); });
}
function paintUploadStatus() {
  $('uploadBtn').disabled = pendingFiles.length === 0;
  $('uploadStatus').textContent = pendingFiles.length === 0 ? '' :
    pendingFiles.length + ' file(s) ready · ' + pendingFiles.map(f=>f.name).join(', ');
}
async function doUpload() {
  if (!TOKEN) { toast('Sign in first','err'); return; }
  if (pendingFiles.length === 0) return;
  $('uploadBtn').disabled = true;
  try {
    if (pendingFiles.length === 1) {
      const fd = new FormData(); fd.append('file', pendingFiles[0]);
      const r = await fetch('/api/policies', {method:'POST', headers: authHeaders(), body: fd});
      const j = await r.json(); if (!r.ok) throw new Error(j.error || 'upload failed');
      toast('Uploaded #'+j.id, 'ok'); pollDetail(j.id);
    } else {
      const fd = new FormData(); pendingFiles.forEach(f => fd.append('files', f));
      const r = await fetch('/api/policies/bulk', {method:'POST', headers: authHeaders(), body: fd});
      const j = await r.json(); if (!r.ok) throw new Error(j.error || 'upload failed');
      toast(j.queued+' queued', 'ok');
    }
    pendingFiles = []; $('fileInput').value = ''; paintUploadStatus();
    await refreshAll();
    showTab('policies');
  } catch(e) { toast(e.message, 'err'); }
  finally { $('uploadBtn').disabled = false; }
}

// ============= Compare =============
function renderCompareSelect() {
  if (!TOKEN || POLICIES_CACHE.length === 0) {
    $('compareSelect').innerHTML = '<div class="muted">No policies to compare yet.</div>';
    paintCmpBar(); return;
  }
  $('compareSelect').innerHTML = POLICIES_CACHE.map(p => policyCardHtml(p, {selectable:true})).join('');
  paintCmpBar();
}
function cmpToggle(id) {
  CMP_SELECTION.has(id) ? CMP_SELECTION.delete(id) : CMP_SELECTION.add(id);
  renderCompareSelect();
}
function paintCmpBar() {
  $('cmpSelected').textContent = CMP_SELECTION.size + ' selected' + (CMP_SELECTION.size < 2 ? ' · need ≥ 2' : '');
}
async function compareRun(format) {
  const ids = Array.from(CMP_SELECTION);
  if (ids.length < 2) { toast('Select at least 2 policies', 'err'); return; }
  const path = format === 'json' ? '/api/policies/compare' : '/api/policies/compare/'+format;
  try {
    const r = await fetch(path, {method:'POST', headers: authHeaders({'Content-Type':'application/json'}),
      body: JSON.stringify({policyIds: ids})});
    if (!r.ok) throw new Error(await r.text());
    if (format === 'json') {
      const j = await r.json();
      $('compareResult').hidden = false;
      $('compareTable').innerHTML = renderCompareTable(j);
    } else {
      const blob = await r.blob();
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob); a.download = 'comparison.'+format; a.click();
      URL.revokeObjectURL(a.href);
      toast('Downloaded comparison.'+format+' ('+blob.size+' bytes)', 'ok');
    }
  } catch(e) { toast(e.message, 'err'); }
}
function renderCompareTable(rep) {
  const rows = rep.rows;
  const verdict = (id, kind) => id ? `<span class="pill ok">${kind}</span>` : '';
  return `<table class="cmp-table">
    <thead><tr><th>Policy</th><th>Coverage</th><th>Premium</th><th>₹/lakh</th><th>Claim ratio</th><th>Waiting</th><th>Verdicts</th></tr></thead>
    <tbody>${rows.map(r => `<tr>
      <td>#${r.policyId} · ${escapeHtml(r.insurer||'—')} / ${escapeHtml(r.productName||'—')}</td>
      <td>${money(r.coverageAmount, r.currency)}</td>
      <td>${money(r.annualPremium, r.currency)}</td>
      <td class="${r.policyId === rep.bestValuePolicyId ? 'win' : ''}">${r.premiumPerLakh ? '₹ '+fmtIN(r.premiumPerLakh) : '—'}</td>
      <td>${r.claimRatio ? (r.claimRatio*100).toFixed(1)+'%' : '—'}</td>
      <td>${r.waitingPeriodDays != null ? r.waitingPeriodDays+'d' : '—'}</td>
      <td>${[
          r.policyId === rep.bestValuePolicyId ? verdict(1,'best value') : '',
          r.policyId === rep.lowestPremiumPolicyId ? verdict(1,'lowest premium') : '',
          r.policyId === rep.highestCoveragePolicyId ? verdict(1,'highest coverage') : ''
      ].join(' ')}</td>
    </tr>`).join('')}</tbody></table>
    ${rep.unionExclusions.length ? `<h4 class="muted" style="margin-top:14px">Common exclusions</h4>
      <div class="chip-list" style="margin-top:6px">${rep.unionExclusions.map(e=>`<span class="chip">${escapeHtml(e)}</span>`).join('')}</div>` : ''}`;
}

// ============= Ask =============
function renderAskPolicySelect() {
  const sel = $('askPolicy');
  if (!TOKEN || POLICIES_CACHE.length === 0) { sel.innerHTML = '<option>— upload a policy first —</option>'; return; }
  sel.innerHTML = POLICIES_CACHE.map(p =>
    `<option value="${p.id}">#${p.id} · ${escapeHtml(p.productName || p.originalFilename || '')}</option>`).join('');
}
async function askRun() {
  const id = $('askPolicy').value, q = $('askQ').value.trim();
  if (!id || !q) { toast('Pick a policy and enter a question','err'); return; }
  $('askAnswer').hidden = false;
  $('askText').textContent = 'Thinking…';
  $('askExcerpts').innerHTML = '';
  try {
    const r = await fetch('/api/policies/'+id+'/ask', {method:'POST',
      headers: authHeaders({'Content-Type':'application/json'}),
      body: JSON.stringify({question:q})});
    const j = await r.json(); if (!r.ok) throw new Error(j.error||'ask failed');
    $('askText').textContent = j.answer || j.error || '—';
    $('askCit').textContent = j.citations ? 'cited chunks: ['+j.citations.join(', ')+']' : '';
    $('askExcerpts').innerHTML = (j.excerpts||[]).map(e =>
      `<div class="excerpt"><b>chunk #${e.chunk} · score ${e.score?.toFixed?.(2) ?? e.score}</b><br>${escapeHtml(e.text)}</div>`).join('');
  } catch(e) { $('askText').textContent = e.message; }
}

// ============= Search =============
async function searchRun() {
  const q = $('searchQ').value.trim();
  if (!q) return;
  $('searchHits').innerHTML = '<div class="muted">searching…</div>';
  try {
    const j = await api('/api/policies/search?q='+encodeURIComponent(q));
    $('searchMeta').textContent = j.ready ? `${j.hits.length} hits` :
      'Elasticsearch not enabled — set ELASTICSEARCH_ENABLED=true and point to a running ES instance.';
    $('searchHits').innerHTML = j.hits.length === 0
      ? (j.ready ? '<div class="muted">No results.</div>' : '')
      : j.hits.map(h => `<div class="hit">
          <div><b>policy #${h.policyId}</b> · score ${h.score?.toFixed?.(3) ?? h.score}</div>
          ${h.snippet ? `<div style="margin-top:6px">…${h.snippet}…</div>` : ''}
        </div>`).join('');
  } catch(e) { $('searchHits').innerHTML = '<div class="muted">'+escapeHtml(e.message)+'</div>'; }
}

// ============= Leaderboard =============
async function lbRun() {
  if (!TOKEN) { $('lbTable').innerHTML = '<div class="muted">Sign in to view.</div>'; return; }
  try {
    const rows = await api('/api/policies/leaderboard?sort='+$('lbSort').value);
    if (rows.length === 0) { $('lbTable').innerHTML = '<div class="muted">No policies yet.</div>'; return; }
    $('lbTable').innerHTML = `<table class="lb-table">
      <thead><tr><th>#</th><th>Insurer</th><th>Product</th><th>Coverage</th><th>Premium</th><th>₹/lakh</th><th>Claim ratio</th><th>Risk</th></tr></thead>
      <tbody>${rows.map((r,i) => `<tr>
        <td>${i+1}</td>
        <td>${escapeHtml(r.insurer||'—')}</td>
        <td>${escapeHtml(r.productName||'—')}</td>
        <td>${money(r.coverageAmount,'INR')}</td>
        <td>${money(r.annualPremium,'INR')}</td>
        <td>${r.premiumPerLakh ? '₹ '+fmtIN(r.premiumPerLakh) : '—'}</td>
        <td>${r.claimRatio ? (r.claimRatio*100).toFixed(1)+'%' : '—'}</td>
        <td><span class="grade g${r.riskGrade||'A'}">${r.riskGrade||'—'}</span> ${r.riskScore}/100</td>
      </tr>`).join('')}</tbody></table>`;
  } catch(e) { $('lbTable').innerHTML = '<div class="muted">'+escapeHtml(e.message)+'</div>'; }
}

// ============= helpers =============
function fmtIN(n) {
  if (n == null || n === '') return '—';
  const num = Number(n);
  if (Number.isNaN(num)) return String(n);
  return num.toLocaleString('en-IN');
}
function fmtCompact(n) {
  if (n == null) return '';
  const num = Number(n);
  if (num >= 1e7) return '₹' + (num/1e7).toFixed(1) + 'Cr';
  if (num >= 1e5) return '₹' + (num/1e5).toFixed(1) + 'L';
  if (num >= 1e3) return '₹' + (num/1e3).toFixed(0) + 'K';
  return '₹' + num;
}
function money(v, ccy) {
  if (v == null || v === '') return '<span class="muted">—</span>';
  return (ccy ? ccy + ' ' : '') + fmtIN(v);
}
function escapeHtml(s) { return String(s).replace(/[<>&"']/g, c => ({'<':'&lt;','>':'&gt;','&':'&amp;','"':'&quot;',"'":'&#39;'}[c])); }
