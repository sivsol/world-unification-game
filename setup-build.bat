@echo off
setlocal
cd /d "%~dp0"

echo.
echo [World Game] First setup and build
echo ==================================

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
  echo.
)

echo Installing dependencies...
call npm install
if errorlevel 1 (
  echo npm install failed.
  pause
  exit /b 1
)

echo.
echo Initializing database tables...
call npm run db:init
if errorlevel 1 (
  echo Database init failed. Please check PostgreSQL and DATABASE_URL in .env.
  pause
  exit /b 1
)

echo.
echo Building frontend...
call npm run build
if errorlevel 1 (
  echo Frontend build failed.
  pause
  exit /b 1
)

echo.
echo Setup is complete. Next time, run: start-game.bat
pause
