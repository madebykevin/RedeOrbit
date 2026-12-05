@echo off
cd /d "%~dp0"
java -Xms1G -Xmx1G -XX:+UseG1GC -jar velocity-4.3.1-45.jar
pause
