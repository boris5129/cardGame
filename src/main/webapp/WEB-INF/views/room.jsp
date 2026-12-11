<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <title>방 - 테이블 카드 배틀</title>
    <style>
        body { font-family: sans-serif; max-width: 760px; margin: 24px auto; }
        ol { padding-left: 0; list-style: none; }
        li { padding: 6px 8px; border-bottom: 1px solid #ddd; }
        .error { color: #c0392b; min-height: 1.2em; }
    </style>
</head>
<body data-ctx="${pageContext.request.contextPath}">
    <%-- 3단계: 참가자 확인과 나가기만 있다. 폴링 갱신, 신 선택, 봇 추가·제거, 시작은 4단계(대기실)에서 추가한다 --%>
    <h1 id="title">방</h1>
    <p id="info"></p>
    <h2>참가자 <button type="button" id="refresh">새로고침</button></h2>
    <ol id="players"></ol>
    <button type="button" id="leave">나가기</button>
    <a href="${pageContext.request.contextPath}/lobby">로비로</a>
    <p class="error" id="error"></p>

    <script src="${pageContext.request.contextPath}/js/common.js"></script>
    <script>
    const roomId = new URLSearchParams(location.search).get('roomId');
    const errorBox = document.getElementById('error');

    async function loadPlayers() {
      try {
        const data = await api('GET', '/room/players', { roomId });
        if (!data.room) {
          location.href = ctx + '/lobby';
          return;
        }
        document.getElementById('title').textContent = data.room.title;
        const humanSeats = data.room.maxPlayers - data.room.botCount;
        const humans = data.players.filter(p => !p.isBot).length;
        document.getElementById('info').textContent =
          '사람 ' + humans + ' / ' + humanSeats + ' · 컴퓨터 ' + data.room.botCount + ' · 시작 HP ' + data.room.startHp;
        const list = document.getElementById('players');
        list.replaceChildren();
        for (let seat = 0; seat < data.room.maxPlayers; seat++) {
          const p = data.players.find(x => x.seat === seat);
          let text = (seat + 1) + '번 좌석: ';
          if (!p) text += '(빈 자리)';
          else text += p.nickname + (p.isBot ? ' [컴퓨터]' : '') + (p.isHost ? ' [방장]' : '');
          list.append(el('li', text));
        }
      } catch (e) {
        errorBox.textContent = e.message;
      }
    }

    document.getElementById('leave').addEventListener('click', async () => {
      try {
        await api('POST', '/room/leave', { roomId });
        location.href = ctx + '/lobby';
      } catch (e) {
        errorBox.textContent = e.message;
      }
    });
    document.getElementById('refresh').addEventListener('click', loadPlayers);
    loadPlayers();
    </script>
</body>
</html>
