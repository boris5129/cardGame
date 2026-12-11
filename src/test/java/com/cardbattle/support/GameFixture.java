package com.cardbattle.support;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import com.cardbattle.util.DBUtil;

/** 게임 DB 테스트 도우미: 손패 고정, 값 조회, 마감 시간 조작 */
public final class GameFixture {

    private GameFixture() {
    }

    /** 좌석의 손패를 지정한 카드들로 바꾼다 (기존 손패는 덱 맨 아래로). */
    public static void hand(long gameId, int seat, String... names) throws Exception {
        try (Connection conn = DBUtil.getConnection()) {
            long owner = roomPlayerId(conn, gameId, seat);
            try (PreparedStatement ps = conn.prepareStatement("UPDATE game_cards SET location = 'DECK', "
                    + "owner_room_player_id = NULL, order_no = 1000 + game_card_id WHERE game_id = ? AND owner_room_player_id = ?")) {
                ps.setLong(1, gameId);
                ps.setLong(2, owner);
                ps.executeUpdate();
            }
            for (int i = 0; i < names.length; i++) {
                long id;
                try (PreparedStatement ps = conn.prepareStatement("SELECT g.game_card_id FROM game_cards g "
                        + "JOIN cards c ON c.card_id = g.card_id WHERE g.game_id = ? AND c.name = ? AND g.location <> 'HAND' "
                        + "ORDER BY g.game_card_id LIMIT 1")) {
                    ps.setLong(1, gameId);
                    ps.setString(2, names[i]);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalStateException("남은 카드 없음: " + names[i]);
                        }
                        id = rs.getLong(1);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("UPDATE game_cards SET location = 'HAND', "
                        + "owner_room_player_id = ?, order_no = ? WHERE game_card_id = ?")) {
                    ps.setLong(1, owner);
                    ps.setInt(2, i);
                    ps.setLong(3, id);
                    ps.executeUpdate();
                }
            }
        }
    }

    /** 좌석의 손패 game_card_id (손패 순서) */
    public static List<Long> cardIds(long gameId, int seat) throws Exception {
        return query("SELECT game_card_id FROM game_cards WHERE game_id = ? AND location = 'HAND' "
                + "AND owner_room_player_id = (SELECT room_player_id FROM game_players WHERE game_id = ? AND seat_no = "
                + seat + ") ORDER BY order_no, game_card_id", gameId);
    }

    /** 좌석의 손패 카드 이름 */
    public static List<String> cardNames(long gameId, int seat) throws Exception {
        List<String> names = new ArrayList<>();
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT c.name FROM game_cards g JOIN cards c ON c.card_id = g.card_id "
                     + "WHERE g.game_id = ? AND g.location = 'HAND' AND g.owner_room_player_id = ? ORDER BY g.order_no")) {
            ps.setLong(1, gameId);
            ps.setLong(2, roomPlayerId(conn, gameId, seat));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
        }
        return names;
    }

    /** 마감 시간을 이미 지난 것으로 만든다 */
    public static void expire(long gameId) throws Exception {
        update("UPDATE games SET turn_deadline = DATE_SUB(NOW(), INTERVAL 1 SECOND) WHERE game_id = ?", gameId);
    }

    public static void update(String sql, long gameId) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            ps.executeUpdate();
        }
    }

    public static long scalar(String sql, long gameId) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public static String text(String sql, long gameId) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static List<Long> query(String sql, long gameId) throws Exception {
        List<Long> list = new ArrayList<>();
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            ps.setLong(2, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(rs.getLong(1));
                }
            }
        }
        return list;
    }

    private static long roomPlayerId(Connection conn, long gameId, int seat) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT room_player_id FROM game_players WHERE game_id = ? AND seat_no = ?")) {
            ps.setLong(1, gameId);
            ps.setInt(2, seat);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }
}
