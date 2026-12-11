<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <title>게임 - 테이블 카드 배틀</title>
    <style>
        body { font-family: sans-serif; margin: 0; background: #f4f1ea; color: #222; }
        .wrap { display: flex; gap: 16px; max-width: 1180px; margin: 12px auto; padding: 0 12px; }
        .main { flex: 1; min-width: 0; }
        .side { width: 280px; }
        .topbar { display: flex; gap: 14px; align-items: center; flex-wrap: wrap; background: #fff; border-radius: 8px; padding: 8px 12px; }
        .timer { font-size: 22px; font-weight: bold; min-width: 70px; }
        .timer.low { color: #c0392b; }
        .fatigue { color: #fff; background: #8e44ad; border-radius: 4px; padding: 2px 8px; }
        .table { position: relative; width: 640px; height: 520px; margin: 12px auto; }
        .felt { position: absolute; left: 120px; top: 90px; width: 400px; height: 340px; border-radius: 50%;
                background: #2e7d4f; box-shadow: inset 0 0 30px rgba(0,0,0,.35); }
        .center { position: absolute; left: 220px; top: 190px; width: 200px; text-align: center; color: #fff; }
        .center .last { font-size: 18px; font-weight: bold; margin: 4px 0; }
        .center .small { font-size: 13px; opacity: .9; }
        .dir { font-size: 18px; }
        .seat { position: absolute; width: 150px; transform: translate(-50%, -50%); background: #fff; border: 2px solid #ccc;
                border-radius: 10px; padding: 6px 8px; font-size: 13px; box-sizing: border-box; }
        .seat.turn { border-color: #e67e22; box-shadow: 0 0 0 3px rgba(230,126,34,.35); }
        .seat.me { background: #eef5ff; }
        .seat.dead { filter: grayscale(1); opacity: .55; }
        .seat.targetable { cursor: pointer; border-color: #c0392b; border-style: dashed; }
        .seat.targeted { background: #fdecea; border-color: #c0392b; border-style: solid; }
        .seat .name { font-weight: bold; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
        .god.used { opacity: .35; text-decoration: line-through; }
        .hpbar { height: 8px; background: #eee; border-radius: 4px; margin: 3px 0; }
        .hpbar > div { height: 100%; background: #27ae60; border-radius: 4px; }
        .badge { display: inline-block; font-size: 11px; border-radius: 3px; padding: 0 4px; margin-left: 2px; }
        .badge.bot { background: #ddd; } .badge.guard { background: #f9e79f; } .badge.rank { background: #555; color: #fff; }
        .panel { background: #fff; border-radius: 8px; padding: 10px 12px; margin-top: 8px; }
        .hand { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px; }
        .card { border: 2px solid #999; border-radius: 8px; padding: 6px; width: 118px; min-height: 92px; background: #fff;
                cursor: pointer; font-size: 12px; position: relative; }
        .card .cname { font-weight: bold; font-size: 14px; }
        .card .cat { color: #666; }
        .card.disabled { opacity: .4; cursor: not-allowed; }
        .card.main { box-shadow: 0 0 0 3px #e67e22; }
        .card.magicSel { box-shadow: 0 0 0 3px #8e44ad; }
        .card.swapSel { box-shadow: 0 0 0 3px #2980b9; }
        .card .tag { position: absolute; top: -9px; right: 4px; background: #333; color: #fff; border-radius: 3px; padding: 0 4px; font-size: 11px; }
        .ATTACK { border-color: #c0392b; } .DEFENSE { border-color: #2980b9; }
        .HEAL { border-color: #27ae60; } .MAGIC { border-color: #8e44ad; }
        .controls { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; margin-top: 8px; }
        .hint { color: #555; font-size: 13px; }
        .error { color: #c0392b; min-height: 1.2em; }
        .logs { font-size: 12px; max-height: 460px; overflow-y: auto; }
        .logs div { border-bottom: 1px solid #eee; padding: 2px 0; }
        .modal { position: fixed; inset: 0; background: rgba(0,0,0,.45); display: none; align-items: center; justify-content: center; }
        .modal.show { display: flex; }
        .dialog { background: #fff; border-radius: 10px; padding: 18px 22px; width: 360px; }
        .dialog h3 { margin-top: 0; }
        .dialog .btns { display: flex; gap: 10px; margin-top: 12px; }
        button { padding: 6px 14px; font-size: 14px; cursor: pointer; }
        button.primary { background: #e67e22; color: #fff; border: none; border-radius: 4px; }
        button:disabled { opacity: .45; cursor: not-allowed; }
        .finished { background: #2c3e50; color: #fff; padding: 10px; border-radius: 8px; text-align: center; font-size: 18px; }
        .ranks { width: 100%; border-collapse: collapse; margin: 8px 0; }
        .ranks th, .ranks td { border-bottom: 1px solid #eee; padding: 5px 6px; text-align: left; font-size: 14px; }
        .ranks tr.me td { background: #eef5ff; font-weight: bold; }
        .ranks tr.win td:first-child { color: #e67e22; font-weight: bold; }
    </style>
</head>
<body data-ctx="${pageContext.request.contextPath}">
<div class="wrap">
    <div class="main">
        <div class="topbar">
            <span class="timer" id="timer">-</span>
            <span id="turnInfo"></span>
            <span id="fatigue"></span>
            <button id="leaveBtn">나가기</button>
            <a href="${pageContext.request.contextPath}/lobby" id="lobbyLink" style="display:none">로비로</a>
        </div>
        <div id="finished"></div>
        <div class="table" id="table">
            <div class="felt"></div>
            <div class="center">
                <div class="dir" id="dir"></div>
                <div class="small">마지막으로 낸 카드</div>
                <div class="last" id="last">-</div>
                <div class="small" id="pendingInfo"></div>
                <div class="small" id="deck"></div>
            </div>
        </div>
        <div class="panel">
            <div class="hint" id="hint"></div>
            <div class="hand" id="hand"></div>
            <div class="controls">
                <label><input type="checkbox" id="useGod" disabled> 신의 힘도 함께 사용</label>
                <span id="godTargetBox"></span>
                <button class="primary" id="playBtn" disabled>내기</button>
                <button id="resetBtn">선택 취소</button>
            </div>
            <p class="error" id="error"></p>
        </div>
    </div>
    <div class="side">
        <div class="panel">
            <b>전투 로그</b>
            <div class="logs" id="logs"></div>
        </div>
    </div>
</div>

<%-- 방어 선택창: 내가 공격 대상이고 막기 카드가 있을 때 --%>
<div class="modal" id="respondModal">
    <div class="dialog">
        <h3>공격을 받았습니다</h3>
        <p id="respondText"></p>
        <p>남은 시간: <b id="respondTimer"></b></p>
        <div id="respondMagic"></div>
        <div class="btns">
            <button class="primary" id="blockBtn">막기</button>
            <button id="takeBtn">받기</button>
        </div>
        <p class="error" id="respondError"></p>
    </div>
</div>

<%-- 결과 화면: 게임이 끝나면 순위표와 [대기실로] [로비로] --%>
<div class="modal" id="resultModal">
    <div class="dialog">
        <h3 id="resultTitle">게임 종료</h3>
        <table class="ranks">
            <thead><tr><th>순위</th><th>닉네임</th><th>신</th><th>남은 HP</th></tr></thead>
            <tbody id="resultRows"></tbody>
        </table>
        <div class="btns">
            <button class="primary" id="toRoomBtn">대기실로</button>
            <button id="toLobbyBtn">로비로</button>
        </div>
        <p class="error" id="resultError"></p>
    </div>
</div>

<script src="${pageContext.request.contextPath}/js/common.js"></script>
<script>
const gameId = new URLSearchParams(location.search).get('gameId');
const GODS = { FIRE: '화염', WATER: '물', EARTH: '땅', WIND: '바람', LIGHT: '빛', DARK: '어둠' };
const ATTACK_GODS = ['FIRE', 'WIND', 'DARK'];
const TARGET_GODS = ['FIRE', 'DARK'];
const CATS = { ATTACK: '공격', DEFENSE: '방어', HEAL: '치유', MAGIC: '마법' };

let state = null;          // 마지막으로 받은 전체 상태
let deadlineAt = 0;        // 마감 시각 (내 시계 기준 추정)
let sending = false;
// 내 선택: 메인 카드, 마법 카드, 교환으로 줄 카드, 공격 대상
let sel = { main: null, magic: null, swap: null, target: null };

const $ = id => document.getElementById(id);
const isBlock = c => c.effect === 'BLOCK' || c.effect === 'BLOCK_DRAW';
const isArmor = c => c.category === 'DEFENSE' && c.effect === 'SHIELD';
const isMain = c => c.category === 'ATTACK' || c.category === 'HEAL' || isArmor(c);
const me = () => state.players.find(p => p.seat === state.mySeat);
const myTurn = () => state && state.status === 'PLAYING' && state.phase === 'TURN'
                     && state.currentSeat === state.mySeat && me().alive;
const findCard = id => state.myHand.find(c => c.gameCardId === id);

// ---------- 폴링 ----------
async function poll() {
  try {
    const params = { gameId };
    if (state) params.since = state.stateVersion;
    const s = await api('GET', '/game/state', params);
    if (s.changed === false) return;
    const turnChanged = !state || state.stateVersion !== s.stateVersion;
    state = s;
    deadlineAt = Date.now() + s.deadlineRemainingMs;
    if (turnChanged) keepValidSelection();
    render();
  } catch (e) {
    $('error').textContent = e.message;
    // 이탈 처리되었거나 볼 수 없는 게임이면 로비로 가는 링크를 보인다
    $('lobbyLink').style.display = '';
  }
}

// 손패가 바뀌면 사라진 카드의 선택을 지운다
function keepValidSelection() {
  if (!myTurn()) { sel = { main: null, magic: null, swap: null, target: null }; return; }
  ['main', 'magic', 'swap'].forEach(k => { if (sel[k] && !findCard(sel[k])) sel[k] = null; });
}

// ---------- 그리기 ----------
function render() {
  const s = state;
  const cur = s.players.find(p => p.seat === s.currentSeat);
  $('turnInfo').textContent = '턴 ' + s.turnNo + ' · ' + (cur ? cur.nickname : '') + '의 차례'
      + (s.phase === 'RESPONSE' ? ' (방어 선택 대기)' : '');
  $('fatigue').replaceChildren();
  if (s.fatigue.active) $('fatigue').append(el('span', '피로 단계 · 턴마다 ' + s.fatigue.damage, { class: 'fatigue' }));
  $('dir').textContent = s.direction === 1 ? '↻ 시계 방향' : '↺ 반시계 방향';
  $('last').textContent = s.lastPlayed ? s.lastPlayed.cardName : '-';
  if (s.lastPlayed) {
    const by = s.players[s.lastPlayed.bySeat];
    const to = s.lastPlayed.targetSeats.map(t => s.players[t].nickname).join(', ');
    $('last').textContent = s.lastPlayed.cardName;
    $('last').title = by.nickname + (to ? ' → ' + to : '');
  }
  $('pendingInfo').textContent = s.pendingAttack
      ? s.players[s.pendingAttack.bySeat].nickname + '의 ' + s.pendingAttack.cardName + ' · 방어 선택 중' : '';
  $('deck').textContent = '덱 ' + s.deckCount + '장';
  $('finished').replaceChildren();
  if (s.status === 'FINISHED') {
    const w = s.players.find(p => p.rankNo === 1);
    $('finished').append(el('div', '게임 종료 · ' + (w ? w.nickname + ' 승리!' : ''), { class: 'finished' }));
  }
  renderSeats();
  renderHand();
  renderLogs();
  renderRespond();
  renderResult();
  tick();
}

// ---------- 결과 화면 ----------
function renderResult() {
  const s = state;
  const modal = $('resultModal');
  if (s.status !== 'FINISHED') { modal.classList.remove('show'); return; }
  const mine = me();
  $('resultTitle').textContent = mine.rankNo === 1 ? '승리했습니다!' : '게임 종료 · ' + (mine.rankNo || '-') + '등';
  const rows = [...s.players].sort((x, y) => (x.rankNo || 99) - (y.rankNo || 99)).map(p => {
    const tr = el('tr', null, { class: (p.seat === s.mySeat ? 'me' : '') + (p.rankNo === 1 ? ' win' : '') });
    tr.append(el('td', (p.rankNo || '-') + '등'));
    tr.append(el('td', p.nickname + (p.isBot ? ' (봇)' : '')));
    tr.append(el('td', (GODS[p.god] || '') + '의 신'));
    tr.append(el('td', String(p.hp)));
    return tr;
  });
  $('resultRows').replaceChildren(...rows);
  modal.classList.add('show');
}

function renderSeats() {
  const s = state, n = s.players.length;
  const table = $('table');
  table.querySelectorAll('.seat').forEach(x => x.remove());
  const needTarget = myTurn() && sel.main && findCard(sel.main) && findCard(sel.main).targetType === 'SINGLE';
  s.players.forEach(p => {
    // 내 자리를 항상 아래에 두고, 시계 방향으로 좌석 순서대로 배치
    const r = (p.seat - s.mySeat + n) % n;
    const ang = Math.PI / 2 + r * 2 * Math.PI / n;
    const x = 320 + Math.cos(ang) * 255, y = 260 + Math.sin(ang) * 205;
    let cls = 'seat';
    if (p.seat === s.currentSeat && s.status === 'PLAYING') cls += ' turn';
    if (p.seat === s.mySeat) cls += ' me';
    if (!p.alive) cls += ' dead';
    const canTarget = needTarget && p.alive && p.seat !== s.mySeat;
    if (canTarget) cls += ' targetable';
    if (sel.target === p.seat) cls += ' targeted';
    const box = el('div', null, { class: cls });
    box.style.left = x + 'px';
    box.style.top = y + 'px';
    const name = el('div', p.nickname + (p.seat === s.mySeat ? ' (나)' : ''), { class: 'name' });
    if (p.isBot) name.append(el('span', '봇', { class: 'badge bot' }));
    if (p.guard) name.append(el('span', '수호', { class: 'badge guard' }));
    if (p.rankNo) name.append(el('span', p.rankNo + '등', { class: 'badge rank' }));
    box.append(name);
    box.append(el('div', (GODS[p.god] || '') + '의 신', { class: 'god' + (p.godUsed ? ' used' : '') }));
    const bar = el('div', null, { class: 'hpbar' });
    const fill = el('div');
    fill.style.width = Math.max(0, Math.min(100, p.hp * 100 / s.startHp)) + '%';
    bar.append(fill);
    box.append(bar);
    box.append(el('div', 'HP ' + p.hp + '/' + s.startHp + ' · 실드 ' + p.shield + ' · 손패 ' + p.handCount));
    if (canTarget) box.addEventListener('click', () => { sel.target = p.seat; render(); });
    table.append(box);
  });
}

function renderHand() {
  const s = state;
  const hand = $('hand');
  hand.replaceChildren();
  const turn = myTurn();
  const noMain = !s.myHand.some(isMain);
  const main = sel.main ? findCard(sel.main) : null;
  const magic = sel.magic ? findCard(sel.magic) : null;
  s.myHand.forEach(c => {
    const card = el('div', null, { class: 'card ' + c.category });
    card.append(el('div', c.name, { class: 'cname' }));
    card.append(el('div', CATS[c.category] + (c.power ? ' · ' + c.power : ''), { class: 'cat' }));
    card.append(el('div', c.description));
    let ok = false;
    if (turn) {
      if (noMain) ok = true;                                     // 낼 카드가 없으면 아무 카드나 1장 버린다
      else if (isMain(c)) ok = true;
      else if (c.category === 'MAGIC' && main && magicFits(c, main)) ok = true;
      else if (magic && magic.effect === 'CARD_SWAP' && c.gameCardId !== sel.main && c.gameCardId !== sel.magic) ok = true;
    }
    if (!ok) card.classList.add('disabled');
    if (c.gameCardId === sel.main) { card.classList.add('main'); card.append(el('span', noMain ? '버림' : '낼 카드', { class: 'tag' })); }
    if (c.gameCardId === sel.magic) { card.classList.add('magicSel'); card.append(el('span', '마법', { class: 'tag' })); }
    if (c.gameCardId === sel.swap) { card.classList.add('swapSel'); card.append(el('span', '줄 카드', { class: 'tag' })); }
    if (ok) card.addEventListener('click', () => pickCard(c, noMain));
    hand.append(card);
  });

  // 신의 힘
  const god = me().god;
  const godOk = turn && main && !me().godUsed && isMain(main)
      && (ATTACK_GODS.includes(god) ? main.category === 'ATTACK' : main.category !== 'ATTACK');
  const useGod = $('useGod');
  useGod.disabled = !godOk;
  if (!godOk) useGod.checked = false;
  const recast = magic && magic.effect === 'GOD_RECAST';
  const godTargetBox = $('godTargetBox');
  const needGodTarget = (useGod.checked || recast) && TARGET_GODS.includes(god);
  if (needGodTarget) {
    if (!godTargetBox.querySelector('select')) {
      const select = el('select', null, { id: 'godTarget' });
      select.append(el('option', '신의 스킬 대상', { value: '' }));
      s.players.filter(p => p.alive && p.seat !== s.mySeat)
        .forEach(p => select.append(el('option', p.nickname, { value: p.seat })));
      godTargetBox.replaceChildren(select);
    }
  } else {
    godTargetBox.replaceChildren();
  }

  $('playBtn').disabled = !turn || !sel.main || sending;
  $('playBtn').textContent = noMain && turn ? '버리고 넘기기' : '내기';
  $('hint').textContent = hintText(turn, noMain, main, magic);
}

function hintText(turn, noMain, main, magic) {
  const s = state;
  if (s.status !== 'PLAYING') return '게임이 끝났습니다.';
  if (s.phase === 'RESPONSE') return '방어 선택을 기다리는 중입니다.';
  if (!me().alive) return '탈락했습니다. 관전 중입니다.';
  if (!turn) return '다른 사람의 차례입니다.';
  if (noMain) return '낼 수 있는 메인 카드가 없습니다. 버릴 카드 1장을 고르세요.';
  if (!main) return '낼 카드를 고르세요. (마법 카드는 메인 카드를 먼저 고른 뒤 짝이 맞으면 고를 수 있어요)';
  if (main.targetType === 'SINGLE' && sel.target === null) return '공격할 사람의 자리를 누르세요.';
  if (magic && magic.effect === 'CARD_SWAP' && !sel.swap) return '카드 교환으로 줄 카드를 고르세요.';
  return '[내기]를 누르면 냅니다.';
}

// 마법 카드가 메인 카드와 짝이 맞는가 (화면 안내용, 최종 검증은 서버)
function magicFits(m, main) {
  if (m.pairWith === 'ATTACK') {
    if (main.category !== 'ATTACK') return false;
    return m.effect !== 'BURN' || main.targetType === 'SINGLE';
  }
  if (m.pairWith === 'DEFENSE') return isArmor(main) && m.effect !== 'REFLECT';
  if (m.pairWith === 'ANY') return m.effect !== 'GOD_RECAST' || me().godUsed;
  return false;
}

function pickCard(c, noMain) {
  $('error').textContent = '';
  if (noMain || isMain(c)) {
    if (sel.main === c.gameCardId) { sel = { main: null, magic: null, swap: null, target: null }; }
    else { sel = { main: c.gameCardId, magic: null, swap: null, target: null }; }
  } else if (c.category === 'MAGIC' && sel.magic !== c.gameCardId && !sel.swap
             && findCard(sel.main) && magicFits(c, findCard(sel.main))) {
    sel.magic = c.gameCardId;
    sel.swap = null;
  } else if (sel.magic === c.gameCardId) {
    sel.magic = null;
    sel.swap = null;
  } else {
    sel.swap = sel.swap === c.gameCardId ? null : c.gameCardId;
  }
  render();
}

function renderLogs() {
  const box = $('logs');
  box.replaceChildren(...state.logs.map(l => el('div', l)));
  box.scrollTop = box.scrollHeight;
}

// ---------- 방어 선택 ----------
let respondMagic = null;
function renderRespond() {
  const s = state;
  const modal = $('respondModal');
  const need = s.pendingAttack && s.pendingAttack.myChoiceNeeded;
  if (!need) { modal.classList.remove('show'); respondMagic = null; return; }
  const by = s.players[s.pendingAttack.bySeat];
  $('respondText').textContent = by.nickname + '이(가) ' + s.pendingAttack.cardName + '(으)로 공격했습니다.';
  const magics = s.myHand.filter(c => c.category === 'MAGIC' && (c.effect === 'REFLECT' || c.effect === 'DEF_UP'));
  const box = $('respondMagic');
  box.replaceChildren();
  if (magics.length) {
    box.append(el('div', '막을 때 함께 낼 방어 마법 (선택)'));
    const none = el('label');
    const r0 = el('input', null, { type: 'radio', name: 'rm', value: '' });
    r0.checked = respondMagic === null;
    r0.addEventListener('change', () => { respondMagic = null; });
    none.append(r0, ' 안 냄');
    box.append(none);
    magics.forEach(m => {
      const lb = el('label');
      const r = el('input', null, { type: 'radio', name: 'rm', value: m.gameCardId });
      r.checked = respondMagic === m.gameCardId;
      r.addEventListener('change', () => { respondMagic = m.gameCardId; });
      lb.append(r, ' ' + m.name);
      box.append(el('br'), lb);
    });
  }
  modal.classList.add('show');
}

async function respond(choice) {
  if (sending) return;
  sending = true;
  $('respondError').textContent = '';
  try {
    const params = { gameId, choice };
    if (choice === 'BLOCK' && respondMagic) params.magicGameCardId = respondMagic;
    await api('POST', '/game/respond', params);
    respondMagic = null;
    await poll();
  } catch (e) {
    $('respondError').textContent = e.message;
  } finally {
    sending = false;
  }
}

// ---------- 카드 내기 ----------
async function playCard() {
  if (sending || !sel.main) return;
  const params = { gameId, gameCardId: sel.main };
  if (sel.target !== null) params.targetSeat = sel.target;
  if (sel.magic) params.magicGameCardId = sel.magic;
  if (sel.swap) params.swapGameCardId = sel.swap;
  if ($('useGod').checked) params.useGod = 'true';
  const gt = $('godTarget');
  if (gt && gt.value !== '') params.godTargetSeat = gt.value;
  sending = true;
  $('error').textContent = '';
  try {
    await api('POST', '/game/play', params);
    sel = { main: null, magic: null, swap: null, target: null };
    $('useGod').checked = false;
    $('godTargetBox').replaceChildren();
    await poll();
  } catch (e) {
    $('error').textContent = e.message;
  } finally {
    sending = false;
    if (state) render();
  }
}

// ---------- 남은 시간 ----------
function tick() {
  if (!state) return;
  const left = state.status === 'PLAYING' ? Math.max(0, Math.ceil((deadlineAt - Date.now()) / 1000)) : 0;
  $('timer').textContent = state.status === 'PLAYING' ? left + '초' : '종료';
  $('timer').classList.toggle('low', left <= 5);
  $('respondTimer').textContent = left + '초';
}

$('playBtn').addEventListener('click', playCard);
$('resetBtn').addEventListener('click', () => {
  sel = { main: null, magic: null, swap: null, target: null };
  $('useGod').checked = false;
  if (state) render();
});
$('useGod').addEventListener('change', () => render());
$('blockBtn').addEventListener('click', () => respond('BLOCK'));
// 게임 중 나가기: 확인 후 바로 이탈 처리 (꼴등 패배로 기록되고 자리는 컴퓨터가 이어받는다)
$('leaveBtn').addEventListener('click', async () => {
  if (state && state.status === 'FINISHED') { location.href = ctx + '/lobby'; return; }
  if (!confirm('지금 나가면 꼴등 패배로 기록되고 자리는 컴퓨터가 이어받습니다. 나갈까요?')) return;
  try {
    await api('POST', '/game/leave', { gameId });
    location.href = ctx + '/lobby';
  } catch (e) {
    $('error').textContent = e.message;
  }
});
$('toRoomBtn').addEventListener('click', () => {
  location.href = ctx + '/room/view?roomId=' + state.roomId;
});
// 로비로: 방을 나간 뒤 로비로 간다
$('toLobbyBtn').addEventListener('click', async () => {
  try {
    await api('POST', '/room/leave', { roomId: state.roomId });
    location.href = ctx + '/lobby';
  } catch (e) {
    $('resultError').textContent = e.message;
  }
});
$('takeBtn').addEventListener('click', () => respond('TAKE'));

poll();
setInterval(poll, 1000);
setInterval(tick, 250);
</script>
</body>
</html>
