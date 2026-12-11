<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <title>로비 - 테이블 카드 배틀</title>
    <style>
        body { font-family: sans-serif; max-width: 760px; margin: 24px auto; }
        table { border-collapse: collapse; width: 100%; }
        th, td { border-bottom: 1px solid #ddd; padding: 6px 8px; text-align: left; }
        .error { color: #c0392b; min-height: 1.2em; }
        fieldset { margin-top: 20px; }
        label { margin-right: 12px; }
    </style>
</head>
<body data-ctx="${pageContext.request.contextPath}">
    <h1>로비</h1>
    <p id="me"></p>
    <form method="post" action="${pageContext.request.contextPath}/logout"><button type="submit">로그아웃</button></form>
    <p id="myRoom"></p>

    <h2>방 목록 <button type="button" id="refresh">새로고침</button></h2>
    <table>
        <thead><tr><th>제목</th><th>인원</th><th>시작 HP</th><th>상태</th><th></th></tr></thead>
        <tbody id="rooms"></tbody>
    </table>

    <fieldset>
        <legend>방 만들기</legend>
        <form id="createForm">
            <p><label>제목 <input name="title" maxlength="50" required></label></p>
            <p>
                <label>사람 수 <input name="humanCount" type="number" min="1" max="8" value="2" required></label>
                <label>컴퓨터 수 <input name="botCount" type="number" min="0" max="7" value="0" required></label>
                <label>시작 HP <input name="startHp" type="number" min="20" max="99" value="50" required></label>
            </p>
            <p>사람 수 + 컴퓨터 수는 2~8명, 시작 HP는 20~99입니다.</p>
            <button type="submit">만들기</button>
        </form>
    </fieldset>
    <p class="error" id="error"></p>

    <script src="${pageContext.request.contextPath}/js/common.js"></script>
    <script>
    const STATUS = { WAITING: '대기 중', PLAYING: '게임 중' };
    const errorBox = document.getElementById('error');

    async function loadRooms() {
      try {
        const data = await api('GET', '/room/list');
        const rate = data.me.totalGames ? Math.round(data.me.wins * 100 / data.me.totalGames) : 0;
        document.getElementById('me').textContent =
          data.me.nickname + '님 · 전적 ' + data.me.totalGames + '판 ' + data.me.wins + '승 (승률 ' + rate + '%)';

        const myRoom = document.getElementById('myRoom');
        myRoom.replaceChildren();
        if (data.myRoomId) {
          myRoom.append('들어가 있는 방이 있습니다. ');
          myRoom.append(el('a', '내 방으로 가기', { href: ctx + '/room/view?roomId=' + data.myRoomId }));
        }

        const tbody = document.getElementById('rooms');
        tbody.replaceChildren();
        if (data.rooms.length === 0) {
          const tr = el('tr');
          tr.append(el('td', '열린 방이 없습니다.', { colspan: 5 }));
          tbody.append(tr);
        }
        data.rooms.forEach(r => {
          const tr = el('tr');
          tr.append(el('td', r.title));
          tr.append(el('td', r.playerCount + ' / ' + r.maxPlayers + (r.botCount ? ' (컴퓨터 ' + r.botCount + ')' : '')));
          tr.append(el('td', r.startHp));
          tr.append(el('td', STATUS[r.status] || r.status));
          const td = el('td');
          const btn = el('button', '입장', { type: 'button' });
          // 게임 중인 방은 입장 버튼 비활성 (5.1)
          btn.disabled = r.status !== 'WAITING';
          btn.addEventListener('click', () => join(r.roomId));
          td.append(btn);
          tr.append(td);
          tbody.append(tr);
        });
      } catch (e) {
        errorBox.textContent = e.message;
      }
    }

    async function join(roomId) {
      errorBox.textContent = '';
      try {
        await api('POST', '/room/join', { roomId });
        location.href = ctx + '/room/view?roomId=' + roomId;
      } catch (e) {
        errorBox.textContent = e.message;
        loadRooms();
      }
    }

    document.getElementById('createForm').addEventListener('submit', async ev => {
      ev.preventDefault();
      errorBox.textContent = '';
      try {
        const data = await api('POST', '/room/create', Object.fromEntries(new FormData(ev.target)));
        location.href = ctx + '/room/view?roomId=' + data.roomId;
      } catch (e) {
        errorBox.textContent = e.message;
      }
    });
    document.getElementById('refresh').addEventListener('click', loadRooms);

    loadRooms();
    // 방 목록은 3초마다 갱신
    setInterval(loadRooms, 3000);
    </script>
</body>
</html>
