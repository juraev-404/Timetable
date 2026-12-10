@echo off
pushd "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\start-postgres.ps1
if errorlevel 1 (popd & exit /b 1)
call mvnw.cmd -DskipTests package
if errorlevel 1 (popd & exit /b 1)
java -jar target\school-schedule-1.0.0.jar --spring.datasource.url=jdbc:postgresql://127.0.0.1:55439/school_schedule --spring.datasource.username=school --spring.datasource.password= --app.seed-demo=true --server.address=127.0.0.1
popd
