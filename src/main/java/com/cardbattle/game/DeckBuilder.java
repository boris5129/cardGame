package com.cardbattle.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 덱 생성, 셔플, 배분 (순수 로직, DB·서블릿 의존 없음).
 * 카드는 card_id(정수)로 다룬다. 버린 더미 재셔플은 7단계(드로우 처리)에서 추가한다.
 */
public class DeckBuilder {

    /** 배분 결과: 좌석 순서의 손패 목록과 남은 덱(위에서부터 뽑는 순서) */
    public record Deal(List<List<Integer>> hands, List<Integer> remaining) {
    }

    /** deck_composition(card_id → 장수)으로 덱을 만든다. 순서는 구성 순서 그대로다. */
    public List<Integer> build(Map<Integer, Integer> composition) {
        List<Integer> deck = new ArrayList<>();
        composition.forEach((cardId, copies) -> {
            for (int i = 0; i < copies; i++) {
                deck.add(cardId);
            }
        });
        return deck;
    }

    /** 원본은 그대로 두고 섞은 새 목록을 돌려준다. */
    public List<Integer> shuffle(List<Integer> deck, Random random) {
        List<Integer> copy = new ArrayList<>(deck);
        Collections.shuffle(copy, random);
        return copy;
    }

    /** 덱 위에서부터 좌석 순서대로 한 장씩 돌려 handSize장씩 나눈다. */
    public Deal deal(List<Integer> deck, int players, int handSize) {
        if (players <= 0 || handSize <= 0 || deck.size() < players * handSize) {
            throw new IllegalArgumentException("덱이 부족합니다: " + deck.size() + "장, " + players + "명 × " + handSize + "장");
        }
        List<List<Integer>> hands = new ArrayList<>();
        for (int p = 0; p < players; p++) {
            hands.add(new ArrayList<>());
        }
        int index = 0;
        for (int round = 0; round < handSize; round++) {
            for (int p = 0; p < players; p++) {
                hands.get(p).add(deck.get(index++));
            }
        }
        return new Deal(hands, new ArrayList<>(deck.subList(index, deck.size())));
    }
}
