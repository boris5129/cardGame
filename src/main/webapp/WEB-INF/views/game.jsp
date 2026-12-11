<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <title>게임 - 테이블 카드 배틀</title>
    <style>
        body { font-family: sans-serif; max-width: 900px; margin: 24px auto; }
        .seats { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; }
        .seat { border: 1px solid #ccc; border-radius: 8px; padding: 10px; }
        .seat.turn { border: 3px solid #e67e22; }
        .seat.me { background: #eef5ff; }
        .seat .name { font-weight: bold; }
        .hpbar { height: 8px; background: #eee; border-radius: 4px; margin: 4px 0; }
        .hpbar > div { height: 100%; background: #27ae60; border-radius: 4px; }
        .hand { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px; }
        .card { border: 1px solid #999; border-radius: 8px; padding: 8px; width: 120px; min-height: 90px; background: #fff; }
        .card .cname { font-weight: bold; }
        .card .cat { font-size: 12px; color: #666; }
        .card .desc { font-size: 12px; margin-top: 4px; }
        .ATTACK { border-color: #c0392b; } .DEFENSE { border-color: #2980b9; }
        .HEAL { border-color: #27ae60; } .MAGIC { border-color: #8e44ad; }
        .error { color: #c0392b; }
        .note { color: #888; font-size: 13px; }
    </style>
</head>
<body data-ctx="${pageContext.request.contextPath}">
    <%-- 5단계: 시작 직후 상태 확인용 최소 화면. 원형 테이블, 카드 내기, 방어 선택, 로그는 8단계에서 만든다 --%>
    <h1>게임</h1>
    <p id="info"></p>
    <div class="seats" id="seats"></div>
    <h2>내 손패</h2>
    <div class="hand" id="hand"></div>
    <p class="note">카드 내기는 8단계에서 연결됩니다.</p>
    <p class="error" id="error"></p>

    <script src="${pageContext.request.contextPath}/js/common.js"></script>
    <script>
    const gameId = new URLSearchParams(location.search).get('gameId');
    const GODS = { FIRE: '화염의 신', WATER: '물의 신', EARTH: '땅의 신', WIND: '바람의 신', LIGHT: '빛의 신', DARK: '어둠의 신' };
    const CATS = { ATTACK: '공격', DEFENSE: '방어', HEAL: '치유', MAGIC: '마법' };

    async function load() {
      let s;
      try { s = await api('GET', '/game/state', { gameId }); }
      catch (e) { document.getElementById('error').textContent = e.message; return; }
      const turn = s.players.find(p => p.seat === s.currentSeat);
      document.getElementById('info').textContent =
        '턴 ' + s.turnNo + ' · 현재 차례: ' + turn.nickname + ' · 방향: ' + (s.direction === 1 ? '시계' : '반시계')
        + ' · 덱 ' + s.deckCount + '장 · 시작 HP ' + s.startHp;
      const seats = document.getElementById('seats');
      seats.replaceChildren();
      s.players.forEach(p => {
        const box = el('div', null, { class: 'seat' + (p.seat === s.currentSeat ? ' turn' : '') + (p.seat === s.mySeat ? ' me' : '') });
        box.append(el('div', (p.seat + 1) + '. ' + p.nickname + (p.isBot ? ' (컴퓨터)' : '') + (p.seat === s.mySeat ? ' (나)' : ''), { class: 'name' }));
        box.append(el('div', GODS[p.god] || ''));
        const bar = el('div', null, { class: 'hpbar' });
        const fill = el('div');
        fill.style.width = Math.max(0, Math.min(100, p.hp * 100 / s.startHp)) + '%';
        bar.append(fill);
        box.append(bar);
        box.append(el('div', 'HP ' + p.hp + ' / ' + s.startHp + ' · 실드 ' + p.shield + ' · 손패 ' + p.handCount + '장'));
        seats.append(box);
      });
      const hand = document.getElementById('hand');
      hand.replaceChildren();
      s.myHand.forEach(c => {
        const card = el('div', null, { class: 'card ' + c.category });
        card.append(el('div', c.name, { class: 'cname' }));
        card.append(el('div', CATS[c.category] + (c.power ? ' · ' + c.power : ''), { class: 'cat' }));
        card.append(el('div', c.description, { class: 'desc' }));
        hand.append(card);
      });
    }
    load();
    setInterval(load, 1000);
    </script>
</body>
</html>
