-- 테이블 카드 배틀 스키마 (MySQL 8, InnoDB, utf8mb4)
-- CLAUDE.md "1. DB 스키마"와 동일하다 (2026-12-10 기획 확정 기준).
-- 빈 DB를 만든 뒤 그 DB에서 실행한다:  mysql -u root -p cardbattle < sql/schema.sql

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
  max_players  TINYINT NOT NULL DEFAULT 8,  -- 사람 + 컴퓨터 합계 (2~8)
  bot_count    TINYINT NOT NULL DEFAULT 0,  -- 방 생성 시 정한 컴퓨터 수. 사람 자리는 max_players - bot_count
  start_hp     TINYINT NOT NULL DEFAULT 50,  -- 방 생성 시 설정, 20~99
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
  god            ENUM('FIRE','WATER','EARTH','WIND','LIGHT','DARK') NULL, -- 대기실에서 선택한 신 (게임 시작 전 필수)
  joined_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE (room_id, seat_no),
  UNIQUE (room_id, user_id),
  FOREIGN KEY (room_id) REFERENCES rooms(room_id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(user_id)
);

-- 카드 마스터 (대분류 category + 세부 효과 effect). 이름이 달라도 effect가 같으면 같은 규칙 (예: 단검·장검은 모두 effect=NONE, power만 다름)
CREATE TABLE cards (
  card_id      INT AUTO_INCREMENT PRIMARY KEY,
  name         VARCHAR(30) NOT NULL,
  category     ENUM('ATTACK','DEFENSE','HEAL','MAGIC') NOT NULL,
  effect       ENUM('NONE','AOE','DRAIN','REVERSE',
                    'BLOCK','BLOCK_DRAW','SHIELD','HEAL',
                    'REFLECT','PIERCE','GOD_RECAST','ATK_UP','DEF_UP',
                    'BURN','SKIP','CARD_SWAP','HP_SWAP') NOT NULL,
  pair_with    ENUM('ATTACK','DEFENSE','ANY') NULL,  -- MAGIC 카드만: 함께 낼 수 있는 메인 카드 종류
  target_type  ENUM('SINGLE','ALL_OTHERS','SELF','NONE') NOT NULL,
  power        INT NOT NULL DEFAULT 0,      -- 공격: 피해량, 실드 카드: 실드량, 치유: 회복량, 마법: 추가 수치
  effect_value INT NOT NULL DEFAULT 0,      -- 추가 효과 수치 (불태우기 장수, 강철 방패 드로우 장수 등)
  description  VARCHAR(100) NOT NULL
);

-- 기본 덱 구성 (카드별 장수)
CREATE TABLE deck_composition (
  card_id INT PRIMARY KEY,
  copies  TINYINT NOT NULL CHECK (copies BETWEEN 1 AND 3),  -- 같은 이름 카드는 최대 3장
  FOREIGN KEY (card_id) REFERENCES cards(card_id)
);

-- 게임 (방 1개당 진행 중인 게임 1개)
CREATE TABLE games (
  game_id        BIGINT AUTO_INCREMENT PRIMARY KEY,
  room_id        BIGINT NOT NULL,
  status         ENUM('PLAYING','FINISHED') NOT NULL DEFAULT 'PLAYING',
  phase          ENUM('TURN','RESPONSE') NOT NULL DEFAULT 'TURN', -- RESPONSE: 공격 대상의 방어 선택 대기
  start_hp       TINYINT NOT NULL,          -- 시작 시 rooms.start_hp 복사, 최대 HP로도 사용
  current_seat   TINYINT NOT NULL,          -- game_players.seat_no 기준
  direction      TINYINT NOT NULL DEFAULT 1,-- 1 시계, -1 반시계
  pending_skips  TINYINT NOT NULL DEFAULT 0,
  turn_no        INT NOT NULL DEFAULT 1,
  turn_deadline  DATETIME NOT NULL,          -- RESPONSE 단계에서는 방어 선택 마감 시간
  pending_game_card_id BIGINT NULL,         -- RESPONSE 단계에서 처리 대기 중인 공격 카드
  pending_target_seat  TINYINT NULL,        -- 단일 공격 대상 (폭풍이면 NULL)
  pending_magic_game_card_id BIGINT NULL,   -- RESPONSE 단계에서 공격과 함께 낸 마법 카드
  pending_use_god      BOOLEAN NOT NULL DEFAULT FALSE, -- 함께 낸 신의 스킬 사용 여부 (방어 선택이 끝난 뒤 적용)
  pending_god_target_seat TINYINT NULL,     -- 신의 스킬 대상 (화염·어둠)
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
  god            ENUM('FIRE','WATER','EARTH','WIND','LIGHT','DARK') NOT NULL, -- 시작 시 room_players.god 복사
  god_used       BOOLEAN NOT NULL DEFAULT FALSE,  -- 신의 스킬 사용 여부 (게임당 1회)
  guard          BOOLEAN NOT NULL DEFAULT FALSE,  -- 빛의 신 수호 효과: 다음 공격 1회 무효
  alive          BOOLEAN NOT NULL DEFAULT TRUE,
  rank_no        TINYINT NULL,              -- 탈락/종료 시 순위 (1등이 1)
  left_user_id   BIGINT NULL,               -- 게임 중 이탈해 이 자리를 컴퓨터에게 넘긴 사람 (없으면 NULL)
  PRIMARY KEY (game_id, room_player_id),
  UNIQUE (game_id, seat_no),
  FOREIGN KEY (game_id) REFERENCES games(game_id) ON DELETE CASCADE,
  FOREIGN KEY (room_player_id) REFERENCES room_players(room_player_id)
);

-- 방어 선택 대기 (RESPONSE 단계에서 방어 카드를 가진 대상마다 1행)
CREATE TABLE game_responses (
  game_id   BIGINT NOT NULL,
  seat_no   TINYINT NOT NULL,
  choice    ENUM('WAITING','BLOCK','TAKE') NOT NULL DEFAULT 'WAITING',
  magic_game_card_id BIGINT NULL,          -- 막기와 함께 낸 방어 마법 (피해반사, 방어력 강화)
  PRIMARY KEY (game_id, seat_no),
  FOREIGN KEY (game_id) REFERENCES games(game_id) ON DELETE CASCADE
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
