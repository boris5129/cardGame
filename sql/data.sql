-- 카드 마스터 초기 데이터 (CLAUDE.md MVP 카드 예시)
USE cardbattle;

INSERT INTO cards (name, type, target_type, power, description) VALUES
('강타',     'ATTACK',  'SINGLE',     8, '대상 1명에게 8 피해'),
('폭풍',     'AOE',     'ALL_OTHERS', 4, '자신을 제외한 모두에게 4 피해'),
('방패',     'SHIELD',  'SELF',       6, '실드 6 획득'),
('치유',     'HEAL',    'SELF',       7, 'HP 7 회복'),
('시간 정지', 'SKIP',    'NONE',       0, '다음 차례 플레이어를 건너뛴다'),
('역류',     'REVERSE', 'NONE',       0, '턴 진행 방향을 반대로 바꾼다'),
('약탈',     'DISCARD', 'SINGLE',     0, '대상의 손패 1장을 버리게 한다');

-- deck_composition(카드별 장수)은 수치가 정해지면 추가한다
