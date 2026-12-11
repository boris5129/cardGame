-- V4: 게임 중 이탈로 컴퓨터가 이어받은 자리 표시 (12단계, 5.9·5.11)
-- 게임이 끝날 때 이 자리를 빼고 남은 참가자 순위를 다시 매겨 전적에 기록한다.
-- 이미 V3까지 적용된 DB에 한 번만 실행한다. 새로 만드는 DB는 sql/schema.sql에 이미 들어 있다.
ALTER TABLE game_players
  ADD COLUMN left_user_id BIGINT NULL AFTER rank_no;
