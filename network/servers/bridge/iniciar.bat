@echo off
cd /d "%~dp0"
java -Xms1G -Xmx3G -XX:+UseG1GC -jar paper.jar --nogui
pause
