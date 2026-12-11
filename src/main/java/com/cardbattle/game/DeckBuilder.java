package com.cardbattle.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 덱 생성, 셔플, 배분 (순수 로직, DB·서블릿 의존 없음).
 * 시작 덱은 card_id(정수)로 다루고, 게임 중 드로우는 GameState의 카드 인스턴스로 다룬다.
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

    /**
     * 좌석이 count장을 뽑는다. 덱이 비면 버린 더미를 섞어 덱으로 만든다. 둘 다 비면 거기서 멈춘다.
     * 실제로 뽑은 장수를 돌려준다.
     */
    public int draw(GameState g, int seat, int count, Random random) {
        int drawn = 0;
        for (int i = 0; i < count; i++) {
            if (g.getDeck().isEmpty()) {
                if (g.getDiscard().isEmpty()) {
                    break;
                }
                List<CardInstance> reshuffled = new ArrayList<>(g.getDiscard());
                Collections.shuffle(reshuffled, random);
                g.getDiscard().clear();
                g.getDeck().addAll(reshuffled);
                g.getLogs().add("덱이 비어 버린 더미를 섞어 덱으로 만들었습니다.");
            }
            g.hand(seat).add(g.getDeck().remove(0));
            drawn++;
        }
        return drawn;
    }

    /** 손패가 handSize장이 될 때까지 뽑는다. */
    public int drawUpTo(GameState g, int seat, int handSize, Random random) {
        int need = handSize - g.hand(seat).size();
        return need > 0 ? draw(g, seat, need, random) : 0;
    }
}
