<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <title>대기실 - 테이블 카드 배틀</title>
    <style>
        body { font-family: sans-serif; max-width: 820px; margin: 24px auto; }
        .seats { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin: 12px 0; }
        .seat { border: 1px solid #ccc; border-radius: 8px; padding: 10px; min-height: 64px; }
        .seat.me { border: 2px solid #2c7be5; }
        .seat.empty { color: #999; background: #fafafa; }
        .seat.closed { color: #bbb; background: #eee; border-style: dashed; }
        .seat .name { font-weight: bold; }
        .seat .god { margin-top: 4px; }
        .seat .god.none { color: #c0392b; }
        .tag { font-size: 12px; background: #eee; border-radius: 4px; padding: 1px 5px; margin-left: 4px; }
        .panel { border: 1px solid #ddd; border-radius: 8px; padding: 12px; margin-top: 12px; }
        .error { color: #c0392b; min-height: 1.2em; }
        .ok { color: #1e8449; min-height: 1.2em; }
    </style>
</head>
<body data-ctx="${pageContext.request.contextPath}">
    <h1 id="title">대기실</h1>
    <p id="info"></p>

    <div class="seats" id="seats"></div>

    <div class="panel">
        <label>내 신 <select id="god"></select></label>
        <span id="godHelp"></span>
    </div>

    <div class="panel" id="hostPanel" hidden>
        <strong>방장 설정</strong>
        <p>
            컴퓨터 <button type="button" id="addBot">+ 추가</button>
            <button type="button" id="removeBot">- 빼기</button>
        </p>
        <p>
            <label>시작 HP <input type="number" id="startHp" min="20" max="99"></label>
            <button type="button" id="saveHp">적용</button>
        </p>
        <button type="button" id="start">게임 시작</button>
    </div>

    <p>
        <button type="button" id="leave">나가기</button>
        <a href="${pageContext.request.contextPath}/lobby">로비로</a>
    </p>
    <p class="error" id="error"></p>
    <p class="ok" id="ok"></p>

    <script src="${pageContext.request.contextPath}/js/common.js"></script>
    <script>
    const roomId = new URLSearchParams(location.search).get('roomId');
    const errorBox = document.getElementById('error');
    const okBox = document.getElementById('ok');
    const GODS = { FIRE: '화염의 신', WATER: '물의 신', EARTH: '땅의 신', WIND: '바람의 신', LIGHT: '빛의 신', DARK: '어둠의 신' };
    const MAX_SEATS = 8;

    // 신 선택 목록
    const godSelect = document.getElementById('god');
    godSelect.append(el('option', '신을 고르세요', { value: '' }));
    Object.entries(GODS).forEach(([k, v]) => godSelect.append(el('option', v, { value: k })));

    let hpEditing = false;

    function showError(e) { okBox.textContent = ''; errorBox.textContent = e.message; }
    async function act(path, params) {
      errorBox.textContent = ''; okBox.textContent = '';
      try {
        const data = await api('POST', path, Object.assign({ roomId }, params || {}));
        await load();
        return data;
      } catch (e) { showError(e); return null; }
    }

    async function load() {
      let data;
      try {
        data = await api('GET', '/room/players', { roomId });
      } catch (e) { showError(e); return; }
      if (!data.room) { location.href = ctx + '/lobby'; return; }
      // 게임이 시작되면 모두 게임 화면으로 넘어간다
      if (data.gameId) { location.href = ctx + '/game/view?gameId=' + data.gameId; return; }
      const room = data.room;
      document.getElementById('title').textContent = room.title;
      const humanSeats = room.maxPlayers - room.botCount;
      const humans = data.players.filter(p => !p.isBot).length;
      document.getElementById('info').textContent =
        '사람 ' + humans + ' / ' + humanSeats + ' · 컴퓨터 ' + room.botCount + ' · 시작 HP ' + room.startHp;

      // 8칸 좌석: 사람·봇·빈칸, 방 정원 밖은 닫힌 자리
      const seats = document.getElementById('seats');
      seats.replaceChildren();
      for (let seat = 0; seat < MAX_SEATS; seat++) {
        const p = data.players.find(x => x.seat === seat);
        const box = el('div', null, { class: 'seat' });
        if (p) {
          if (p.isMe) box.classList.add('me');
          const name = el('div', p.nickname, { class: 'name' });
          if (p.isBot) name.append(el('span', '컴퓨터', { class: 'tag' }));
          if (p.isHost) name.append(el('span', '방장', { class: 'tag' }));
          if (p.isMe) name.append(el('span', '나', { class: 'tag' }));
          box.append(name);
          box.append(el('div', p.god ? GODS[p.god] : '신 고르는 중', { class: 'god' + (p.god ? '' : ' none') }));
        } else if (seat < room.maxPlayers) {
          box.classList.add('empty');
          box.textContent = '빈 자리';
        } else {
          box.classList.add('closed');
          box.textContent = '-';
        }
        seats.append(box);
      }

      const me = data.players.find(p => p.isMe);
      if (me && document.activeElement !== godSelect) godSelect.value = me.god || '';
      document.getElementById('godHelp').textContent = me && !me.god ? '모두 신을 골라야 시작할 수 있어요.' : '';

      document.getElementById('hostPanel').hidden = !data.meIsHost;
      const hpInput = document.getElementById('startHp');
      if (!hpEditing) hpInput.value = room.startHp;
    }

    godSelect.addEventListener('change', () => { if (godSelect.value) act('/room/god', { god: godSelect.value }); });
    document.getElementById('addBot').addEventListener('click', () => act('/room/addBot'));
    document.getElementById('removeBot').addEventListener('click', () => act('/room/removeBot'));
    const hpInput = document.getElementById('startHp');
    hpInput.addEventListener('focus', () => { hpEditing = true; });
    hpInput.addEventListener('blur', () => { hpEditing = false; });
    document.getElementById('saveHp').addEventListener('click', () => {
      hpEditing = false;
      act('/room/startHp', { startHp: hpInput.value });
    });
    document.getElementById('start').addEventListener('click', async () => {
      const data = await act('/game/start');
      if (data && data.gameId) location.href = ctx + '/game/view?gameId=' + data.gameId;
    });
    document.getElementById('leave').addEventListener('click', async () => {
      try {
        await api('POST', '/room/leave', { roomId });
        location.href = ctx + '/lobby';
      } catch (e) { showError(e); }
    });

    load();
    // 참가자 목록은 1초마다 갱신 (폴링)
    setInterval(load, 1000);
    </script>
</body>
</html>
