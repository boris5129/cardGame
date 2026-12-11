package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.cardbattle.dto.CardVO;

/**
 * cards, deck_composition 테이블 접근. 트랜잭션을 위해 Connection을 인자로 받는다.
 */
public class CardDAO {

    /** 카드 마스터 종류 수를 센다. */
    public int countCards(Connection conn) throws SQLException {
        String sql = "SELECT COUNT(*) FROM cards";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /** 기본 덱의 전체 장수(deck_composition.copies 합계)를 구한다. */
    public int sumDeckCopies(Connection conn) throws SQLException {
        String sql = "SELECT COALESCE(SUM(copies), 0) FROM deck_composition";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /** 대분류(category)별 기본 덱 장수를 구한다. */
    public Map<String, Integer> sumDeckCopiesByCategory(Connection conn) throws SQLException {
        String sql = "SELECT c.category, SUM(d.copies) FROM deck_composition d "
                + "JOIN cards c ON c.card_id = d.card_id GROUP BY c.category";
        Map<String, Integer> result = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.put(rs.getString(1), rs.getInt(2));
            }
        }
        return result;
    }

    /** 기본 덱 구성 (card_id → 장수), card_id 순서 */
    public Map<Integer, Integer> findDeckComposition(Connection conn) throws SQLException {
        String sql = "SELECT card_id, copies FROM deck_composition ORDER BY card_id";
        Map<Integer, Integer> result = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.put(rs.getInt(1), rs.getInt(2));
            }
        }
        return result;
    }

    /** 카드 마스터 전체 (card_id → 카드) */
    public Map<Integer, CardVO> findAll(Connection conn) throws SQLException {
        String sql = "SELECT card_id, name, category, effect, pair_with, target_type, power, effect_value, description "
                + "FROM cards ORDER BY card_id";
        Map<Integer, CardVO> result = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                CardVO c = new CardVO();
                c.setCardId(rs.getInt("card_id"));
                c.setName(rs.getString("name"));
                c.setCategory(rs.getString("category"));
                c.setEffect(rs.getString("effect"));
                c.setPairWith(rs.getString("pair_with"));
                c.setTargetType(rs.getString("target_type"));
                c.setPower(rs.getInt("power"));
                c.setEffectValue(rs.getInt("effect_value"));
                c.setDescription(rs.getString("description"));
                result.put(c.getCardId(), c);
            }
        }
        return result;
    }
}
