-- 개발용 테스트 계정 8개 (2단계 임시 로그인). 아이디와 비밀번호가 같다: 11/11, 22/22 ... 88/88
-- 비밀번호는 PasswordUtil(PBKDF2-HmacSHA256, 솔트 포함)로 미리 해시한 값이다. 평문은 저장하지 않는다.
-- 13단계 정식 회원 서비스에서 운영 DB용으로는 제거하거나 비활성한다.
-- 실행: mysql -u root -p cardbattle < sql/test_accounts.sql

INSERT INTO users (login_id, password_hash, nickname) VALUES
('11', 'pbkdf2$120000$ljMi/vCMrck3K9xNlMPypw==$CGA+VO10/InEXwEsG7JKK986iy3um9Uy0XGxFa4wiqg=', '테스트1'),
('22', 'pbkdf2$120000$cJXMlsyjTSQtvoKLoI+/7w==$w7cQowXuRzFC8QzSY6XqmLeAMxSevcmgLkv3xl0YJF4=', '테스트2'),
('33', 'pbkdf2$120000$L5bNFJzbp4n/Tz+a2+Nk3A==$vO7cetsbBwcjrgNNK2Kch8dOG34Nyzqx5PXuqe1scOY=', '테스트3'),
('44', 'pbkdf2$120000$22iWtcmCwa6h+XDkLXhAvg==$uFHQL2z8FxfJb/CAjdVG3Y71wg+jKauIMJg+dB+JQ+A=', '테스트4'),
('55', 'pbkdf2$120000$idueSzaaAPmZ5KtsbE76Mw==$5MMsOLmVXYAXZu75oV/4KbZ8shk0Htv2bx09zq8ciG0=', '테스트5'),
('66', 'pbkdf2$120000$DxVxDTyxJq7/gixIHbfA8g==$4xDAGrjDFv5/net9z/awjQ5SmcQBC5wa5swiIu6uGfc=', '테스트6'),
('77', 'pbkdf2$120000$HVuJfPKMxehBTWqBkfbQWA==$0F4KMBR+/zRE/bFi8oGXUvA/xiVsXQ6pfDSqWZuBVGk=', '테스트7'),
('88', 'pbkdf2$120000$FDYb91e8HDU35d4SA3g32Q==$HMjInYedfEXdj5cZqblVwL7Ydjy4RYIA1dUYVGl5QR4=', '테스트8');
