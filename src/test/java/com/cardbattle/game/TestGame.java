package com.cardbattle.game;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.cardbattle.dto.CardVO;
import com.cardbattle.dto.GamePlayerVO;

/**
 * 카드 효과 테스트용 게임 상태 만들기. 카드 정보는 sql/data.sql을 읽어 실제 데이터와 같게 쓴다.
 */
final class TestGame {

    private static final Map<String, CardVO> CATALOG = loadCatalog();

    final GameState state = new GameState();
    private long nextId = 1;

    private TestGame(int n, int startHp) {
        state.setStartHp(startHp);
        state.setInitialPlayers(n);
        state.setCurrentSeat(0);
        state.setDirection(1);
        state.setTurnNo(1);
        for (int seat = 0; seat < n; seat++) {
            GamePlayerVO p = new GamePlayerVO();
            p.setSeatNo(seat);
            p.setHp(startHp);
            p.setAlive(true);
            p.setGod("EARTH");
            p.setNickname("P" + seat);
            p.setRoomPlayerId(100 + seat);
            state.getPlayers().add(p);
            state.getHands().add(new ArrayList<>());
        }
        // 기본 덱: 붕대 30장 (드로우 확인용)
        for (int i = 0; i < 30; i++) {
            state.getDeck().add(instance("붕대"));
        }
    }

    static TestGame of(int n, int startHp) {
        return new TestGame(n, startHp);
    }

    static CardVO card(String name) {
        CardVO c = CATALOG.get(name);
        if (c == null) {
            throw new IllegalArgumentException("카드 없음: " + name);
        }
        return c;
    }

    static Map<String, CardVO> catalog() {
        return CATALOG;
    }

    CardInstance instance(String name) {
        return new CardInstance(nextId++, card(name));
    }

    TestGame hand(int seat, String... names) {
        for (String name : names) {
            state.getHands().get(seat).add(instance(name));
        }
        return this;
    }

    TestGame god(int seat, String god) {
        p(seat).setGod(god);
        return this;
    }

    TestGame hp(int seat, int hp) {
        p(seat).setHp(hp);
        return this;
    }

    TestGame shield(int seat, int shield) {
        p(seat).setShield(shield);
        return this;
    }

    TestGame dead(int seat) {
        p(seat).setAlive(false);
        p(seat).setHp(0);
        return this;
    }

    TestGame emptyDeck() {
        state.getDeck().clear();
        return this;
    }

    GamePlayerVO p(int seat) {
        return state.getPlayers().get(seat);
    }

    List<CardInstance> handOf(int seat) {
        return state.getHands().get(seat);
    }

    /** 좌석 손패에서 이름이 같은 첫 카드의 id */
    long id(int seat, String name) {
        return handOf(seat).stream().filter(c -> c.card().getName().equals(name))
                .findFirst().orElseThrow(() -> new IllegalArgumentException(seat + "번 손패에 없음: " + name))
                .gameCardId();
    }

    boolean has(int seat, String name) {
        return handOf(seat).stream().anyMatch(c -> c.card().getName().equals(name));
    }

    // ---------- 요청 만들기 ----------

    PlayRequest play(int seat, String main, Integer target) {
        PlayRequest r = new PlayRequest();
        r.setSeat(seat);
        r.setMainCardId(id(seat, main));
        r.setTargetSeat(target);
        return r;
    }

    PlayRequest play(int seat, String main, Integer target, String magic) {
        PlayRequest r = play(seat, main, target);
        r.setMagicCardId(id(seat, magic));
        return r;
    }

    RespondRequest block(int seat) {
        RespondRequest r = new RespondRequest();
        r.setSeat(seat);
        r.setBlock(true);
        return r;
    }

    RespondRequest block(int seat, String magic) {
        RespondRequest r = block(seat);
        r.setMagicCardId(id(seat, magic));
        return r;
    }

    RespondRequest take(int seat) {
        RespondRequest r = new RespondRequest();
        r.setSeat(seat);
        r.setBlock(false);
        return r;
    }

    // ---------- data.sql 읽기 ----------

    private static Map<String, CardVO> loadCatalog() {
        String sql;
        try {
            sql = Files.readString(Path.of("sql", "data.sql"), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        Pattern row = Pattern.compile("\\(\\s*(\\d+),\\s*'([^']+)',\\s*'(\\w+)',\\s*'(\\w+)',\\s*(NULL|'\\w+'),\\s*'(\\w+)',"
                + "\\s*(\\d+),\\s*(\\d+),\\s*'([^']*)'\\)");
        Matcher m = row.matcher(sql);
        Map<String, CardVO> map = new HashMap<>();
        while (m.find()) {
            CardVO c = new CardVO();
            c.setCardId(Integer.parseInt(m.group(1)));
            c.setName(m.group(2));
            c.setCategory(m.group(3));
            c.setEffect(m.group(4));
            c.setPairWith("NULL".equals(m.group(5)) ? null : m.group(5).replace("'", ""));
            c.setTargetType(m.group(6));
            c.setPower(Integer.parseInt(m.group(7)));
            c.setEffectValue(Integer.parseInt(m.group(8)));
            c.setDescription(m.group(9));
            map.put(c.getName(), c);
        }
        if (map.size() != 30) {
            throw new IllegalStateException("data.sql 카드 수가 30이 아님: " + map.size());
        }
        return map;
    }
}
