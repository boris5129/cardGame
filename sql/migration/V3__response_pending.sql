-- V3: 방어 선택 대기 중 마법·신의 스킬 정보 저장 (기획 2026-12-11 개발 확인 반영, 8단계)
-- 이미 V2까지 적용된 DB에 한 번만 실행한다. 새로 만드는 DB는 sql/schema.sql에 이미 들어 있다.
ALTER TABLE games
  ADD COLUMN pending_magic_game_card_id BIGINT NULL AFTER pending_target_seat,
  ADD COLUMN pending_use_god BOOLEAN NOT NULL DEFAULT FALSE AFTER pending_magic_game_card_id,
  ADD COLUMN pending_god_target_seat TINYINT NULL AFTER pending_use_god;

ALTER TABLE game_responses
  ADD COLUMN magic_game_card_id BIGINT NULL AFTER choice;
