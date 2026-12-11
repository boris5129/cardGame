package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/** game_responses 테이블 접근 (방어 선택 대기). 트랜잭션을 위해 Connection을 인자로 받는다. */
public class GameResponseDAO {

    /** 한 행: 좌석, 선택(WAITING/BLOCK/TAKE), 함께 낸 방어 마법 */
    public record Row(int seatNo, String choice, Long magicGameCardId) {
    }

    public List<Row> findByGame(Connection conn, long gameId) throws SQLException {
        List<Row> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT seat_no, choice, magic_game_card_id FROM game_responses WHERE game_id = ? ORDER BY seat_no")) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long magic = rs.getLong("magic_game_card_id");
                    list.add(new Row(rs.getInt("seat_no"), rs.getString("choice"), rs.wasNull() ? null : magic));
                }
            }
        }
        return list;
    }

    /** 게임의 방어 선택 행을 모두 지우고 주어진 행으로 바꾼다. */
    public void replaceAll(Connection conn, long gameId, List<Row> rows) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM game_responses WHERE game_id = ?")) {
            ps.setLong(1, gameId);
            ps.executeUpdate();
        }
        if (rows.isEmpty()) {
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO game_responses (game_id, seat_no, choice, magic_game_card_id) VALUES (?, ?, ?, ?)")) {
            for (Row r : rows) {
                ps.setLong(1, gameId);
                ps.setInt(2, r.seatNo());
                ps.setString(3, r.choice());
                if (r.magicGameCardId() == null) {
                    ps.setNull(4, Types.BIGINT);
                } else {
                    ps.setLong(4, r.magicGameCardId());
                }
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
