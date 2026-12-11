package com.cardbattle.game;

import com.cardbattle.dto.CardVO;

/** 게임 안의 카드 한 장 (game_cards.game_card_id + 카드 마스터 정보) */
public record CardInstance(long gameCardId, CardVO card) {
}
