@echo off
pushd "%~dp0"
call mvnw.cmd -DskipTests package
if errorlevel 1 (popd & exit /b 1)
java -jar target\school-schedule-1.0.0.jar --spring.profiles.active=demo --server.address=127.0.0.1
popd
