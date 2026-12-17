@echo off
setlocal
pushd "%~dp0" || exit /b 1
call mvn %*
set "build_status=%errorlevel%"
popd
exit /b %build_status%
