package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.cardbattle.dto.GameCardVO;
import com.cardbattle.dto.GameStateView;

/** game_cards 테이블 접근 (덱·손패·버린 더미). 트랜잭션을 위해 Connection을 인자로 받는다. */
public class GameCardDAO {

    /** 카드 인스턴스를 한 번에 넣는다. */
    public void insertAll(Connection conn, List<GameCardVO> cards) throws SQLException {
        String sql = "INSERT INTO game_cards (game_id, card_id, location, owner_room_player_id, order_no) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (GameCardVO c : cards) {
                ps.setLong(1, c.getGameId());
                ps.setInt(2, c.getCardId());
                ps.setString(3, c.getLocation());
                if (c.getOwnerRoomPlayerId() == null) {
                    ps.setNull(4, Types.BIGINT);
                } else {
                    ps.setLong(4, c.getOwnerRoomPlayerId());
                }
                ps.setInt(5, c.getOrderNo());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** 위치별 장수 (덱 남은 장수 등) */
    public int countByLocation(Connection conn, long gameId, String location) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM game_cards WHERE game_id = ? AND location = ?")) {
            ps.setLong(1, gameId);
            ps.setString(2, location);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** 플레이어별 손패 장수 (room_player_id → 장수). 다른 사람에게는 장수만 보여 준다. */
    public Map<Long, Integer> countHands(Connection conn, long gameId) throws SQLException {
        String sql = "SELECT owner_room_player_id, COUNT(*) FROM game_cards "
                + "WHERE game_id = ? AND location = 'HAND' GROUP BY owner_room_player_id";
        Map<Long, Integer> result = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getLong(1), rs.getInt(2));
                }
            }
        }
        return result;
    }

    /** 한 사람의 손패를 카드 정보와 함께 돌려준다. 본인에게만 쓴다. */
    public List<GameStateView.HandCard> findHand(Connection conn, long gameId, long roomPlayerId) throws SQLException {
        String sql = "SELECT g.game_card_id, c.card_id, c.name, c.category, c.effect, c.target_type, c.power, "
                + "c.effect_value, c.description FROM game_cards g JOIN cards c ON c.card_id = g.card_id "
                + "WHERE g.game_id = ? AND g.location = 'HAND' AND g.owner_room_player_id = ? ORDER BY g.order_no, g.game_card_id";
        List<GameStateView.HandCard> hand = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            ps.setLong(2, roomPlayerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    GameStateView.HandCard c = new GameStateView.HandCard();
                    c.setGameCardId(rs.getLong("game_card_id"));
                    c.setCardId(rs.getInt("card_id"));
                    c.setName(rs.getString("name"));
                    c.setCategory(rs.getString("category"));
                    c.setEffect(rs.getString("effect"));
                    c.setTargetType(rs.getString("target_type"));
                    c.setPower(rs.getInt("power"));
                    c.setEffectValue(rs.getInt("effect_value"));
                    c.setDescription(rs.getString("description"));
                    hand.add(c);
                }
            }
        }
        return hand;
    }

    /** 게임의 카드 인스턴스 전체 (위치, 주인, 순서). 서버 내부 처리용이고 응답에 그대로 내보내지 않는다. */
    public List<GameCardVO> findAll(Connection conn, long gameId) throws SQLException {
        String sql = "SELECT game_card_id, game_id, card_id, location, owner_room_player_id, order_no FROM game_cards "
                + "WHERE game_id = ? ORDER BY location, order_no, game_card_id";
        List<GameCardVO> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long owner = rs.getLong("owner_room_player_id");
                    GameCardVO c = new GameCardVO(rs.getLong("game_id"), rs.getInt("card_id"), rs.getString("location"),
                            rs.wasNull() ? null : owner, rs.getInt("order_no"));
                    c.setGameCardId(rs.getLong("game_card_id"));
                    list.add(c);
                }
            }
        }
        return list;
    }

    /** 카드들의 위치·주인·순서를 한 번에 저장한다. */
    public void updateLocations(Connection conn, List<GameCardVO> cards) throws SQLException {
        String sql = "UPDATE game_cards SET location = ?, owner_room_player_id = ?, order_no = ? WHERE game_card_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (GameCardVO c : cards) {
                ps.setString(1, c.getLocation());
                if (c.getOwnerRoomPlayerId() == null) {
                    ps.setNull(2, Types.BIGINT);
                } else {
                    ps.setLong(2, c.getOwnerRoomPlayerId());
                }
                ps.setInt(3, c.getOrderNo());
                ps.setLong(4, c.getGameCardId());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
