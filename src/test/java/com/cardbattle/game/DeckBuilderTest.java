package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** 5단계 완료 기준(순수 로직): 덱 장수 = 구성 합계, 플레이어별 5장, 중복 배분 없음 */
class DeckBuilderTest {

    private final DeckBuilder deckBuilder = new DeckBuilder();

    private static Map<Integer, Integer> composition() {
        Map<Integer, Integer> c = new LinkedHashMap<>();
        c.put(1, 3);
        c.put(2, 2);
        c.put(3, 1);
        return c;
    }

    @Test
    void buildExpandsCopies() {
        List<Integer> deck = deckBuilder.build(composition());
        assertEquals(6, deck.size());
        assertEquals(3, Collections.frequency(deck, 1));
        assertEquals(2, Collections.frequency(deck, 2));
        assertEquals(1, Collections.frequency(deck, 3));
    }

    @Test
    void shuffleKeepsSameCardsAndIsDeterministicWithSeed() {
        List<Integer> deck = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            deck.add(i);
        }
        List<Integer> a = deckBuilder.shuffle(deck, new Random(42));
        List<Integer> b = deckBuilder.shuffle(deck, new Random(42));
        assertEquals(a, b);
        assertNotEquals(deck, a);
        List<Integer> sorted = new ArrayList<>(a);
        Collections.sort(sorted);
        assertEquals(deck, sorted);
    }

    @Test
    void dealGivesEachSeatHandSizeCardsWithoutOverlap() {
        List<Integer> deck = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            deck.add(i);  // 카드 인스턴스 번호로 보고 중복 배분 여부를 본다
        }
        DeckBuilder.Deal deal = deckBuilder.deal(deck, 8, 5);
        assertEquals(8, deal.hands().size());
        List<Integer> all = new ArrayList<>(deal.remaining());
        for (List<Integer> hand : deal.hands()) {
            assertEquals(5, hand.size());
            all.addAll(hand);
        }
        assertEquals(24, deal.remaining().size());
        assertEquals(64, all.stream().distinct().count());
        // 좌석 순서대로 위에서부터 나눈다: 0번 좌석이 맨 위 카드
        assertEquals(0, deal.hands().get(0).get(0));
    }

    @Test
    void dealRejectsTooSmallDeck() {
        List<Integer> deck = new ArrayList<>(List.of(1, 2, 3));
        assertThrows(IllegalArgumentException.class, () -> deckBuilder.deal(deck, 2, 5));
    }
}
