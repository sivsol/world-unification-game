@echo off
setlocal
cd /d "%~dp0"

echo.
echo [World Game] Start game
echo =======================

where node >nul 2>nul
if errorlevel 1 (
  echo Node.js was not found. Please install Node.js 20 or newer.
  echo Download: https://nodejs.org/
  pause
  exit /b 1
)

where npm >nul 2>nul
if errorlevel 1 (
  echo npm was not found. Please reinstall Node.js.
  pause
  exit /b 1
)

if not exist ".env" (
  echo .env was not found.
  echo Please copy .env.example to .env and fill database / AI settings.
  pause
  exit /b 1
)

if not exist "node_modules" (
  echo node_modules was not found. Installing dependencies...
  call npm install
  if errorlevel 1 (
    echo npm install failed.
    pause
    exit /b 1
  )
)

if not exist "dist\index.html" (
  echo Frontend build was not found. Running npm run build...
  call npm run build
  if errorlevel 1 (
    echo Frontend build failed.
    pause
    exit /b 1
  )
)

echo Checking database tables...
call npm run db:init
if errorlevel 1 (
  echo Database init failed. Please check PostgreSQL and DATABASE_URL in .env.
  pause
  exit /b 1
)

echo.
echo Starting backend server...
start "World Game Backend" cmd /k "cd /d ""%~dp0"" && npm run server"

echo Starting frontend preview...
start "World Game Frontend" cmd /k "cd /d ""%~dp0"" && npm run preview"

timeout /t 3 /nobreak >nul
start "" "http://localhost:4173"

echo.
echo Started:
echo - Backend: http://localhost:8787
echo - Game:    http://localhost:4173
echo.
echo To stop the game, close the Backend and Frontend command windows.
pause
