-- 카드 마스터와 기본 덱 초기 데이터 (CLAUDE.md "5.3 카드": 30종, 덱 64장)
-- 수치는 시작 HP 50 기준. 마법 카드는 고르는 대상이 없어 target_type = NONE

INSERT INTO cards (card_id, name, category, effect, pair_with, target_type, power, effect_value, description) VALUES
-- 공격 (9종 23장)
( 1, '단검',     'ATTACK', 'NONE',    NULL, 'SINGLE',      8, 0, '가벼운 단일 공격'),
( 2, '창',       'ATTACK', 'NONE',    NULL, 'SINGLE',     10, 0, '단일 공격'),
( 3, '장검',     'ATTACK', 'NONE',    NULL, 'SINGLE',     12, 0, '단일 공격'),
( 4, '도끼',     'ATTACK', 'NONE',    NULL, 'SINGLE',     14, 0, '단일 공격'),
( 5, '대검',     'ATTACK', 'NONE',    NULL, 'SINGLE',     16, 0, '가장 센 단일 공격'),
( 6, '폭풍',     'ATTACK', 'AOE',     NULL, 'ALL_OTHERS',  6, 0, '자신 외 생존자 전원에게 피해'),
( 7, '화살비',   'ATTACK', 'AOE',     NULL, 'ALL_OTHERS',  4, 0, '자신 외 생존자 전원에게 피해 (폭풍보다 약함)'),
( 8, '약탈',     'ATTACK', 'DRAIN',   NULL, 'SINGLE',      8, 0, '피해 + 실제로 깎인 HP만큼 내가 회복 (체력 흡수)'),
( 9, '회오리',   'ATTACK', 'REVERSE', NULL, 'SINGLE',      8, 0, '피해 + 진행 방향 반전'),
-- 방어 (5종 13장)
(10, '방패',     'DEFENSE', 'BLOCK',      NULL, 'NONE', 0, 0, '공격받을 때만 사용. 그 공격을 막음'),
(11, '강철 방패', 'DEFENSE', 'BLOCK_DRAW', NULL, 'NONE', 0, 1, '공격받을 때만 사용. 막고 나서 카드 1장 드로우'),
(12, '가죽 갑옷', 'DEFENSE', 'SHIELD',     NULL, 'SELF', 3, 0, '내 턴에 사용. 실드 +3'),
(13, '쇠 갑옷',   'DEFENSE', 'SHIELD',     NULL, 'SELF', 5, 0, '내 턴에 사용. 실드 +5'),
(14, '판금 갑옷', 'DEFENSE', 'SHIELD',     NULL, 'SELF', 8, 0, '내 턴에 사용. 실드 +8'),
-- 치유 (3종 9장)
(15, '붕대',     'HEAL', 'HEAL', NULL, 'SELF',  6, 0, '내 턴에 사용. HP +6'),
(16, '치유',     'HEAL', 'HEAL', NULL, 'SELF', 10, 0, '내 턴에 사용. HP +10'),
(17, '성수',     'HEAL', 'HEAL', NULL, 'SELF', 15, 0, '내 턴에 사용. HP +15'),
-- 마법 (13종 19장)
(18, '공격력 강화 (소)', 'MAGIC', 'ATK_UP',     'ATTACK',  'NONE',  3, 0, '공격 카드와 함께. 피해 +3'),
(19, '공격력 강화 (중)', 'MAGIC', 'ATK_UP',     'ATTACK',  'NONE',  6, 0, '공격 카드와 함께. 피해 +6'),
(20, '공격력 강화 (대)', 'MAGIC', 'ATK_UP',     'ATTACK',  'NONE', 10, 0, '공격 카드와 함께. 피해 +10'),
(21, '방어력 강화 (소)', 'MAGIC', 'DEF_UP',     'DEFENSE', 'NONE',  2, 0, '방어 카드와 함께. 실드 +2'),
(22, '방어력 강화 (중)', 'MAGIC', 'DEF_UP',     'DEFENSE', 'NONE',  4, 0, '방어 카드와 함께. 실드 +4'),
(23, '방어력 강화 (대)', 'MAGIC', 'DEF_UP',     'DEFENSE', 'NONE',  6, 0, '방어 카드와 함께. 실드 +6'),
(24, '피해반사',         'MAGIC', 'REFLECT',    'DEFENSE', 'NONE',  0, 0, '막기 카드와 함께. 막은 공격의 피해를 공격자에게 되돌린다'),
(25, '관통',             'MAGIC', 'PIERCE',     'ATTACK',  'NONE',  0, 0, '공격 카드와 함께. 막을 수 없는 공격 (빛의 수호도 무시)'),
(26, '불태우기',         'MAGIC', 'BURN',       'ATTACK',  'NONE',  0, 2, '단일 공격 카드와 함께. 대상의 손패 무작위 2장을 버린다'),
(27, '속박',             'MAGIC', 'SKIP',       'ATTACK',  'NONE',  0, 1, '공격 카드와 함께. 다음 순서 생존자 1명을 건너뛴다'),
(28, '카드 교환',        'MAGIC', 'CARD_SWAP',  'ANY',     'NONE',  0, 0, '내가 고른 카드 1장을 랜덤 상대의 무작위 손패 1장과 맞바꾼다'),
(29, '체력 교환',        'MAGIC', 'HP_SWAP',    'ANY',     'NONE',  0, 0, '랜덤 상대와 현재 HP를 맞바꾼다 (실드는 그대로)'),
(30, '신의 재현',        'MAGIC', 'GOD_RECAST', 'ANY',     'NONE',  0, 0, '이미 쓴 신의 스킬을 한 번 더 쓴다');

-- 기본 덱 장수 (같은 이름 카드 최대 3장, 합계 64장)
INSERT INTO deck_composition (card_id, copies) VALUES
( 1, 3), ( 2, 3), ( 3, 3), ( 4, 2), ( 5, 2), ( 6, 3), ( 7, 2), ( 8, 3), ( 9, 2),
(10, 3), (11, 2), (12, 3), (13, 3), (14, 2),
(15, 3), (16, 3), (17, 3),
(18, 2), (19, 2), (20, 1), (21, 2), (22, 1), (23, 1), (24, 2), (25, 2), (26, 1), (27, 2), (28, 1), (29, 1), (30, 1);
