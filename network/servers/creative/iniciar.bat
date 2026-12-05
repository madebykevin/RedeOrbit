@echo off
cd /d "%~dp0"
java -Xms2G -Xmx4G -XX:+UseG1GC -jar paper.jar --nogui
pause
