-- 테이블 카드 배틀 스키마 (MySQL 8, InnoDB, utf8mb4)
-- CLAUDE.md 1장과 동일하다. 빈 DB에서 한 번 실행한다.
CREATE DATABASE IF NOT EXISTS cardbattle
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;
USE cardbattle;

-- 회원
CREATE TABLE users (
  user_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
  login_id      VARCHAR(30)  NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  nickname      VARCHAR(20)  NOT NULL UNIQUE,
  total_games   INT NOT NULL DEFAULT 0,
  wins          INT NOT NULL DEFAULT 0,
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 방
CREATE TABLE rooms (
  room_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
  title        VARCHAR(50) NOT NULL,
  host_user_id BIGINT NOT NULL,
  max_players  TINYINT NOT NULL DEFAULT 8,
  status       ENUM('WAITING','PLAYING','FINISHED') NOT NULL DEFAULT 'WAITING',
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (host_user_id) REFERENCES users(user_id)
);

-- 방 참가자 (user_id가 NULL이면 봇)
CREATE TABLE room_players (
  room_player_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  room_id        BIGINT NOT NULL,
  user_id        BIGINT NULL,
  is_bot         BOOLEAN NOT NULL DEFAULT FALSE,
  seat_no        TINYINT NOT NULL,          -- 0~7, 대기실 슬롯 번호
  nickname       VARCHAR(20) NOT NULL,
  joined_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE (room_id, seat_no),
  UNIQUE (room_id, user_id),
  FOREIGN KEY (room_id) REFERENCES rooms(room_id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(user_id)
);

-- 카드 마스터
CREATE TABLE cards (
  card_id     INT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(30) NOT NULL,
  type        ENUM('ATTACK','AOE','SHIELD','HEAL','SKIP','REVERSE','DISCARD') NOT NULL,
  target_type ENUM('SINGLE','ALL_OTHERS','SELF','NONE') NOT NULL,
  power       INT NOT NULL DEFAULT 0,       -- 데미지, 실드량, 회복량
  description VARCHAR(100) NOT NULL
);

-- 기본 덱 구성 (카드별 장수)
CREATE TABLE deck_composition (
  card_id INT PRIMARY KEY,
  copies  TINYINT NOT NULL,
  FOREIGN KEY (card_id) REFERENCES cards(card_id)
);

-- 게임 (방 1개당 진행 중인 게임 1개)
CREATE TABLE games (
  game_id        BIGINT AUTO_INCREMENT PRIMARY KEY,
  room_id        BIGINT NOT NULL,
  status         ENUM('PLAYING','FINISHED') NOT NULL DEFAULT 'PLAYING',
  current_seat   TINYINT NOT NULL,          -- game_players.seat_no 기준
  direction      TINYINT NOT NULL DEFAULT 1,-- 1 시계, -1 반시계
  pending_skips  TINYINT NOT NULL DEFAULT 0,
  turn_no        INT NOT NULL DEFAULT 1,
  turn_deadline  DATETIME NOT NULL,
  state_version  BIGINT NOT NULL DEFAULT 0, -- 상태가 바뀔 때마다 +1 (폴링 변경 감지)
  winner_room_player_id BIGINT NULL,
  started_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  ended_at       DATETIME NULL,
  FOREIGN KEY (room_id) REFERENCES rooms(room_id)
);

-- 게임 내 플레이어 상태 (시작 시 seat_no를 0..n-1로 재배정)
CREATE TABLE game_players (
  game_id        BIGINT NOT NULL,
  room_player_id BIGINT NOT NULL,
  seat_no        TINYINT NOT NULL,
  hp             INT NOT NULL,
  shield         INT NOT NULL DEFAULT 0,
  alive          BOOLEAN NOT NULL DEFAULT TRUE,
  rank_no        TINYINT NULL,              -- 탈락/종료 시 순위 (1등이 1)
  PRIMARY KEY (game_id, room_player_id),
  UNIQUE (game_id, seat_no),
  FOREIGN KEY (game_id) REFERENCES games(game_id) ON DELETE CASCADE,
  FOREIGN KEY (room_player_id) REFERENCES room_players(room_player_id)
);

-- 게임 내 카드 인스턴스 (덱, 손패, 버린 더미를 한 테이블로 관리)
CREATE TABLE game_cards (
  game_card_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  game_id      BIGINT NOT NULL,
  card_id      INT NOT NULL,
  location     ENUM('DECK','HAND','DISCARD') NOT NULL,
  owner_room_player_id BIGINT NULL,         -- location이 HAND일 때만 값 있음
  order_no     INT NOT NULL DEFAULT 0,      -- DECK은 뽑는 순서
  INDEX idx_game_loc (game_id, location, owner_room_player_id),
  FOREIGN KEY (game_id) REFERENCES games(game_id) ON DELETE CASCADE,
  FOREIGN KEY (card_id) REFERENCES cards(card_id)
);

-- 전투 로그
CREATE TABLE game_logs (
  log_id     BIGINT AUTO_INCREMENT PRIMARY KEY,
  game_id    BIGINT NOT NULL,
  turn_no    INT NOT NULL,
  message    VARCHAR(200) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_game_log (game_id, log_id),
  FOREIGN KEY (game_id) REFERENCES games(game_id) ON DELETE CASCADE
);

-- 전적 (사람 플레이어만 기록)
CREATE TABLE game_results (
  result_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  game_id   BIGINT NOT NULL,
  user_id   BIGINT NOT NULL,
  rank_no   TINYINT NOT NULL,
  UNIQUE (game_id, user_id),
  FOREIGN KEY (game_id) REFERENCES games(game_id),
  FOREIGN KEY (user_id) REFERENCES users(user_id)
);
