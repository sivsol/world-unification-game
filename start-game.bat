@echo off
setlocal
cd /d "%~dp0"

echo.
echo [World Game] Start (frontend + Java backend)
echo ============================================

where node >nul 2>nul
if errorlevel 1 (
  echo Node.js was not found. Please install Node.js 20 or newer.
  pause
  exit /b 1
)

if not exist "frontend\node_modules" (
  echo Installing frontend dependencies...
  cd frontend
  call npm install
  if errorlevel 1 (
    echo npm install failed.
    pause
    exit /b 1
  )
  cd ..
)

echo.
echo Starting Java backend (server-java)...
echo   Database: uses DATABASE_URL env or application.yml default.
start "World Game Backend" cmd /k "cd /d ""%~dp0server-java"" && mvn spring-boot:run"

echo Starting frontend dev server...
start "World Game Frontend" cmd /k "cd /d ""%~dp0frontend"" && npm run dev"

timeout /t 6 /nobreak >nul
start "" "http://localhost:5173"

echo.
echo Started:
echo - Frontend: http://localhost:5173
echo - Backend:  http://localhost:8787
echo.
echo To stop the game, close the Backend and Frontend command windows.
echo Note: the backend needs PostgreSQL running and a database named world_unification_game.
pause
