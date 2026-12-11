@echo off
chcp 65001 >nul
rem 테이블 카드 배틀 개발용 실행 파일: 서버(mvn jetty:run)를 켜고 브라우저로 게임을 연다
rem 필요한 것: Java 17, Maven. MySQL과 Tomcat은 필요 없다
title 카드 배틀 실행
cd /d "%~dp0"

set URL=http://localhost:8080/

rem 이미 서버가 켜져 있으면 바로 연다
call :ping
if not errorlevel 1 goto open

where java >nul 2>nul
if errorlevel 1 (
  echo [오류] Java를 찾을 수 없습니다. Java 17을 설치한 뒤 다시 실행해 주세요.
  pause
  exit /b 1
)
where mvn >nul 2>nul
if errorlevel 1 (
  echo [오류] Maven^(mvn^)을 찾을 수 없습니다. Maven을 설치하고 PATH에 넣은 뒤 다시 실행해 주세요.
  pause
  exit /b 1
)

echo 서버를 켜는 중입니다. 새로 뜬 "카드배틀 서버" 창은 게임하는 동안 닫지 마세요.
echo 처음 실행할 때는 파일을 내려받느라 1~2분 걸립니다.
start "카드배틀 서버" cmd /k "mvn jetty:run"

set /a TRIES=0
:wait
timeout /t 3 /nobreak >nul
set /a TRIES+=1
call :ping
if not errorlevel 1 goto open
if %TRIES% GEQ 100 (
  echo [오류] 5분이 지나도 서버가 켜지지 않았습니다. "카드배틀 서버" 창의 오류 문구를 확인해 주세요.
  pause
  exit /b 1
)
goto wait

:open
echo 게임을 엽니다: %URL%  (테스트 계정 11/11 ~ 88/88)
start "" %URL%
echo 게임을 끝낼 때는 "카드배틀 서버" 창에서 Ctrl+C를 누르거나 창을 닫으세요.
timeout /t 5 >nul
exit /b 0

:ping
powershell -NoProfile -Command "try { Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 '%URL%dbcheck' | Out-Null; exit 0 } catch { exit 1 }" >nul 2>nul
exit /b %errorlevel%
