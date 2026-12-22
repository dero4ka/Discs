@echo off
setlocal
cd /d "%~dp0"
title Push to GitHub

rem ===== 1. Check Git =====
where git >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Git is not installed. Get it here: https://git-scm.com/download/win
    pause
    exit /b 1
)

rem ===== 2. Init repo if needed =====
if not exist ".git" (
    echo [INFO] Creating new git repository...
    git init
    git branch -M main
)

rem ===== 3. Create .gitignore if missing =====
if not exist ".gitignore" (
    echo [INFO] Creating .gitignore...
    (
        echo .gradle/
        echo build/
        echo run/
        echo runs/
        echo out/
        echo bin/
        echo .idea/
        echo .vscode/
        echo .classpath
        echo .project
        echo .settings/
        echo *.iml
        echo *.ipr
        echo *.iws
        echo eclipse/
        echo logs/
        echo *.log
    ) > .gitignore
)

rem ===== 4. Make sure remote "origin" exists =====
git remote get-url origin >nul 2>&1
if not errorlevel 1 goto have_remote

echo.
echo [INFO] No GitHub remote configured yet.
where gh >nul 2>&1
if errorlevel 1 goto manual_remote

rem --- GitHub CLI is installed: create the repo automatically ---
gh auth status >nul 2>&1
if errorlevel 1 (
    echo [INFO] You are not logged in to GitHub CLI. Starting login...
    gh auth login
)
set "REPO=Disc"
set /p REPO=New repository name [Disc]: 
if "%REPO%"=="" (
    echo [ERROR] Repository name is empty.
    pause
    exit /b 1
)
set "VIS=public"
set /p VIS=Visibility public/private [public]: 
if /i not "%VIS%"=="private" set "VIS=public"

rem need at least one commit before "gh repo create --push"
git add -A
git commit -m "Initial commit" >nul 2>&1
gh repo create "%REPO%" --%VIS% --source=. --remote=origin --push
if errorlevel 1 (
    echo [ERROR] Could not create the repository with GitHub CLI.
    pause
    exit /b 1
)
echo [OK] Repository created and pushed.
goto tag_step

:manual_remote
echo GitHub CLI (gh) not found. Create an EMPTY repo on github.com first, then paste its URL.
set "URL="
set /p URL=Repository URL (https://github.com/USER/Disc.git): 
if "%URL%"=="" (
    echo [ERROR] URL is empty.
    pause
    exit /b 1
)
git remote add origin "%URL%"

:have_remote
rem ===== 5. Commit =====
echo.
set "MSG=Update"
set /p MSG=Commit message [Update]: 
set "MSG=%MSG:"=%"
if "%MSG%"=="" set "MSG=Update"

git add -A
git diff --cached --quiet
if errorlevel 1 (
    git commit -m "%MSG%"
) else (
    echo [INFO] No new changes to commit.
)

rem ===== 6. Push =====
for /f "delims=" %%b in ('git rev-parse --abbrev-ref HEAD') do set "BRANCH=%%b"
echo.
echo [INFO] Pushing branch %BRANCH%...
git push -u origin %BRANCH%
if not errorlevel 1 goto tag_step

echo.
echo [INFO] Remote already has commits. Merging them, your local files win...
git pull origin %BRANCH% --allow-unrelated-histories -X ours --no-edit
if errorlevel 1 goto pull_failed
git push -u origin %BRANCH%
if errorlevel 1 goto pull_failed
goto tag_step

:pull_failed
echo.
echo [ERROR] Could not sync with GitHub. Check the messages above.
pause
exit /b 1

:tag_step
rem ===== 7. Optional release tag =====
echo.
set "TAG="
set /p TAG=Release tag, e.g. v1.0.0 (Enter = skip): 
if "%TAG%"=="" goto done
git tag %TAG%
git push origin %TAG%
if errorlevel 1 (
    echo [ERROR] Could not push tag %TAG% ^(maybe it already exists^).
    pause
    exit /b 1
)
echo [OK] Tag %TAG% pushed - GitHub Actions will build the release.

:done
echo.
echo [DONE] Everything is uploaded to GitHub.
pause
endlocal
