-- 마이그레이션 V2: 1단계 스키마(2026-12-09) → 기획 확정 스키마(2026-12-10)
-- 대상 DB에서 실행한다:  mysql -u root -p cardbattle < sql/migration/V2__planning_confirmed.sql
-- 이후 새 카드 데이터를 넣는다:  mysql -u root -p cardbattle < sql/data.sql
--
-- 전제: 아직 게임 데이터가 없다 (1단계에서는 games, game_players, game_cards가 비어 있음).
--       기존 카드 7종은 폐기한다. game_cards가 cards를 참조하고 있으면 DELETE가 실패하고 멈춘다.
--       games, game_players에 행이 있으면 NOT NULL 컬럼 추가가 의미 없는 값으로 채워지므로 먼저 비운다.

-- 방: 컴퓨터 수, 시작 HP
ALTER TABLE rooms
  MODIFY COLUMN max_players TINYINT NOT NULL DEFAULT 8,
  ADD COLUMN bot_count TINYINT NOT NULL DEFAULT 0 AFTER max_players,
  ADD COLUMN start_hp  TINYINT NOT NULL DEFAULT 50 AFTER bot_count;

-- 방 참가자: 선택한 신
ALTER TABLE room_players
  ADD COLUMN god ENUM('FIRE','WATER','EARTH','WIND','LIGHT','DARK') NULL AFTER nickname;

-- 카드 마스터: 기존 7종 폐기 후 컬럼 재구성
DELETE FROM deck_composition;
DELETE FROM cards;
ALTER TABLE cards AUTO_INCREMENT = 1;
ALTER TABLE cards
  DROP COLUMN type,
  ADD COLUMN category ENUM('ATTACK','DEFENSE','HEAL','MAGIC') NOT NULL AFTER name,
  ADD COLUMN effect ENUM('NONE','AOE','DRAIN','REVERSE',
                         'BLOCK','BLOCK_DRAW','SHIELD','HEAL',
                         'REFLECT','PIERCE','GOD_RECAST','ATK_UP','DEF_UP',
                         'BURN','SKIP','CARD_SWAP','HP_SWAP') NOT NULL AFTER category,
  ADD COLUMN pair_with ENUM('ATTACK','DEFENSE','ANY') NULL AFTER effect,
  ADD COLUMN effect_value INT NOT NULL DEFAULT 0 AFTER power;

-- 기본 덱: 같은 이름 카드 최대 3장
ALTER TABLE deck_composition
  ADD CONSTRAINT deck_composition_chk_1 CHECK (copies BETWEEN 1 AND 3);

-- 게임: 방어 선택 단계, 시작 HP, 대기 중인 공격
ALTER TABLE games
  ADD COLUMN phase ENUM('TURN','RESPONSE') NOT NULL DEFAULT 'TURN' AFTER status,
  ADD COLUMN start_hp TINYINT NOT NULL AFTER phase,
  ADD COLUMN pending_game_card_id BIGINT NULL AFTER turn_deadline,
  ADD COLUMN pending_target_seat  TINYINT NULL AFTER pending_game_card_id;

-- 게임 내 플레이어: 신, 신 스킬 사용 여부, 빛의 수호
ALTER TABLE game_players
  ADD COLUMN god ENUM('FIRE','WATER','EARTH','WIND','LIGHT','DARK') NOT NULL AFTER shield,
  ADD COLUMN god_used BOOLEAN NOT NULL DEFAULT FALSE AFTER god,
  ADD COLUMN guard    BOOLEAN NOT NULL DEFAULT FALSE AFTER god_used;

-- 신규: 방어 선택 대기
CREATE TABLE game_responses (
  game_id   BIGINT NOT NULL,
  seat_no   TINYINT NOT NULL,
  choice    ENUM('WAITING','BLOCK','TAKE') NOT NULL DEFAULT 'WAITING',
  PRIMARY KEY (game_id, seat_no),
  FOREIGN KEY (game_id) REFERENCES games(game_id) ON DELETE CASCADE
);
