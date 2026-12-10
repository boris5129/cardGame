package com.cardbattle.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.cardbattle.support.TestDatabase;

/** 1단계 완료 기준: 카드 30종 초기 데이터, 덱 합계 64장, 같은 카드 4장 이상 구성 거부 (CLAUDE.md 5.3) */
class CardDAOTest {

    private static DataSource ds;
    private final CardDAO cardDAO = new CardDAO();

    @BeforeAll
    static void setUp() throws Exception {
        ds = TestDatabase.recreate();
    }

    @Test
    void initialDataHas30Cards() throws Exception {
        try (Connection conn = ds.getConnection()) {
            assertEquals(30, cardDAO.countCards(conn));
        }
    }

    @Test
    void deckCompositionTotals64Cards() throws Exception {
        try (Connection conn = ds.getConnection()) {
            assertEquals(64, cardDAO.sumDeckCopies(conn));
        }
    }

    @Test
    void deckCopiesPerCategoryMatchPlanning() throws Exception {
        // 공격 23 / 방어 13 / 치유 9 / 마법 19
        try (Connection conn = ds.getConnection()) {
            assertEquals(Map.of("ATTACK", 23, "DEFENSE", 13, "HEAL", 9, "MAGIC", 19),
                    cardDAO.sumDeckCopiesByCategory(conn));
        }
    }

    @Test
    void deckCompositionRejectsFourOrMoreCopies() throws Exception {
        try (Connection conn = ds.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE deck_composition SET copies = ? WHERE card_id = ?")) {
                ps.setInt(1, 4);
                ps.setInt(2, 1);
                assertThrows(SQLException.class, ps::executeUpdate);
            } finally {
                conn.rollback();
            }
        }
    }
}
